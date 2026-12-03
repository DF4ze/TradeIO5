package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlan;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlanAsset;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderStep;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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

@DisplayName("PlanStrategyCheck : déroulement de la stratégie (plan partiel, expiré, plafonné), INFO si seule la simulation est concernée")
class PlanStrategyCheckTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    private RainbowLiveOrderPlanRepository plans;
    private PlanStrategyCheck check;
    private PlanProblemsCheck system;
    private final User user = User.builder().username("clem").build();

    @BeforeEach
    void setUp() {
        plans = mock(RainbowLiveOrderPlanRepository.class);
        check = new PlanStrategyCheck(plans, new FixedDomainClock(NOW));
        system = new PlanProblemsCheck(plans, new FixedDomainClock(NOW));
    }

    private RainbowLiveOrderPlan plan(long id, PlanStatus status) {
        return RainbowLiveOrderPlan.builder().id(id).user(user).day(LocalDate.of(2026, 11, 27)).status(status).build();
    }

    private static RainbowLiveOrderStep step(int rank, String asset, StepStatus status) {
        return RainbowLiveOrderStep.builder().rank(rank).assetSymbol(asset).status(status).build();
    }

    private static RainbowLiveOrderPlanAsset asset(String symbol, boolean simulated) {
        return RainbowLiveOrderPlanAsset.builder().assetSymbol(symbol).simulated(simulated).build();
    }

    private List<CheckResult> run(RainbowLiveOrderPlan... list) {
        when(plans.findAdminPlans(eq(PlanStatus.SUPERSEDED), any(), any(), isNull())).thenReturn(List.of(list));
        return check.run();
    }

    @Test
    @DisplayName("Identité : PLAN_STRATEGY, catégorie STRATEGY")
    void identity() {
        assertEquals("PLAN_STRATEGY", check.id());
        assertEquals(AlarmCategory.STRATEGY, check.category());
    }

    @Test
    @DisplayName("Cas Revolut / ETH : plan partiel dont le reste non exécuté est en simulation => INFO (jamais comptée), et rien côté SYSTEM")
    void partialWithOnlySimulatedLeftoverIsInfo() {
        RainbowLiveOrderPlan p = plan(52, PlanStatus.PARTIAL);
        p.getSteps().add(step(1, "ETH", StepStatus.FILLED));
        p.getSteps().add(step(1, "PAXG", StepStatus.PLANNED));
        p.getSteps().add(step(1, "TAO", StepStatus.PLANNED));
        p.addAsset(asset("ETH", false));
        p.addAsset(asset("PAXG", true));
        p.addAsset(asset("TAO", true));

        List<CheckResult> r = run(p);
        assertEquals(1, r.size());
        assertEquals(DoctorStatus.INFO, r.getFirst().status());
        assertEquals("plan#52 clem 2026-11-27", r.getFirst().subject());
        assertTrue(r.getFirst().message().contains("plan partiel"));
        assertTrue(system.run().isEmpty(), "ce n'est pas une panne : aucune alarme SYSTEM");
    }

    @Test
    @DisplayName("Plan partiel dont un step réel n'est pas exécuté => WARN ; plan expiré => STRATEGY aussi")
    void partialWithRealLeftoverWarns() {
        RainbowLiveOrderPlan partial = plan(1, PlanStatus.PARTIAL);
        partial.getSteps().add(step(1, "ETH", StepStatus.FILLED));
        partial.getSteps().add(step(1, "BTC", StepStatus.PLANNED));
        partial.addAsset(asset("ETH", false));
        partial.addAsset(asset("BTC", false));
        RainbowLiveOrderPlan expired = plan(2, PlanStatus.EXPIRED);

        List<CheckResult> r = run(partial, expired);
        assertEquals(2, r.size());
        assertEquals(DoctorStatus.WARN, r.get(0).status());
        assertEquals(DoctorStatus.WARN, r.get(1).status(), "aucun step : pas de simulation établie => WARN");
    }

    @Test
    @DisplayName("Ordre limité au plafond : INFO si l'actif plafonné est en simulation, WARN sinon (même sur un plan EXECUTED)")
    void clampedSeverityFollowsSimulation() {
        RainbowLiveOrderPlan real = plan(1, PlanStatus.EXECUTED);
        real.setExecutionBlockReason("ETH@1:CAP_ORDER_CLAMPED");
        real.addAsset(asset("ETH", false));
        RainbowLiveOrderPlan simulated = plan(2, PlanStatus.EXECUTED);
        simulated.setExecutionBlockReason("BTC@1:CAP_ORDER_CLAMPED");
        simulated.addAsset(asset("BTC", true));

        List<CheckResult> r = run(real, simulated);
        assertEquals(DoctorStatus.WARN, r.get(0).status());
        assertTrue(r.get(0).message().contains("LIMITÉ"));
        assertEquals(DoctorStatus.INFO, r.get(1).status());
    }

    @Test
    @DisplayName("Plan mixte (plafonné + step inconnu) : deux alarmes, une par catégorie, sous deux clés ; step inconnu jamais côté STRATEGY")
    void mixedPlanSplitsInTwo() {
        RainbowLiveOrderPlan p = plan(46, PlanStatus.EXECUTED);
        p.setExecutionBlockReason("ETH@1:CAP_ORDER_CLAMPED");
        p.getSteps().add(step(1, "ETH", StepStatus.UNKNOWN));
        p.addAsset(asset("ETH", false));

        List<CheckResult> strategy = run(p);
        assertEquals(1, strategy.size());
        assertTrue(strategy.getFirst().message().contains("LIMITÉ") && !strategy.getFirst().message().contains("inconnu"));
        List<CheckResult> sys = system.run();
        assertEquals(1, sys.size());
        assertEquals(DoctorStatus.CRIT, sys.getFirst().status());
        assertEquals(strategy.getFirst().subject(), sys.getFirst().subject(), "même sujet, clés d'alarme distinctes via l'id du contrôle");
    }

    @Test
    @DisplayName("FAILED dont le motif est de nature stratégie => STRATEGY (pas SYSTEM)")
    void failedWithStrategyReason() {
        RainbowLiveOrderPlan p = plan(1, PlanStatus.FAILED);
        p.setExecutionBlockReason("CAP_DAY");
        assertEquals(1, run(p).size());
        assertTrue(system.run().isEmpty());
    }

    private RainbowLiveOrderPlan partialOn(long id, int day, Instant createdAt) {
        RainbowLiveOrderPlan p = RainbowLiveOrderPlan.builder().id(id).user(User.builder().id(5L).username("clem").build()).day(LocalDate.of(2026, 11, day))
                .status(PlanStatus.PARTIAL).createdAt(createdAt).build();
        p.getSteps().add(step(1, "BTC", StepStatus.PLANNED));
        p.addAsset(asset("BTC", false));
        return p;
    }

    @Test
    @DisplayName("Persistance : un plan WARN est « gated » avec, pour début, la création du plan du 1er jour de la série consécutive du même user")
    void warnPlansCarryStreakStart() {
        Instant d25 = Instant.parse("2026-11-25T23:58:00Z");
        List<CheckResult> r = run(partialOn(1, 25, d25), partialOn(2, 26, Instant.parse("2026-11-26T23:58:00Z")), partialOn(3, 27, Instant.parse("2026-11-27T23:58:00Z")));
        CheckResult last = r.stream().filter(x -> x.subject().startsWith("plan#3")).findFirst().orElseThrow();
        assertTrue(last.persistenceGated());
        assertEquals(d25, last.persistingSince());
        assertEquals(5L, last.ownerUserId());
        CheckResult first = r.stream().filter(x -> x.subject().startsWith("plan#1")).findFirst().orElseThrow();
        assertEquals(d25, first.persistingSince());
    }

    @Test
    @DisplayName("Persistance : un jour sans défaut casse la série ; un verdict INFO (simulation) n'est jamais « gated »")
    void gapBreaksStreakAndInfoNotGated() {
        Instant d27 = Instant.parse("2026-11-27T23:58:00Z");
        List<CheckResult> r = run(partialOn(1, 25, Instant.parse("2026-11-25T23:58:00Z")), partialOn(3, 27, d27));
        assertEquals(d27, r.stream().filter(x -> x.subject().startsWith("plan#3")).findFirst().orElseThrow().persistingSince());

        RainbowLiveOrderPlan sim = partialOn(4, 27, d27);
        sim.getAssets().clear();
        sim.addAsset(asset("BTC", true));
        CheckResult info = run(sim).getFirst();
        assertEquals(DoctorStatus.INFO, info.status());
        assertEquals(false, info.persistenceGated());
    }
}
