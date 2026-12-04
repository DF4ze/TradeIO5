package fr.ses10doigts.tradeIO5.service.preferences;

import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.AssetDto;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.StepDto;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepSide;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationPreference;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationPreferenceRepository;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import fr.ses10doigts.tradeIO5.service.notification.NotificationPreferenceService;
import fr.ses10doigts.tradeIO5.model.dto.AlertDto;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveWalletDtos.LiveAssetDto;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveWalletDtos.LiveSnapshotDto;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveWalletDtos.TransitDto;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.PlanDto;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveWalletQueryService;
import fr.ses10doigts.tradeIO5.service.execution.plan.OrderPlanQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Alertes utilisateur : dérivées des statuts, types coupés exclus")
class UserAlertServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-20T12:00:00Z");

    private final RainbowLiveWalletQueryService wallet = mock(RainbowLiveWalletQueryService.class);
    private final OrderPlanQueryService plans = mock(OrderPlanQueryService.class);
    private final NotificationPreferenceRepository rows = mock(NotificationPreferenceRepository.class);
    private final UserAlertService service = new UserAlertService(wallet, plans, new NotificationPreferenceService(rows),
            new FixedDomainClock(NOW));
    private final User user = User.builder().username("alice").build();

    @BeforeEach
    void setUp() {
        when(plans.latest(any())).thenReturn(Optional.empty());
    }

    private static LiveSnapshotDto snapshot(PortfolioStatus status, RainbowLiveAction action, LiveBlockReason reason) {
        return new LiveSnapshotDto(LocalDate.of(2026, 10, 20), status, Instant.EPOCH, 10.0, Map.of(), 0.0, 0.0, 0.0, reason,
                action, null, null, null);
    }

    private static LiveAssetDto asset(String tradability, List<TransitDto> transit, LiveSnapshotDto snapshot) {
        return new LiveAssetDto("BTC", 7L, 1L, "p", 2L, "OKX", "OKX", 100, 0, tradability, null, false, false, false, null, transit,
                snapshot);
    }

    @Test
    @DisplayName("Tout va bien : aucune alerte")
    void nothingToReport() {
        when(wallet.liveAssets(any())).thenReturn(List.of(asset("OK", List.of(),
                snapshot(PortfolioStatus.OK, RainbowLiveAction.BUY, LiveBlockReason.NONE))));
        assertTrue(service.alerts(user).isEmpty());
    }

    @Test
    @DisplayName("Achat bloqué, clé rejetée, données indisponibles, transit : une alerte par cause")
    void derivedFromStatuses() {
        when(wallet.liveAssets(any())).thenReturn(List.of(
                asset("CREDENTIAL_INVALID", List.of(new TransitDto("BTC", BigDecimal.ONE, "BUY", Instant.EPOCH)),
                        snapshot(PortfolioStatus.UNAVAILABLE, RainbowLiveAction.NONE, LiveBlockReason.UNAVAILABLE)),
                asset("OK", List.of(), snapshot(PortfolioStatus.OK, RainbowLiveAction.BLOCKED, LiveBlockReason.INSUFFICIENT_CASH))));

        Set<AlertType> types = EnumSet.noneOf(AlertType.class);
        service.alerts(user).stream().map(AlertDto::type).forEach(types::add);
        assertEquals(EnumSet.of(AlertType.CREDENTIAL_PROBLEM, AlertType.DATA_UNAVAILABLE, AlertType.TRANSIT_STOCK,
                AlertType.BUY_BLOCKED), types);
    }

    private static PlanDto plan(PlanStatus status, String executionBlockReason, boolean unexecutedOnlySimulated) {
        return new PlanDto(1L, LocalDate.of(2026, 10, 20), 1, status, "LIVE", null, null, null, Instant.EPOCH, Instant.EPOCH,
                executionBlockReason, null, null, List.of(), unexecutedOnlySimulated);
    }

    @Test
    @DisplayName("Plan partiel : alerte seulement si du réel reste inexécuté ou si l'exécuteur donne un motif")
    void partialPlanOnlySimulated() {
        when(wallet.liveAssets(any())).thenReturn(List.of());
        when(plans.latest(any())).thenReturn(Optional.of(plan(PlanStatus.PARTIAL, null, true)));
        assertTrue(service.alerts(user).isEmpty());
        when(plans.latest(any())).thenReturn(Optional.of(plan(PlanStatus.PARTIAL, null, false)));
        assertEquals(AlertType.PLAN_INCOMPLETE, service.alerts(user).getFirst().type());
        when(plans.latest(any())).thenReturn(Optional.of(plan(PlanStatus.PARTIAL, "BTC@1:CAP_ORDER_CLAMPED", true)));
        assertEquals(AlertType.PLAN_INCOMPLETE, service.alerts(user).getFirst().type());
        when(plans.latest(any())).thenReturn(Optional.of(plan(PlanStatus.FAILED, null, true)));
        assertEquals(AlertType.PLAN_PROBLEM, service.alerts(user).getFirst().type());
    }

    private static StepDto step(StepStatus status) {
        return new StepDto(1, "BTC-USDC", StepSide.BUY, "market", null, null, null, "c", null, null, null, null, status, null, null, null,
                null, null, null, null, null);
    }

    private static PlanDto planWith(PlanStatus status, Instant startedAt, boolean simulated, StepStatus... steps) {
        AssetDto asset = new AssetDto("BTC", RainbowLiveAction.BUY, null, null, null, null, null,
                Arrays.stream(steps).map(UserAlertServiceTest::step).toList(), 1L, null, null, simulated);
        return new PlanDto(1L, LocalDate.of(2026, 10, 20), 1, status, "LIVE", null, null, null, Instant.EPOCH, Instant.EPOCH,
                null, startedAt, null, List.of(asset), false);
    }

    private List<AlertType> typesOf(PlanDto plan) {
        when(wallet.liveAssets(any())).thenReturn(List.of());
        when(plans.latest(any())).thenReturn(Optional.of(plan));
        return service.derive(user).stream().map(AlertDto::type).toList();
    }

    @Test
    @DisplayName("Plan expiré : alerte seulement s'il restait une étape réelle à exécuter")
    void expiredPlan() {
        assertEquals(List.of(AlertType.PLAN_INCOMPLETE), typesOf(planWith(PlanStatus.EXPIRED, null, false, StepStatus.PLANNED)));
        assertTrue(typesOf(planWith(PlanStatus.EXPIRED, null, true, StepStatus.PLANNED)).isEmpty());
        assertTrue(typesOf(planWith(PlanStatus.EXPIRED, null, false)).isEmpty());
    }

    @Test
    @DisplayName("Ordre à l'issue inconnue : étape UNKNOWN, ou exécution sans fin au-delà du délai de réconciliation")
    void unknownOutcome() {
        Instant recent = NOW.minus(Duration.ofMinutes(5));
        Instant old = NOW.minus(Duration.ofMinutes(DoctorDefaults.PLAN_STUCK_MINUTES + 1));
        assertTrue(typesOf(planWith(PlanStatus.EXECUTING, recent, false, StepStatus.UNKNOWN)).isEmpty());
        assertEquals(List.of(AlertType.ORDER_UNKNOWN), typesOf(planWith(PlanStatus.EXECUTING, old, false, StepStatus.SUBMITTED)));
        assertTrue(typesOf(planWith(PlanStatus.EXECUTED, old, false, StepStatus.FILLED)).isEmpty());
        assertTrue(typesOf(planWith(PlanStatus.PARTIAL, recent, false, StepStatus.UNKNOWN)).contains(AlertType.ORDER_UNKNOWN));
    }

    @Test
    @DisplayName("Case App décochée : plus de bannière, mais l'alerte reste dérivée pour les notifications ; critique : toujours affichée")
    void hiddenFromApp() {
        when(wallet.liveAssets(any())).thenReturn(List.of(asset("CREDENTIAL_INVALID", List.of(),
                snapshot(PortfolioStatus.OK, RainbowLiveAction.BLOCKED, LiveBlockReason.INSUFFICIENT_CASH))));
        when(rows.findByUser(user)).thenReturn(List.of(off("BUY_BLOCKED"), off("CREDENTIAL_PROBLEM")));
        assertEquals(List.of(AlertType.CREDENTIAL_PROBLEM), service.alerts(user).stream().map(AlertDto::type).toList());
        assertEquals(2, service.derive(user).size());
    }

    private NotificationPreference off(String code) {
        return NotificationPreference.builder().user(user).eventCode(code).channel(PreferenceChannel.ON_APP).enabled(false).build();
    }
}
