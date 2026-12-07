package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequestDay;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import fr.ses10doigts.tradeIO5.repository.dca.bench.ReturnRequestDayRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.ReturnRequestRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.modulation.ModulationDefaults;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Demandes de retour dans la bande (création / annulation / lecture, API : UserReturnRequestController) et calcul live du jour
 * d'une demande {@code ACTIVE} avec le même {@link ReturnCore} que le rejeu. Rejeu du même jour, {@code recomputeDay} et reset du
 * plan ne déplacent JAMAIS l'état : le journal par jour est inséré une seule fois par (demande, jour), et le statut ne change
 * pas un jour déjà journalisé. Une demande n'est jamais supprimée.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReturnRequestService {

    public static final String END_IN_BAND = "IN_BAND";
    public static final String END_BAND_CHANGED = "BAND_CHANGED";
    public static final String END_CANCELLED = "CANCELLED_BY_USER";
    /** Petits montants : aucun lien du wallet n'atteint le seuil de valeur tradable, la demande est annulée. */
    public static final String END_NO_ELIGIBLE_LINK = "NO_ELIGIBLE_LINK";
    private static final double EPSILON = 1e-9;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ReturnRequestRepository requests;
    private final ReturnRequestDayRepository days;
    private final DomainClock clock;

    /** Ordres de retour du jour d'un wallet par lien (montant déjà plafonné) et leur somme. */
    public record DayPlan(Map<Long, ReturnCore.LinkOrder> orders, double totalUsd) {
    }

    /** Un lien du wallet pour le calcul du jour : actif, part de position tradable (%). */
    public record LinkRef(String asset, double bagPercent) {
    }

    /** Crée une demande {@code ACTIVE} ; refuse s'il en existe déjà une pour (utilisateur, wallet). */
    @Transactional
    public ReturnRequest create(Long userId, Long walletId, ReturnDirection direction, ReturnMode mode, Double limitPct,
                                double bandMin, double bandMax, LocalDate startDay) {
        if (direction == null || mode == null || startDay == null || bandMin < 0 || bandMax > ModulationDefaults.PERCENT
                || bandMin > bandMax) {
            throw new IllegalArgumentException("Demande de retour invalide (sens, mode, jour de départ ou bande)");
        }
        if (mode == ReturnMode.LIMIT_PRICE && (limitPct == null || limitPct < 0 || limitPct >= ModulationDefaults.PERCENT)) {
            throw new IllegalArgumentException("Mode prix limite : mouvement limite attendu entre 0 et 100 % (exclu)");
        }
        if (requests.findFirstByUserIdAndWalletIdAndStatus(userId, walletId, ReturnStatus.ACTIVE).isPresent()) {
            throw new IllegalStateException("Une demande de retour est déjà ACTIVE pour ce wallet");
        }
        ReturnRequest saved = requests.save(ReturnRequest.builder().userId(userId).walletId(walletId).direction(direction).mode(mode)
                .status(ReturnStatus.ACTIVE).bandMin(bandMin).bandMax(bandMax).limitPct(mode == ReturnMode.LIMIT_PRICE ? limitPct : null)
                .startDay(startDay).createdAt(clock.now()).build());
        log.info("Retour dans la bande créé : id={} user={} wallet={} {} {} bande {}-{} %", saved.getId(), userId, walletId, direction,
                mode, bandMin, bandMax);
        return saved;
    }

    /** Annule une demande {@code ACTIVE} (sans effet sinon). */
    @Transactional
    public ReturnRequest cancel(Long requestId) {
        ReturnRequest request = requests.findById(requestId).orElseThrow(() -> new IllegalArgumentException("Demande inconnue"));
        if (request.getStatus() == ReturnStatus.ACTIVE) {
            end(request, ReturnStatus.CANCELLED, END_CANCELLED);
        }
        return request;
    }

    @Transactional(readOnly = true)
    public ReturnRequest byId(Long requestId) {
        return requests.findById(requestId).orElseThrow(() -> new IllegalArgumentException("Demande inconnue"));
    }

    @Transactional(readOnly = true)
    public Optional<ReturnRequest> active(Long userId, Long walletId) {
        return requests.findFirstByUserIdAndWalletIdAndStatus(userId, walletId, ReturnStatus.ACTIVE);
    }

    @Transactional(readOnly = true)
    public List<ReturnRequest> historyOf(Long userId, Long walletId) {
        return requests.findByUserIdAndWalletIdOrderByCreatedAtDesc(userId, walletId);
    }

    @Transactional(readOnly = true)
    public List<ReturnRequestDay> daysOf(Long requestId) {
        return days.findByRequestIdOrderByDayAsc(requestId);
    }

    /** Demandes {@code ACTIVE} de l'utilisateur, par wallet. */
    @Transactional(readOnly = true)
    public Map<Long, ReturnRequest> activeByWallet(Long userId) {
        Map<Long, ReturnRequest> byWallet = new LinkedHashMap<>();
        requests.findByUserIdAndStatus(userId, ReturnStatus.ACTIVE).forEach(r -> byWallet.putIfAbsent(r.getWalletId(), r));
        return byWallet;
    }

    /**
     * Calcul du jour d'une demande {@code ACTIVE} d'un wallet ; {@code null} si rien à faire (pas de demande, pas encore démarrée,
     * bande changée ⇒ annulée, exposition inconnue, exposition revenue dans la bande ⇒ terminée).
     *
     * @param links         liens du wallet dans l'ordre de service (clé : binding)
     * @param closes        clôture du jour par actif
     * @param dayCapUsd     plafond de retour restant du jour pour l'utilisateur (USD)
     * @param orderCapUsd   plafond absolu d'un ordre de retour (USD)
     * @param marginPct     marge de régulation de l'utilisateur (% de la largeur de bande)
     * @param minLinkValueUsd seuil des petits montants : un lien de valeur tradable plus faible est exclu du prorata ; aucun lien
     *                        éligible ⇒ demande annulée ({@link #END_NO_ELIGIBLE_LINK}), aucun ordre
     */
    @Transactional
    public DayPlan planDay(Long userId, Long walletId, LocalDate day, double userBandMin, double userBandMax, PortfolioReading reading,
                           Map<String, Double> closes, Map<Long, LinkRef> links, double marginPct, double dayCapUsd, double orderCapUsd,
                           double minLinkValueUsd) {
        ReturnRequest request = requests.findFirstByUserIdAndWalletIdAndStatus(userId, walletId, ReturnStatus.ACTIVE).orElse(null);
        if (request == null || day.isBefore(request.getStartDay()) || links.isEmpty()) {
            return null;
        }
        boolean replay = days.findByRequestIdAndDay(request.getId(), day).isPresent(); // jour déjà journalisé : état figé
        if (Math.abs(request.getBandMin() - userBandMin) > EPSILON || Math.abs(request.getBandMax() - userBandMax) > EPSILON) {
            if (!replay) {
                end(request, ReturnStatus.CANCELLED, END_BAND_CHANGED);
            }
            return null;
        }
        ExposureLedger exposure = ExposureLedger.of(reading, closes);
        if (!exposure.isKnown()) {
            return null;
        }
        ReturnCore.Request core = coreRequest(request, links, reading, closes, exposure);
        Map<String, Double> previous = previousFMax(request.getId(), day);
        Map<String, ReturnCore.Quote> quotes = new LinkedHashMap<>();
        Map<Long, Double> weights = new LinkedHashMap<>();
        links.forEach((bindingId, link) -> {
            double price = closes.getOrDefault(link.asset(), 0.0);
            double qty = reading.quantity(link.asset());
            quotes.putIfAbsent(link.asset(), new ReturnCore.Quote(price, qty));
            weights.put(bindingId, qty * link.bagPercent() / ModulationDefaults.PERCENT * price);
        });
        ReturnCore.Day result = ReturnCore.compute(core, previous, new ReturnCore.Market(exposure.assetsValue(), exposure.totalValue(),
                quotes), marginPct, dayCapUsd);
        if (result.status() == ReturnStatus.DONE) {
            if (!replay) {
                end(request, ReturnStatus.DONE, END_IN_BAND);
            }
            return null;
        }
        ReturnCore.Split<Long> split = ReturnCore.split(result.orderUsd(), weights, request.getDirection() == ReturnDirection.SELL,
                minLinkValueUsd, orderCapUsd);
        if (split.noEligible()) {
            if (!replay) {
                end(request, ReturnStatus.CANCELLED, END_NO_ELIGIBLE_LINK);
            }
            return null;
        }
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("requestId", request.getId());
        info.put("mode", request.getMode().name());
        info.put("gapUsd", result.gapUsd());
        info.put("marginUsd", result.marginUsd());
        info.put("walletOrderUsd", result.orderUsd());
        info.put("dayCapUsd", dayCapUsd);
        info.put("orderCapUsd", orderCapUsd);
        info.put("capped", result.capped());
        info.put("progress", result.progress());
        info.put("fMax", result.fMax());
        if (!split.excluded().isEmpty()) { // clés ajoutées seulement si un lien est exclu : sinon journal identique à avant
            info.put("minLinkValueUsd", minLinkValueUsd);
            info.put("excludedLinks", split.excluded());
        }
        Map<Long, ReturnCore.LinkOrder> orders = new LinkedHashMap<>();
        double[] total = {0.0};
        split.shares().forEach((id, usd) -> {
            total[0] += usd;
            orders.put(id, new ReturnCore.LinkOrder(request.getDirection(), usd, info));
        });
        if (!replay) {
            days.save(ReturnRequestDay.builder().requestId(request.getId()).day(day).fmaxJson(write(result.fMax()))
                    .amountUsd(total[0]).build());
        }
        return new DayPlan(orders, total[0]);
    }

    /** Demande figée : immédiate ⇒ aucune jambe ; prix limite ⇒ jambes figées au premier jour calculé (JSON sur la demande). */
    private ReturnCore.Request coreRequest(ReturnRequest request, Map<Long, LinkRef> links, PortfolioReading reading,
                                           Map<String, Double> closes, ExposureLedger exposure) {
        if (request.getMode() == ReturnMode.IMMEDIATE) {
            return ReturnCore.Request.immediate(request.getDirection(), request.getBandMin(), request.getBandMax());
        }
        if (request.getLegsJson() == null) {
            Map<String, double[]> holdings = new LinkedHashMap<>();
            links.values().forEach(link -> holdings.putIfAbsent(link.asset(),
                    new double[]{closes.getOrDefault(link.asset(), 0.0), reading.quantity(link.asset())}));
            double other = 0.0;
            for (Map.Entry<String, Double> position : reading.positions().entrySet()) {
                if (!holdings.containsKey(position.getKey())) {
                    other += position.getValue() * closes.getOrDefault(position.getKey(), 0.0);
                }
            }
            double bandPct = request.getDirection() == ReturnDirection.SELL ? request.getBandMax() : request.getBandMin();
            List<ReturnCore.Leg> legs = ReturnCore.limitLegs(request.getDirection(), bandPct, request.getLimitPct(), holdings,
                    reading.cash(), other);
            request.setLegsJson(write(legs));
            requests.save(request);
        }
        return new ReturnCore.Request(request.getDirection(), ReturnMode.LIMIT_PRICE, request.getBandMin(), request.getBandMax(),
                readLegs(request.getLegsJson()));
    }

    private Map<String, Double> previousFMax(Long requestId, LocalDate day) {
        Map<String, Double> merged = new LinkedHashMap<>();
        for (ReturnRequestDay row : days.findByRequestIdAndDayBefore(requestId, day)) {
            readMap(row.getFmaxJson()).forEach((asset, f) -> merged.merge(asset, f, Math::max));
        }
        return merged;
    }

    private void end(ReturnRequest request, ReturnStatus status, String reason) {
        request.setStatus(status);
        request.setEndedAt(clock.now());
        request.setEndReason(reason);
        requests.save(request);
        log.info("Retour dans la bande {} : {} ({})", request.getId(), status, reason);
    }

    private static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Sérialisation du retour impossible", e);
        }
    }

    private static List<ReturnCore.Leg> readLegs(String json) {
        try {
            List<Map<String, Object>> raw = MAPPER.readValue(json, new TypeReference<>() { });
            List<ReturnCore.Leg> legs = new ArrayList<>();
            for (Map<String, Object> leg : raw) {
                legs.add(new ReturnCore.Leg((String) leg.get("asset"), number(leg, "startPrice"), number(leg, "limitPrice"),
                        number(leg, "startQty"), number(leg, "goalQty")));
            }
            return legs;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Jambes du retour illisibles", e);
        }
    }

    private static double number(Map<String, Object> map, String key) {
        return ((Number) map.get(key)).doubleValue();
    }

    private static Map<String, Double> readMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<Map<String, Double>>() { });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cliquet du retour illisible", e);
        }
    }
}
