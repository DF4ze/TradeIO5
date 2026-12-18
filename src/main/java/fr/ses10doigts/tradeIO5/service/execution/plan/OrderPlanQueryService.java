package fr.ses10doigts.tradeIO5.service.execution.plan;

import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.AssetDto;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.EventDto;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.EventPageDto;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.PlanDto;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.StepDto;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderEvent;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlan;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlanAsset;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderEventRepository;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.execution.run.ExecutionBlockReason;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.market.instrument.ExecutionDefaults;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.entity.execution.OrderEventType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Lecture des plans d'ordres de l'utilisateur (base uniquement, aucun appel exchange). Jamais le plan d'un autre. */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPlanQueryService {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final RainbowLiveOrderPlanRepository planRepository;
    private final DomainClock clock;
    private final RainbowLiveOrderEventRepository eventRepository;

    /** Journal d'audit paginé d'un plan du propriétaire (lecture seule) ; plan d'un autre ou inexistant => vide (404). */
    @Transactional(readOnly = true)
    public Optional<EventPageDto> events(User user, Long planId, int page, int size) {
        int safeSize = safeSize(size);
        int safePage = safePage(page);
        return planRepository.findById(planId).filter(p -> p.getUser().getId().equals(user.getId()))
                .map(plan -> toEventPage(safePage, safeSize,
                        eventRepository.findByPlanOrderByIdAsc(plan, PageRequest.of(safePage, safeSize))));
    }

    public static int safeSize(int size) {
        return Math.max(1, Math.min(size, ExecutionDefaults.MAX_PAGE_SIZE));
    }

    public static int safePage(int page) {
        return Math.max(0, page);
    }

    public static EventPageDto toEventPage(int page, int size, Page<RainbowLiveOrderEvent> result) {
        List<EventDto> items = result.getContent().stream().map(e -> new EventDto(e.getId(), e.getStepId(), e.getClOrdId(),
                e.getType().name(), e.getPayload(), e.getCreatedAt())).toList();
        return new EventPageDto(page, size, result.getTotalElements(), items);
    }

    /** Filtres du journal, tous facultatifs : actif et wallet (un actif du plan correspond), statut du plan, raison de blocage. */
    public record PlanFilter(String assetSymbol, Long walletId, PlanStatus status, String blockReason) {
        public static PlanFilter none() {
            return new PlanFilter(null, null, null, null);
        }

        boolean matches(PlanDto plan) {
            if (status != null && plan.status() != status) {
                return false;
            }
            if (blockReason != null && !hasReason(plan)) {
                return false;
            }
            return (assetSymbol == null && walletId == null) || plan.assets().stream().anyMatch(a ->
                    (assetSymbol == null || assetSymbol.equalsIgnoreCase(a.assetSymbol()))
                            && (walletId == null || walletId.equals(a.walletId())));
        }

        private boolean hasReason(PlanDto plan) {
            return blockReason.equals(plan.blockReason())
                    || (plan.executionBlockReason() != null && plan.executionBlockReason().contains(blockReason))
                    || plan.assets().stream().anyMatch(a -> a.blockReason() != null && blockReason.equals(a.blockReason().name()));
        }
    }

    /** Plans courants (hors remplacés) entre deux jours inclus, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public List<PlanDto> plans(User user, LocalDate from, LocalDate to) {
        return plans(user, from, to, PlanFilter.none());
    }

    /** Idem, filtrés côté serveur (journal). */
    @Transactional(readOnly = true)
    public List<PlanDto> plans(User user, LocalDate from, LocalDate to, PlanFilter filter) {
        Instant now = clock.now();
        return planRepository.findByUserAndStatusNotAndDayBetweenOrderByDayDescCreatedAtDesc(user, PlanStatus.SUPERSEDED, from, to)
                .stream().map(p -> toDto(p, now, recordedCaps(p))).filter(filter::matches).toList();
    }

    @Transactional(readOnly = true)
    public Optional<PlanDto> latest(User user) {
        Instant now = clock.now();
        return planRepository.findFirstByUserAndStatusNotOrderByDayDescCreatedAtDesc(user, PlanStatus.SUPERSEDED)
                .map(p -> toDto(p, now, recordedCaps(p)));
    }

    /**
     * Plafond par ordre des plans exécutés avant l'enregistrement de {@code cap_usd} : il reste dans l'alerte d'audit « ordre limité »
     * ({@code capUsd}), rattachée à l'ordre par son {@code clOrdId}. Vide si le plan n'a pas été limité (aucune lecture d'événements).
     */
    private Map<String, BigDecimal> recordedCaps(RainbowLiveOrderPlan plan) {
        String reason = plan.getExecutionBlockReason();
        boolean needed = reason != null && reason.contains(ExecutionBlockReason.CLAMPED_SUFFIX)
                && plan.getAssets().stream().anyMatch(a -> a.getCapUsd() == null);
        if (!needed) {
            return Map.of();
        }
        Map<String, BigDecimal> caps = new HashMap<>();
        for (RainbowLiveOrderEvent e : eventRepository.findByPlanAndType(plan, OrderEventType.ALERT)) {
            try {
                JsonNode n = JSON.readTree(e.getPayload());
                if (e.getClOrdId() != null && n.hasNonNull("capUsd") && n.path("reason").asText("").endsWith(ExecutionBlockReason.CLAMPED_SUFFIX)) {
                    caps.put(e.getClOrdId(), new BigDecimal(n.get("capUsd").asText()));
                }
            } catch (Exception ex) {
                log.debug("Alerte de plafond illisible (plan {}) : {}", plan.getId(), ex.getMessage());
            }
        }
        return caps;
    }

    public static PlanDto toDto(RainbowLiveOrderPlan plan, Instant now) {
        return toDto(plan, now, Map.of());
    }

    private static PlanDto toDto(RainbowLiveOrderPlan plan, Instant now, Map<String, BigDecimal> caps) {
        List<AssetDto> assets = plan.getAssets().stream().map(a -> toDto(plan, a, caps)).toList();
        return new PlanDto(plan.getId(), plan.getDay(), plan.getRevision(), plan.effectiveStatus(now),
                plan.getMode().name(), plan.getTotalCostPct(), plan.getFeeTestLevel(), plan.getBlockReason(), plan.getCreatedAt(),
                plan.getExpiresAt(), plan.getExecutionBlockReason(), plan.getExecutionStartedAt(),
                plan.getExecutionFinishedAt(), assets, plan.unexecutedOnlySimulated());
    }

    private static AssetDto toDto(RainbowLiveOrderPlan plan, RainbowLiveOrderPlanAsset a, Map<String, BigDecimal> caps) {
        List<StepDto> steps = plan.getSteps().stream().filter(s -> s.getAssetSymbol().equals(a.getAssetSymbol())
                        && (s.getWalletId() == null || s.getWalletId().equals(a.getWalletId())))
                .map(s -> new StepDto(s.getRank(), s.getInstId(), s.getSide(), s.getOrdType().name(), s.getSz(), s.getPx(),
                        s.getQuoteAmount(), s.getClOrdId(), s.getFeePct(), s.getSpreadPct(), s.getSlippagePct(), s.getEstimation(),
                        s.getStatus(), s.getFilledSz(), s.getAvgFillPx(), s.getFeeAmount(), s.getFeeCurrency(), s.getReceivedAmount(),
                        s.getReceivedCurrency(), s.getRealSlippagePct(), s.getLastError()))
                .toList();
        return new AssetDto(a.getAssetSymbol(), a.getAction(), a.getOutcome(), a.getBlockReason(), a.getCostPct(),
                a.getFeeTestLevel(), a.getWarning(), steps, a.getWalletId(), a.getCarryInUsd(), a.getCarryOutUsd(), a.isSimulated(), a.getOrigin(),
                a.getCapUsd() != null ? a.getCapUsd() : steps.stream().map(StepDto::clOrdId).map(caps::get).filter(java.util.Objects::nonNull).findFirst().orElse(null),
                a.getSpentUsd());
    }
}
