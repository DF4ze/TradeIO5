package fr.ses10doigts.tradeIO5.service.execution.plan;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepSide;
import fr.ses10doigts.tradeIO5.model.dto.execution.PathEstimation;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveLiveBlock;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBindingRun;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlan;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.SizingCore;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlanAsset;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderStep;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepOrderType;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.TransitStock;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRunRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveRunRepository;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanAssetRepository;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowAtrConfig;
import org.springframework.data.domain.PageRequest;
import fr.ses10doigts.tradeIO5.repository.execution.TransitStockRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.PortfolioReading;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionSettings;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Plan d'ordres dry-run pour tous les utilisateurs actifs : lit les bindings et les blocs live du jour EN BASE (le
 * bench ne dépend pas du plan), appelle {@link OrderPlanner}, enregistre le plan (<b>rien n'est envoyé</b>). Une erreur sur
 * un utilisateur n'arrête jamais les autres ; pas de rattrapage des jours manquants. Mode {@code OFF} : aucun plan.
 */
@Slf4j
@Service
public class OrderPlanService {

    /** Récapitulatif d'un déclenchement (log + réponse de l'endpoint admin). */
    public record PlanSummary(LocalDate day, int planned, int blocked, int disabled, int unchanged,
                              int skipped, int errors) {
    }

    private enum UserResult { PLANNED, BLOCKED, DISABLED, UNCHANGED, SKIPPED }

    private final UserRepository userRepository;
    private final RainbowLiveBindingRepository bindingRepository;
    private final RainbowLiveBindingRunRepository runRepository;
    private final RainbowLiveOrderPlanRepository planRepository;
    private final RainbowLiveOrderPlanAssetRepository planAssetRepository;
    private final RainbowLiveRunRepository presetRunRepository;
    private final TransitStockRepository transitRepository;
    private final OrderPlanner planner;
    private final ExecutionSettings settings;
    private final DomainClock clock;
    private final TransactionTemplate transaction;

    /** Optionnel (absent des tests construits à la main) : suspension / attente de validation des liens, jamais d'ordre réel. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private fr.ses10doigts.tradeIO5.service.dca.atr.binding.LinkStateService linkStates;

    public OrderPlanService(UserRepository userRepository, RainbowLiveBindingRepository bindingRepository,
                            RainbowLiveBindingRunRepository runRepository, RainbowLiveOrderPlanRepository planRepository,
                            RainbowLiveOrderPlanAssetRepository planAssetRepository, RainbowLiveRunRepository presetRunRepository,
                            TransitStockRepository transitRepository, OrderPlanner planner, ExecutionSettings settings, DomainClock clock,
                            PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.bindingRepository = bindingRepository;
        this.runRepository = runRepository;
        this.planRepository = planRepository;
        this.planAssetRepository = planAssetRepository;
        this.presetRunRepository = presetRunRepository;
        this.transitRepository = transitRepository;
        this.planner = planner;
        this.settings = settings;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public PlanSummary planAll(LocalDate day) {
        if (!settings.planningEnabled()) {
            log.info("Plan d'ordres : mode {} => aucun plan (jour {})", settings.getMode(), day);
            return new PlanSummary(day, 0, 0, 0, 0, 0, 0);
        }
        int[] counts = new int[UserResult.values().length];
        int errors = 0;
        for (User user : userRepository.findByEnabledTrueAndArchivedAtIsNull()) {
            try {
                UserResult result = transaction.execute(status -> planUser(user, day, false));
                counts[result.ordinal()]++;
            } catch (Exception e) {
                errors++;
                log.error("Plan d'ordres : échec pour user={} jour {}", user.getId(), day, e);
            }
        }
        PlanSummary summary = new PlanSummary(day, counts[UserResult.PLANNED.ordinal()], counts[UserResult.BLOCKED.ordinal()],
                counts[UserResult.DISABLED.ordinal()], counts[UserResult.UNCHANGED.ordinal()], counts[UserResult.SKIPPED.ordinal()], errors);
        log.info("Plan d'ordres : {}", summary);
        return summary;
    }

    /**
     * Remise à zéro d'un plan : recalcule une nouvelle révision (même jour) même si les entrées n'ont pas changé.
     * Réservé aux plans courants dont AUCUNE étape n'est partie (statut PLANNED, expiré, BLOCKED, DISABLED ou CANCELLED, étapes toutes
     * PLANNED) : un plan dont des ordres ont été envoyés ne se rejoue jamais (réconciliation par clOrdId).
     *
     * @throws IllegalArgumentException plan inconnu, remplacé ou non réinitialisable
     */
    public PlanSummary resetPlan(Long planId) {
        if (!settings.planningEnabled()) {
            throw new IllegalArgumentException("Planification désactivée (mode " + settings.getMode() + ")");
        }
        RainbowLiveOrderPlan plan = planRepository.findById(planId).orElseThrow(() -> new IllegalArgumentException("Plan inconnu : " + planId));
        User user = plan.getUser();
        LocalDate day = plan.getDay();
        UserResult result = transaction.execute(status -> {
            RainbowLiveOrderPlan latest = planRepository.findFirstByUserAndDayOrderByRevisionDesc(user, day)
                    .orElseThrow(() -> new IllegalArgumentException("Plan inconnu : " + planId));
            if (!latest.getId().equals(planId)) {
                throw new IllegalArgumentException("Plan #" + planId + " déjà remplacé par la révision " + latest.getRevision());
            }
            requireResettable(latest, planId);
            return planUser(user, day, true);
        });
        PlanSummary summary = new PlanSummary(day, result == UserResult.PLANNED ? 1 : 0, result == UserResult.BLOCKED ? 1 : 0,
                result == UserResult.DISABLED ? 1 : 0, result == UserResult.UNCHANGED ? 1 : 0, result == UserResult.SKIPPED ? 1 : 0, 0);
        log.info("Plan d'ordres #{} réinitialisé : {}", planId, summary);
        return summary;
    }

    /** Utilisateur et jour d'un plan réinitialisable. */
    public record ResetTarget(User user, LocalDate day) {
    }

    /**
     * Valide qu'un plan est réinitialisable (sans rien modifier) : permet à l'appelant de recalculer le jour avant
     * {@link #resetPlan}, qui revalide.
     *
     * @throws IllegalArgumentException plan inconnu, remplacé ou non réinitialisable
     */
    public ResetTarget resetTarget(Long planId) {
        RainbowLiveOrderPlan plan = planRepository.findById(planId).orElseThrow(() -> new IllegalArgumentException("Plan inconnu : " + planId));
        return transaction.execute(status -> {
            RainbowLiveOrderPlan latest = planRepository.findFirstByUserAndDayOrderByRevisionDesc(plan.getUser(), plan.getDay())
                    .orElseThrow(() -> new IllegalArgumentException("Plan inconnu : " + planId));
            if (!latest.getId().equals(planId)) {
                throw new IllegalArgumentException("Plan #" + planId + " déjà remplacé par la révision " + latest.getRevision());
            }
            requireResettable(latest, planId);
            return new ResetTarget(latest.getUser(), latest.getDay());
        });
    }

    private void requireResettable(RainbowLiveOrderPlan latest, Long planId) {
        if (!isResettable(latest)) {
            throw new IllegalArgumentException("Plan #" + planId + " non réinitialisable (statut " + latest.effectiveStatus(clock.now())
                    + ", des ordres ont été envoyés ou sont à réconcilier)");
        }
    }

    private boolean isResettable(RainbowLiveOrderPlan latest) {
        PlanStatus effective = latest.effectiveStatus(clock.now());
        boolean statusOk = effective == PlanStatus.PLANNED || effective == PlanStatus.BLOCKED || effective == PlanStatus.EXPIRED
                || effective == PlanStatus.DISABLED || effective == PlanStatus.CANCELLED;
        return statusOk && latest.getSteps().stream().allMatch(st -> st.getStatus() == StepStatus.PLANNED);
    }

    /** Verdict de réinitialisation d'un plan (sans rien modifier) : source unique de l'éligibilité, unitaire comme groupée. */
    public enum ResetCheck { OK, NOT_FOUND, SUPERSEDED, NOT_RESETTABLE }

    public ResetCheck resetCheck(Long planId) {
        Optional<RainbowLiveOrderPlan> plan = planRepository.findById(planId);
        if (plan.isEmpty()) {
            return ResetCheck.NOT_FOUND;
        }
        if (!settings.planningEnabled()) {
            return ResetCheck.NOT_RESETTABLE;
        }
        ResetCheck check = transaction.execute(status -> {
            Optional<RainbowLiveOrderPlan> latest = planRepository.findFirstByUserAndDayOrderByRevisionDesc(plan.get().getUser(),
                    plan.get().getDay());
            if (latest.isEmpty()) {
                return ResetCheck.NOT_FOUND;
            }
            if (!latest.get().getId().equals(planId)) {
                return ResetCheck.SUPERSEDED;
            }
            return isResettable(latest.get()) ? ResetCheck.OK : ResetCheck.NOT_RESETTABLE;
        });
        return check == null ? ResetCheck.NOT_FOUND : check;
    }

    private UserResult planUser(User user, LocalDate day, boolean force) {
        List<RainbowLiveBinding> bindings = bindingRepository.findByUserOrderByPriorityAscAssetSymbolAsc(user);
        List<AssetInput> inputs = new ArrayList<>();
        boolean anyRun = false;
        for (RainbowLiveBinding binding : bindings) {
            Optional<RainbowLiveBindingRun> run = runRepository.findByBindingAndDay(binding, day);
            anyRun |= run.isPresent();
            Optional<RainbowLiveLiveBlock> live = run.map(RainbowLiveBindingRun::getLive).filter(RainbowLiveLiveBlock::hasLiveSnapshot);
            BigDecimal base = baseAmountOf(binding, day);
            String hold = linkStates == null || !binding.isExecutionEnabled() ? null : linkStates.of(binding).blockMessage();
            inputs.add(inputOf(binding, live.orElse(null),
                    transitOf(binding, live.map(RainbowLiveLiveBlock::getActionType).orElse(null)),
                    carryInOf(user, binding, day, base), base, hold));
        }
        if (!anyRun) {
            log.debug("Plan d'ordres : aucun run live pour user={} jour {}, ignoré", user.getId(), day);
            return UserResult.SKIPPED;
        }

        String hash = OrderPlanner.inputsHash(inputs);
        Optional<RainbowLiveOrderPlan> current = planRepository.findFirstByUserAndDayOrderByRevisionDesc(user, day);
        if (!force && current.isPresent() && current.get().getInputsHash().equals(hash)) {
            log.debug("Plan d'ordres inchangé user={} jour {}", user.getId(), day);
            return UserResult.UNCHANGED;
        }

        PlanDraft draft = planner.plan(inputs);
        Instant now = clock.now();
        RainbowLiveOrderPlan plan = RainbowLiveOrderPlan.builder().user(user).day(day)
                .revision(current.map(p -> p.getRevision() + 1).orElse(1)).status(draft.status()).mode(settings.getMode())
                .totalCostPct(draft.totalCostPct()).feeTestLevel(draft.feeTestLevel()).blockReason(draft.blockReason())
                .inputsHash(hash).createdAt(now).expiresAt(now.plus(settings.getPlanTtl())).build();
        draft.assets().forEach(a -> {
            BigDecimal base = inputs.stream().filter(i -> i.assetSymbol().equals(a.assetSymbol()) && Objects.equals(i.walletId(), a.walletId()))
                    .map(AssetInput::baseAmount).filter(Objects::nonNull).findFirst().orElse(null);
            plan.addAsset(RainbowLiveOrderPlanAsset.builder().assetSymbol(a.assetSymbol()).priority(a.priority())
                    .walletId(a.walletId()).action(a.action()).outcome(a.outcome()).blockReason(a.blockReason())
                    .costPct(a.costPct()).feeTestLevel(a.feeTestLevel()).warning(a.warning())
                    .carryInUsd(a.carryInUsd()).carryOutUsd(a.carryOutUsd()).baseAmount(base).simulated(a.simulated())
                    .origin(originOf(inputs, a)).build());
            a.steps().forEach(s -> plan.addStep(RainbowLiveOrderStep.builder().rank(s.rank()).assetSymbol(s.assetSymbol())
                    .instId(s.instId()).side(s.side()).ordType(StepOrderType.LIMIT_IOC).sz(s.sz()).px(s.px())
                    .quoteAmount(s.quoteAmount()).walletId(a.walletId())
                    .clOrdId(ClOrdIds.of(user.getId(), a.walletId(), s.assetSymbol(), day, s.rank()))
                    .feePct(s.feePct()).spreadPct(s.spreadPct()).slippagePct(s.slippagePct()).status(StepStatus.PLANNED)
                    .estimation(s.estimation() == null ? PathEstimation.BOOK : s.estimation()).build()));
        });
        current.ifPresent(previous -> {
            previous.setStatus(PlanStatus.SUPERSEDED);
            planRepository.saveAndFlush(previous);
            log.info("Plan d'ordres user={} jour {} : révision {} remplace la révision {}", user.getId(), day,
                    plan.getRevision(), previous.getRevision());
        });
        planRepository.save(plan);
        log.info("Plan d'ordres user={} jour {} : {} ({} étape(s)) expire à {}", user.getId(), day, plan.getStatus(),
                plan.getSteps().size(), plan.getExpiresAt());
        return switch (plan.getStatus()) {
            case BLOCKED -> UserResult.BLOCKED;
            case DISABLED -> UserResult.DISABLED;
            default -> UserResult.PLANNED;
        };
    }

    /** Origine (retour dans la bande) de l'entrée à l'origine de la ligne du plan ; nulle pour un ordre ordinaire. */
    private static PlanOrigin originOf(List<AssetInput> inputs, PlanDraft.AssetDraft draft) {
        return inputs.stream().filter(i -> i.assetSymbol().equals(draft.assetSymbol()) && i.priority() == draft.priority()
                        && Objects.equals(i.walletId(), draft.walletId())).map(AssetInput::origin).filter(Objects::nonNull)
                .findFirst().orElse(null);
    }

    /** Base amount du preset du binding au jour du plan (nul si le run du preset est absent). */
    private BigDecimal baseAmountOf(RainbowLiveBinding binding, LocalDate day) {
        return presetRunRepository.findByAffectationAndDay(binding.getAffectation(), day).map(run -> run.getConfig())
                .map(RainbowAtrConfig::getBaseAmount).map(BigDecimal::valueOf).orElse(null);
    }

    /**
     * Carry entrant du binding : carry sortant de la dernière ligne d'un plan courant ANTÉRIEUR au jour (peu importe l'écart : le
     * Rainbow n'achète pas tous les jours). Remis à zéro si le base amount a changé depuis (l'utilisateur qui monte sa mise ne
     * doit pas se retrouver avec un achat plus gros que prévu). Base inconnue d'un côté : carry conservé. Ignoré si le lien a été remis à zéro (`carryResetAt`) après la création de ce plan.
     */
    private BigDecimal carryInOf(User user, RainbowLiveBinding binding, LocalDate day, BigDecimal currentBase) {
        List<RainbowLiveOrderPlanAsset> rows = planAssetRepository.latestBefore(user, PlanStatus.SUPERSEDED, day,
                binding.getWallet().getId(), binding.getAssetSymbol(), PageRequest.of(0, 1));
        if (rows.isEmpty() || rows.getFirst().getCarryOutUsd() == null || rows.getFirst().getCarryOutUsd().signum() <= 0) {
            return BigDecimal.ZERO;
        }
        RainbowLiveOrderPlanAsset previous = rows.getFirst();
        if (binding.getCarryResetAt() != null && !previous.getPlan().getCreatedAt().isAfter(binding.getCarryResetAt())) {
            log.info("Carry ignoré user={} {} (wallet {}) : reset du {}", user.getId(), binding.getAssetSymbol(),
                    binding.getWallet().getId(), binding.getCarryResetAt());
            return BigDecimal.ZERO;
        }
        if (currentBase != null && previous.getBaseAmount() != null && previous.getBaseAmount().compareTo(currentBase) != 0) {
            log.info("Carry remis à zéro user={} {} (wallet {}) : base amount {} -> {}", user.getId(), binding.getAssetSymbol(),
                    binding.getWallet().getId(), previous.getBaseAmount(), currentBase);
            return BigDecimal.ZERO;
        }
        return previous.getCarryOutUsd();
    }

    /** Stock en transit actif du wallet visant l'actif du lien (devise -> quantité). */
    private Map<String, BigDecimal> transitOf(RainbowLiveBinding binding, RainbowLiveAction action) {
        StepSide side = action == RainbowLiveAction.SELL ? StepSide.SELL : StepSide.BUY;
        return transitRepository.findByWalletIdAndTargetAssetAndResolvedAtIsNull(binding.getWallet().getId(), binding.getAssetSymbol())
                .stream().filter(s -> (s.getFinishSide() == null ? StepSide.BUY : s.getFinishSide()) == side).collect(Collectors.toMap(TransitStock::getCurrency, TransitStock::getQuantity, BigDecimal::add));
    }

    private static AssetInput inputOf(RainbowLiveBinding binding, RainbowLiveLiveBlock block, Map<String, BigDecimal> transit,
                                      BigDecimal carryIn, BigDecimal base, String hold) {
        if (block == null) {
            return new AssetInput(binding.getAssetSymbol(), binding.getPriority(), binding.isExecutionEnabled(),
                    binding.getWallet().getId(), binding.getWallet().getWebProviderCode(), binding.getWallet().getCredential(),
                    null, null, null, null, Map.of(), transit, carryIn, base, binding.getPreferredRoute(), binding.isSimulation(),
                    minBuyOf(binding), hold, binding.getId());
        }
        return new AssetInput(binding.getAssetSymbol(), binding.getPriority(), binding.isExecutionEnabled(),
                binding.getWallet().getId(), binding.getWallet().getWebProviderCode(), binding.getWallet().getCredential(),
                block.getStatus(), block.getActionType(), decimal(block.getActionAmountUsdc()),
                decimal(block.getActionQuantity()), cashOf(binding, block), transit, carryIn, base, binding.getPreferredRoute(),
                binding.isSimulation(), minBuyOf(binding), hold, binding.getId(), originOf(block));
    }

    /** {@code RETURN} (retour appliqué), {@code SWITCH_REBUY} (rachat au switch) ou {@code SWITCH_EXIT} (sortie totale au switch), d'après le journal de modulation ; nul sinon. */
    private static PlanOrigin originOf(RainbowLiveLiveBlock block) {
        boolean order = block.getActionType() == RainbowLiveAction.BUY || block.getActionType() == RainbowLiveAction.SELL;
        if (order && SizingCore.returnAppliedIn(block.getModulation())) {
            return PlanOrigin.RETURN;
        }
        if (block.getActionType() == RainbowLiveAction.BUY && SizingCore.rebuyIn(block.getModulation())) {
            return PlanOrigin.SWITCH_REBUY;
        }
        return block.getActionType() == RainbowLiveAction.SELL && SizingCore.fullExitIn(block.getModulation()) ? PlanOrigin.SWITCH_EXIT : null;
    }

    private static BigDecimal minBuyOf(RainbowLiveBinding binding) {
        return decimal(binding.getMinBuyUsd());
    }

    private static Map<String, BigDecimal> cashOf(RainbowLiveBinding binding, RainbowLiveLiveBlock block) {
        return block.getStatus() == PortfolioStatus.OK
                ? PortfolioReading.fromSnapshot(block, binding.getAssetSymbol()).cashByMember().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> BigDecimal.valueOf(e.getValue())))
                : Map.of();
    }

    private static BigDecimal decimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }
}
