package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlan;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderStep;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("PlanProblemsCheck")
class PlanProblemsCheckTest {

    private static final Instant NOW = Instant.parse("2026-11-06T10:00:00Z");

    private RainbowLiveOrderPlanRepository plans;
    private PlanProblemsCheck check;
    private final User user = User.builder().username("clem").build();

    @BeforeEach
    void setUp() {
        plans = mock(RainbowLiveOrderPlanRepository.class);
        check = new PlanProblemsCheck(plans, new FixedDomainClock(NOW));
    }

    private RainbowLiveOrderPlan plan(long id, PlanStatus status) {
        return RainbowLiveOrderPlan.builder().id(id).user(user).day(LocalDate.of(2026, 11, 5)).status(status).build();
    }

    private List<CheckResult> run(RainbowLiveOrderPlan... list) {
        when(plans.findAdminPlans(eq(PlanStatus.SUPERSEDED), any(), any(), isNull())).thenReturn(List.of(list));
        return check.run();
    }

    @Test
    @DisplayName("FAILED => CRIT (SYSTEM) ; PARTIAL / EXPIRED (déroulement de la stratégie), EXECUTED / PLANNED / BLOCKED => rien ici")
    void statuses() {
        List<CheckResult> r = run(plan(1, PlanStatus.FAILED), plan(2, PlanStatus.PARTIAL), plan(3, PlanStatus.EXPIRED),
                plan(4, PlanStatus.EXECUTED), plan(5, PlanStatus.PLANNED), plan(6, PlanStatus.BLOCKED));
        assertEquals(1, r.size());
        assertEquals(DoctorStatus.CRIT, r.get(0).status());
        assertEquals("plan#1 clem 2026-11-05", r.get(0).subject());
    }

    @Test
    @DisplayName("FAILED dont le motif est de nature stratégie (plafond) : pas une alarme SYSTEM")
    void failedWithStrategyReasonIsNotSystem() {
        RainbowLiveOrderPlan failed = plan(1, PlanStatus.FAILED);
        failed.setExecutionBlockReason("CAP_DAY");
        assertTrue(run(failed).isEmpty());
    }

    @Test
    @DisplayName("Identité : PLAN_PROBLEMS, catégorie SYSTEM")
    void identity() {
        assertEquals("PLAN_PROBLEMS", check.id());
        assertEquals(fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory.SYSTEM, check.category());
    }

    @Test
    @DisplayName("EXECUTING : OK au début, CRIT quand il traîne au-delà du seuil")
    void stuckExecuting() {
        RainbowLiveOrderPlan fresh = plan(1, PlanStatus.EXECUTING);
        fresh.setExecutionStartedAt(NOW.minus(Duration.ofMinutes(5)));
        assertTrue(run(fresh).isEmpty());

        RainbowLiveOrderPlan stuck = plan(2, PlanStatus.EXECUTING);
        stuck.setExecutionStartedAt(NOW.minus(Duration.ofMinutes(45)));
        List<CheckResult> r = run(stuck);
        assertEquals(1, r.size());
        assertEquals(DoctorStatus.CRIT, r.getFirst().status());
    }

    @Test
    @DisplayName("step UNKNOWN sur plan EXECUTING : WARN pendant la réconciliation auto, CRIT au-delà")
    void unknownDuringAutoReconcile() {
        RainbowLiveOrderPlan early = plan(1, PlanStatus.EXECUTING);
        early.setExecutionStartedAt(NOW.minus(Duration.ofMinutes(10)));
        early.getSteps().add(RainbowLiveOrderStep.builder().rank(1).assetSymbol("ETH").status(StepStatus.UNKNOWN).build());
        assertEquals(DoctorStatus.WARN, run(early).getFirst().status());

        RainbowLiveOrderPlan late = plan(2, PlanStatus.EXECUTING);
        late.setExecutionStartedAt(NOW.minus(Duration.ofMinutes(40)));
        late.getSteps().add(RainbowLiveOrderStep.builder().rank(1).assetSymbol("ETH").status(StepStatus.UNKNOWN).build());
        assertEquals(DoctorStatus.CRIT, run(late).getFirst().status());
    }

    @Test
    @DisplayName("step UNKNOWN => CRIT, step REJECTED => WARN, même sur un plan EXECUTED")
    void stepProblems() {
        RainbowLiveOrderPlan unknown = plan(1, PlanStatus.EXECUTED);
        unknown.getSteps().add(RainbowLiveOrderStep.builder().rank(2).assetSymbol("BTC").status(StepStatus.UNKNOWN).build());
        RainbowLiveOrderPlan rejected = plan(2, PlanStatus.EXECUTED);
        rejected.getSteps().add(RainbowLiveOrderStep.builder().rank(1).assetSymbol("ETH").status(StepStatus.REJECTED).build());
        List<CheckResult> r = run(unknown, rejected);
        assertEquals(DoctorStatus.CRIT, r.get(0).status());
        assertEquals(DoctorStatus.WARN, r.get(1).status());
    }

    @Test
    @DisplayName("Ordre limité au plafond (motif *_CLAMPED) : relève de PLAN_STRATEGY, rien côté SYSTEM")
    void clampedOrderIsNotSystem() {
        RainbowLiveOrderPlan clamped = plan(1, PlanStatus.EXECUTED);
        clamped.setExecutionBlockReason("ETH@1:CAP_ORDER_CLAMPED");
        assertTrue(run(clamped).isEmpty());
    }

    @Test
    @DisplayName("Plan à la fois plafonné (STRATEGY) et step inconnu (SYSTEM) : l'alarme SYSTEM ne parle que du step")
    void mixedPlanKeepsOnlySystemPart() {
        RainbowLiveOrderPlan mixed = plan(1, PlanStatus.EXECUTED);
        mixed.setExecutionBlockReason("ETH@1:CAP_ORDER_CLAMPED");
        mixed.getSteps().add(RainbowLiveOrderStep.builder().rank(1).assetSymbol("ETH").status(StepStatus.UNKNOWN).build());
        List<CheckResult> r = run(mixed);
        assertEquals(1, r.size());
        assertTrue(r.getFirst().message().contains("état inconnu"));
        assertTrue(!r.getFirst().message().contains("LIMITÉ"));
    }
}
