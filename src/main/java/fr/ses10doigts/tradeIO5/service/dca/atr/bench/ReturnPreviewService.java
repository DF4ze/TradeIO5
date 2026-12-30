package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import java.time.LocalDate;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BindingExecutionMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.model.entity.portfolio.PortfolioSnapshot;
import fr.ses10doigts.tradeIO5.model.entity.portfolio.PortfolioSnapshotAsset;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.portfolio.PortfolioSnapshotRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService.ReturnLimits;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.modulation.ModulationDefaults;
import fr.ses10doigts.tradeIO5.service.modulation.RainbowModulationControlService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aperçu (dry-run) et création d'une demande de retour dans la bande pour l'utilisateur connecté. Exposition globale. Lecture base seule : dernier
 * instantané de chaque wallet (valeurs et cours du dernier 23:55) ; le calcul est celui de {@link ReturnCore} (même rythme que la passe
 * live), à cours constant. Le sens est déduit de la position par rapport à la bande (au-dessus du max ⇒ vente, sous le min ⇒ achat).
 * Refus (409, {@link ReturnRefusedException}) : retour coupé, kill switch actif (création seulement : l'aperçu passe avec un avertissement), aucun lien réel (actif et confirmé),
 * instantané absent ou inexploitable, bande déjà respectée, demande déjà active.
 */
@Service
@RequiredArgsConstructor
public class ReturnPreviewService {

    static final int MAX_ESTIMATED_DAYS = 60;
    private static final double EPSILON = 1e-9;

    private final PortfolioSnapshotRepository snapshots;
    private final RainbowLiveBindingRepository bindings;
    private final UserTradingSettingsService settings;
    private final RainbowModulationControlService modulationControl;
    private final ExecutionControlService executionControl;
    private final ReturnRequestService requests;
    private final DomainClock clock;

    public record LegView(String asset, double price, double quantity, double limitPrice, double goalQty) {
    }

    /** Lien exclu du retour (petits montants) : actif et valeur tradable (USD). */
    public record ExcludedLink(String asset, double valueUsd) {
    }

    /**
     * Aperçu. {@code estimatedDays} nul en mode prix limite (dépend du cours futur) ou au-delà de {@link #MAX_ESTIMATED_DAYS}.
     * {@code firstDayUsd} : ordre du premier jour (cours constant), déjà plafonné.
     */
    public record Preview(ReturnDirection direction, ReturnMode mode, Double limitPct, double bandMin, double bandMax,
                          double exposurePct, double gapUsd, double marginUsd, double firstDayUsd, double dayCapUsd, double orderCapUsd,
                          boolean capped, Integer estimatedDays, double estimatedTotalUsd, List<LegView> legs, List<String> warnings,
                          double minLinkValueUsd, List<ExcludedLink> excludedLinks, boolean noEligibleLink) {
    }

    @Transactional(readOnly = true)
    public Preview preview(User user, ReturnMode mode, Double limitPct) {
        return build(user, mode, limitPct, false).preview();
    }

    /** Crée la demande (mêmes contrôles que l'aperçu) ; la bande et le sens sont ceux de l'aperçu. */
    @Transactional
    public ReturnRequest create(User user, ReturnMode mode, Double limitPct) {
        Built built = build(user, mode, limitPct, true);
        Preview p = built.preview();
        if (p.noEligibleLink()) {
            throw new ReturnRefusedException("NO_ELIGIBLE_LINK", noEligibleMessage(p.minLinkValueUsd()));
        }
        return requests.create(user.getId(), p.direction(), mode, limitPct, p.bandMin(), p.bandMax(),
                RainbowLiveExecutionService.dayFor(clock.now()));
    }

    private record Built(Preview preview) {
    }

    private static String noEligibleMessage(double minLinkValueUsd) {
        return "Aucun lien éligible : la valeur tradable de chaque lien est sous le seuil des petits montants (" + minLinkValueUsd
                + " USD), le retour n'aboutirait pas (ordres sous le minimum du provider)";
    }

    /**
     * Dernier instantané exploitable de chaque wallet vu par les dernières passes ; un wallet illisible sans instantané assez
     * récent ({@link ModulationDefaults#WALLET_FALLBACK_MAX_AGE_DAYS}) rend l'exposition inconnue.
     */
    private List<PortfolioSnapshot> recentSnapshots(Long userId) {
        LocalDate oldest = RainbowLiveExecutionService.dayFor(clock.now()).minusDays(ModulationDefaults.WALLET_FALLBACK_MAX_AGE_DAYS);
        Map<Long, PortfolioSnapshot> valued = new LinkedHashMap<>();
        snapshots.latestValuedByUser(userId).forEach(v -> valued.put(v.getWallet().getId(), v));
        List<PortfolioSnapshot> out = new ArrayList<>();
        for (PortfolioSnapshot latest : snapshots.latestByUser(userId)) {
            if (latest.getDay().isBefore(oldest)) {
                continue;
            }
            PortfolioSnapshot usable = valued.get(latest.getWallet().getId());
            if (usable == null || usable.getDay().isBefore(oldest) || usable.getAssetsValue() == null) {
                throw new ReturnRefusedException("NO_SNAPSHOT", "Exposition inconnue : un wallet est illisible depuis trop longtemps "
                        + "(lecture des soldes ou prix manquant)");
            }
            out.add(usable);
        }
        if (out.isEmpty()) {
            throw new ReturnRefusedException("NO_SNAPSHOT", "Exposition inconnue : aucun instantané récent "
                    + "(écrit par la passe quotidienne de 23:55 UTC)");
        }
        return out;
    }

    private Built build(User user, ReturnMode mode, Double limitPct, boolean forCreate) {
        if (mode == null) {
            throw new IllegalArgumentException("Mode de retour manquant");
        }
        ReturnLimits limits = ReturnLimits.of(executionControl.current());
        if (!limits.enabled()) {
            throw new ReturnRefusedException("RETURN_DISABLED", "Le retour dans la bande n'est pas activé");
        }
        boolean killSwitch = executionControl.current().isKillSwitch();
        if (killSwitch && forCreate) {
            throw new ReturnRefusedException("KILL_SWITCH", "Kill switch actif : aucune demande de retour possible");
        }
        List<RainbowLiveBinding> links = bindings.findByUserOrderByPriorityAscAssetSymbolAsc(user).stream()
                .filter(b -> b.getWallet() != null && !b.isArchived()).toList();
        long real = links.stream().filter(b -> b.executionMode() == BindingExecutionMode.ACTIVE && b.firstLiveValidated()).count();
        if (real == 0) {
            throw new ReturnRefusedException("NO_REAL_LINK", links.isEmpty() ? "Aucun lien"
                    : "Aucun lien en exécution réelle confirmée (les liens en simulation sont exclus)");
        }
        if (requests.active(user.getId()).isPresent()) {
            throw new ReturnRefusedException("ALREADY_ACTIVE", "Une demande de retour est déjà active");
        }
        List<PortfolioSnapshot> wallets = recentSnapshots(user.getId());
        ModulationSettings band = settings.effectiveSettings(user);
        double assets = wallets.stream().mapToDouble(PortfolioSnapshot::getAssetsValue).sum();
        double total = wallets.stream().mapToDouble(PortfolioSnapshot::getTotalValue).sum();
        double cash = total - assets;
        if (!(total > 0.0)) {
            throw new ReturnRefusedException("NO_SNAPSHOT", "Exposition inconnue : aucun solde");
        }
        ReturnDirection direction = assets > band.exposureMax() / ModulationDefaults.PERCENT * total + EPSILON ? ReturnDirection.SELL
                : assets < band.exposureMin() / ModulationDefaults.PERCENT * total - EPSILON ? ReturnDirection.BUY : null;
        if (direction == null) {
            throw new ReturnRefusedException("IN_BAND", "L'exposition est déjà dans la bande");
        }
        if (mode == ReturnMode.LIMIT_PRICE && (limitPct == null || limitPct < 0 || limitPct >= ModulationDefaults.PERCENT)) {
            throw new IllegalArgumentException("Mode prix limite : mouvement limite attendu entre 0 et 100 % (exclu)");
        }
        double marginPct = LiveModulation.marginPct(band, modulationControl.current());
        double orderCap = limits.maxOrderUsd().doubleValue();
        double dayCap = Math.min(limits.maxDayUsd().doubleValue(), orderCap * real);
        double bandPct = direction == ReturnDirection.SELL ? band.exposureMax() : band.exposureMin();

        Map<String, ReturnCore.Quote> quotes = new LinkedHashMap<>();
        Map<String, double[]> holdings = new LinkedHashMap<>();
        Map<Long, PortfolioSnapshot> byWallet = new LinkedHashMap<>();
        for (PortfolioSnapshot snapshot : wallets) {
            byWallet.put(snapshot.getWallet().getId(), snapshot);
            for (PortfolioSnapshotAsset a : snapshot.getAssets()) {
                if (a.getPrice() != null && a.getPrice() > 0.0 && a.getQuantity() > 0.0) {
                    double qty = a.getQuantity() + (holdings.containsKey(a.getAssetSymbol()) ? holdings.get(a.getAssetSymbol())[1] : 0.0);
                    quotes.put(a.getAssetSymbol(), new ReturnCore.Quote(a.getPrice(), qty));
                    holdings.put(a.getAssetSymbol(), new double[]{a.getPrice(), qty});
                }
            }
        }
        List<String> warnings = new ArrayList<>();
        if (killSwitch) {
            warnings.add("Kill switch actif : l'aperçu est possible, mais la demande ne pourra être lancée qu'une fois levé");
        }
        List<ReturnCore.Leg> legs = List.of();
        ReturnCore.Request core;
        if (mode == ReturnMode.LIMIT_PRICE) {
            legs = ReturnCore.limitLegs(direction, bandPct, limitPct, holdings, cash, 0.0);
            core = new ReturnCore.Request(direction, mode, band.exposureMin(), band.exposureMax(), legs);
            warnings.add("Mode prix limite : le rythme dépend du cours, aucune durée estimée");
        } else {
            core = ReturnCore.Request.immediate(direction, band.exposureMin(), band.exposureMax());
        }
        ReturnCore.Market market = new ReturnCore.Market(assets, total, quotes);
        ReturnCore.Day first = ReturnCore.compute(core, Map.of(), market, marginPct, dayCap);
        Integer days = null;
        double estimatedTotal = first.orderUsd();
        if (mode == ReturnMode.IMMEDIATE) {
            double gap = first.gapUsd();
            double sum = 0.0;
            int n = 0;
            while (gap > EPSILON && n < MAX_ESTIMATED_DAYS) {
                double wanted = Math.min(gap, Math.max(gap * ModulationDefaults.RETURN_GAP_FRACTION, first.marginUsd()));
                double order = Math.min(dayCap, wanted);
                if (order <= EPSILON) {
                    break;
                }
                gap -= order;
                sum += order;
                n++;
            }
            if (gap <= EPSILON) {
                days = n;
                estimatedTotal = sum;
            } else {
                warnings.add("Plus de " + MAX_ESTIMATED_DAYS + " jours au rythme des plafonds actuels");
            }
            warnings.add("Estimation à cours constant : dépend du cours");
        }
        if (first.capped()) {
            warnings.add("Premier ordre limité par le plafond de retour");
        }
        double minLink = limits.minLinkValueUsd().doubleValue();
        Map<Long, Double> weights = new LinkedHashMap<>();
        Map<Long, Long> walletOfLink = new LinkedHashMap<>();
        Map<Long, Double> cashByWallet = new LinkedHashMap<>();
        byWallet.forEach((walletId, snapshot) -> cashByWallet.put(walletId, snapshot.getCashUsd() == null ? 0.0 : snapshot.getCashUsd()));
        boolean buy = direction == ReturnDirection.BUY;
        for (RainbowLiveBinding link : links) {
            Long walletId = link.getWallet().getId();
            PortfolioSnapshot snapshot = byWallet.get(walletId);
            if (snapshot == null || (buy && !(cashByWallet.get(walletId) > 0.0))) {
                continue;
            }
            double value = snapshot.getAssets().stream()
                    .filter(a -> a.getAssetSymbol().equals(link.getAssetSymbol()) && a.getPrice() != null)
                    .mapToDouble(a -> a.getQuantity() * a.getPrice()).sum();
            walletOfLink.put(link.getId(), walletId);
            weights.put(link.getId(), value * link.getBagPercent() / ModulationDefaults.PERCENT);
        }
        ReturnCore.Split<Long> split = ReturnCore.split(first.orderUsd(), weights, !buy, minLink, orderCap);
        List<ExcludedLink> excluded = links.stream().filter(l -> split.excluded().containsKey(l.getId()))
                .map(l -> new ExcludedLink(l.getAssetSymbol(), split.excluded().get(l.getId()))).toList();
        double firstDayUsd = first.orderUsd();
        if (buy) {
            firstDayUsd = ReturnCore.capToCash(split.shares(), walletOfLink, cashByWallet).values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            if (weights.isEmpty()) {
                warnings.add("Aucun wallet avec du cash : aucun ordre tant qu'il n'est pas réapprovisionné");
            }
        }
        if (split.noEligible()) {
            warnings.add(noEligibleMessage(minLink));
            firstDayUsd = 0.0;
            days = null;
            estimatedTotal = 0.0;
        } else if (!excluded.isEmpty()) {
            warnings.add("Liens exclus du retour (valeur tradable sous " + minLink + " USD) : " + excluded.size()
                    + " ; l'ordre est réparti sur les autres liens");
        }
        List<LegView> legViews = legs.stream().map(l -> new LegView(l.asset(), l.startPrice(), l.startQty(), l.limitPrice(), l.goalQty())).toList();
        return new Built(new Preview(direction, mode, mode == ReturnMode.LIMIT_PRICE ? limitPct : null, band.exposureMin(),
                band.exposureMax(), total > 0 ? assets / total * ModulationDefaults.PERCENT : 0.0, first.gapUsd(), first.marginUsd(),
                firstDayUsd, dayCap, orderCap, first.capped(), days, estimatedTotal, legViews, warnings, minLink, excluded,
                split.noEligible()));
    }
}
