package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlan;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlanAsset;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderStep;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveExecutionService;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.execution.run.ExecutionBlockReason;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Socle des deux contrôles de plans d'ordres récents ({@link PlanProblemsCheck} SYSTEM, {@link PlanStrategyCheck} STRATEGY) : un évaluateur
 * unique classe chaque problème d'un plan, chaque contrôle ne garde que sa catégorie. Un plan peut donc produire deux alarmes (une par catégorie)
 * sous deux clés distinctes. Un verdict par plan courant des {@link DoctorDefaults#PLAN_WINDOW_DAYS} derniers jours ; un plan remplacé ou sorti
 * de la fenêtre résout son alarme.
 * <p>
 * Règle : SYSTEM = l'exécution ne s'est pas déroulée comme elle le devait (échec, bloqué, issue d'ordre inconnue, rejet : dans le doute SYSTEM) ;
 * STRATEGY = l'exécution a fait ce qu'elle devait mais le résultat diffère du voulu (plan partiel ou expiré, ordre limité au plafond), ou un échec
 * dont le motif de blocage est lui-même de nature STRATEGY ({@link ExecutionBlockReason#categoryOf}). Sévérité STRATEGY : INFO quand ce qui n'a
 * pas été exécuté ne concerne que des actifs en simulation, WARN sinon.
 */
abstract class AbstractPlanCheck implements DoctorCheck {

    /** {@code ETH@1:CAP_ORDER_CLAMPED} : actif, rang, motif. */
    private static final Pattern CLAMPED = Pattern.compile("([A-Z0-9]+)@\\d+:[A-Z_]*" + ExecutionBlockReason.CLAMPED_SUFFIX);

    private final RainbowLiveOrderPlanRepository plans;
    private final DomainClock clock;

    /** Seuil de persistance (jours) avant qu'un défaut STRATEGY WARN soit effectif : sert à élargir la fenêtre de lecture ({@link DoctorDefaults#STRATEGY_WARN_AFTER_DAYS}). */
    @org.springframework.beans.factory.annotation.Value(DoctorDefaults.STRATEGY_WARN_AFTER_DAYS)
    @lombok.Setter
    private int strategyWarnAfterDays = DoctorDefaults.STRATEGY_WARN_AFTER_DAYS_DEFAULT;

    AbstractPlanCheck(RainbowLiveOrderPlanRepository plans, DomainClock clock) {
        this.plans = plans;
        this.clock = clock;
    }

    record Problem(AlarmCategory category, DoctorStatus status, String text) {
    }

    /** Plan et problèmes de la catégorie du contrôle (identité du plan : pas de {@code equals} d'entité). */
    private record Evaluated(RainbowLiveOrderPlan plan, List<Problem> mine) {
    }

    @Override
    public DoctorFamily family() {
        return DoctorFamily.EXECUTION;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CheckResult> run() {
        Instant now = clock.now();
        LocalDate today = RainbowLiveExecutionService.dayFor(now);
        List<CheckResult> results = new ArrayList<>();
        boolean strategy = category() == AlarmCategory.STRATEGY;
        // STRATEGY : on lit plus loin que la fenêtre d'alarmes pour mesurer la série de jours en défaut (seuil de persistance).
        int lookback = strategy ? Math.max(DoctorDefaults.PLAN_WINDOW_DAYS, strategyWarnAfterDays) + 1 : DoctorDefaults.PLAN_WINDOW_DAYS;
        LocalDate shown = today.minusDays(DoctorDefaults.PLAN_WINDOW_DAYS);
        List<RainbowLiveOrderPlan> window = plans.findAdminPlans(PlanStatus.SUPERSEDED, today.minusDays(lookback), today, null);
        Map<Long, Map<LocalDate, RainbowLiveOrderPlan>> warnDays = new HashMap<>();
        List<Evaluated> evaluated = new ArrayList<>();
        for (RainbowLiveOrderPlan plan : window) {
            List<Problem> mine = problems(plan, now).stream().filter(p -> p.category() == category()).toList();
            evaluated.add(new Evaluated(plan, mine));
            if (strategy && mine.stream().anyMatch(p -> p.status() == DoctorStatus.WARN)) {
                warnDays.computeIfAbsent(plan.getUser().getId(), k -> new HashMap<>()).put(plan.getDay(), plan);
            }
        }
        for (Evaluated e : evaluated) {
            RainbowLiveOrderPlan plan = e.plan();
            List<Problem> mine = e.mine();
            if (mine.isEmpty() || plan.getDay().isBefore(shown)) {
                continue;
            }
            DoctorStatus status = mine.stream().map(Problem::status).max((a, b) -> Integer.compare(a.severityRank(), b.severityRank())).orElseThrow();
            String subject = "plan#" + plan.getId() + " " + plan.getUser().getUsername() + " " + plan.getDay();
            CheckResult result = new CheckResult(subject, status, String.join(" ; ", mine.stream().map(Problem::text).toList()))
                    .forUser(plan.getUser().getId());
            if (strategy && status == DoctorStatus.WARN) {
                result = result.gated(streakStart(warnDays.getOrDefault(plan.getUser().getId(), Map.of()), plan));
            }
            results.add(result);
        }
        return results;
    }

    /** Début de la série de jours consécutifs en défaut (WARN) de ce user se terminant à ce plan : création du plan du premier jour de la série. */
    static Instant streakStart(Map<LocalDate, RainbowLiveOrderPlan> warnDays, RainbowLiveOrderPlan plan) {
        RainbowLiveOrderPlan first = plan;
        LocalDate day = plan.getDay().minusDays(1);
        while (warnDays.containsKey(day)) {
            first = warnDays.get(day);
            day = day.minusDays(1);
        }
        return first.getCreatedAt();
    }

    /** Tous les problèmes d'un plan, toutes catégories confondues (chaque contrôle filtre la sienne). */
    List<Problem> problems(RainbowLiveOrderPlan plan, Instant now) {
        List<Problem> out = new ArrayList<>();
        String planReason = plan.getExecutionBlockReason();
        switch (plan.getStatus()) {
            case FAILED -> {
                AlarmCategory c = ExecutionBlockReason.categoryOf(planReason);
                out.add(new Problem(c, c == AlarmCategory.SYSTEM ? DoctorStatus.CRIT : strategySeverity(plan),
                        "plan en échec" + reason(planReason)));
            }
            case PARTIAL -> {
                AlarmCategory c = planReason == null || planReason.isBlank() ? AlarmCategory.STRATEGY : ExecutionBlockReason.categoryOf(planReason);
                out.add(new Problem(c, c == AlarmCategory.SYSTEM ? DoctorStatus.WARN : strategySeverity(plan), "plan partiel" + reason(planReason)));
            }
            case EXPIRED -> out.add(new Problem(AlarmCategory.STRATEGY, strategySeverity(plan), "plan expiré"));
            case EXECUTING -> {
                Instant started = plan.getExecutionStartedAt();
                if (started != null && Duration.between(started, now).toMinutes() >= DoctorDefaults.PLAN_STUCK_MINUTES) {
                    out.add(new Problem(AlarmCategory.SYSTEM, DoctorStatus.CRIT, "bloqué en EXECUTING depuis " + started));
                }
            }
            default -> {
                // PLANNED, BLOCKED (cas normal), DISABLED, EXECUTED : rien à signaler au niveau du plan
            }
        }
        if (planReason != null && planReason.contains(ExecutionBlockReason.CLAMPED_SUFFIX)) {
            out.add(new Problem(AlarmCategory.STRATEGY, clampedSeverity(plan, planReason),
                    "⚠️ ordre LIMITÉ au plafond par ordre (" + planReason + ") : montant réellement acheté < montant voulu par le signal"));
        }
        for (RainbowLiveOrderStep step : plan.getSteps()) {
            if (step.getStatus() == StepStatus.UNKNOWN) {
                Instant started = plan.getExecutionStartedAt();
                boolean autoReconciling = plan.getStatus() == PlanStatus.EXECUTING && started != null
                        && Duration.between(started, now).toMinutes() < DoctorDefaults.PLAN_STUCK_MINUTES;
                out.add(new Problem(AlarmCategory.SYSTEM, autoReconciling ? DoctorStatus.WARN : DoctorStatus.CRIT,
                        "step #" + step.getRank() + " " + step.getAssetSymbol() + " état inconnu" + (autoReconciling ? " (réconciliation auto en cours)" : "")));
            } else if (step.getStatus() == StepStatus.REJECTED) {
                out.add(new Problem(AlarmCategory.SYSTEM, DoctorStatus.WARN, "step #" + step.getRank() + " " + step.getAssetSymbol() + " rejeté"));
            }
        }
        return out;
    }

    /** INFO si tout ce qui n'a pas été exécuté concerne des actifs en simulation (rien de réel n'est empêché), sinon WARN. */
    private static DoctorStatus strategySeverity(RainbowLiveOrderPlan plan) {
        List<RainbowLiveOrderStep> unexecuted = plan.getSteps().stream().filter(s -> s.getStatus() != StepStatus.FILLED).toList();
        boolean simulationOnly = !unexecuted.isEmpty() && unexecuted.stream().allMatch(s -> simulated(plan, s.getAssetSymbol(), s.getWalletId()));
        return simulationOnly ? DoctorStatus.INFO : DoctorStatus.WARN;
    }

    /** Ordre limité au plafond : INFO si les actifs concernés (lus dans le motif) sont tous en simulation, WARN sinon (ou motif illisible). */
    private static DoctorStatus clampedSeverity(RainbowLiveOrderPlan plan, String reason) {
        Matcher m = CLAMPED.matcher(reason);
        boolean any = false;
        while (m.find()) {
            any = true;
            if (!simulated(plan, m.group(1), null)) {
                return DoctorStatus.WARN;
            }
        }
        return any ? DoctorStatus.INFO : DoctorStatus.WARN;
    }

    /** Vrai si l'actif (et le wallet, s'il est connu) est joué en simulation dans ce plan. */
    private static boolean simulated(RainbowLiveOrderPlan plan, String asset, Long walletId) {
        List<RainbowLiveOrderPlanAsset> matching = plan.getAssets().stream()
                .filter(a -> Objects.equals(a.getAssetSymbol(), asset) && (walletId == null || Objects.equals(a.getWalletId(), walletId))).toList();
        return !matching.isEmpty() && matching.stream().allMatch(RainbowLiveOrderPlanAsset::isSimulated);
    }

    private static String reason(String reason) {
        return reason == null || reason.isBlank() ? "" : " (" + reason + ")";
    }
}
