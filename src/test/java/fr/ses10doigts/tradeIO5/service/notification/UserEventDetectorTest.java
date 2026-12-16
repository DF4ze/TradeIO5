package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.AssetDto;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.PlanDto;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLivePassBlock;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveRun;
import fr.ses10doigts.tradeIO5.model.entity.execution.AssetPlanOutcome;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("UserEventDetector : switch de régime, ordre limité, carry, textes hors application")
class UserEventDetectorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    private static RainbowLiveRun run(LocalDate day, String set, String hash) {
        RainbowLivePassBlock signal = new RainbowLivePassBlock();
        signal.setActiveSet(set);
        signal.setConfigHash(hash);
        RainbowLiveRun run = new RainbowLiveRun();
        run.setDay(day);
        run.setSignal(signal);
        return run;
    }

    private static Optional<NotificationEvent> detect(RainbowLiveRun before, RainbowLiveRun last) {
        return UserEventDetector.regimeSwitch(4L, "BTC", before, last, TODAY);
    }

    @Test
    @DisplayName("switch : jours consécutifs récents, même config, jeu différent")
    void regimeSwitch() {
        RainbowLiveRun bull = run(TODAY.minusDays(1), "UP", "h");
        assertEquals("REGIME_SWITCH:4:2026-12-04", detect(bull, run(TODAY, "DOWN", "h")).orElseThrow().dedupKey());
        assertTrue(detect(bull, run(TODAY, "UP", "h")).isEmpty());
        assertTrue(detect(bull, run(TODAY, "DOWN", "autre")).isEmpty(), "réglage modifié : pas un switch");
        assertTrue(detect(run(TODAY.minusDays(3), "UP", "h"), run(TODAY, "DOWN", "h")).isEmpty(), "trou dans les runs");
        assertTrue(detect(run(TODAY.minusDays(3), "UP", "h"), run(TODAY.minusDays(2), "DOWN", "h")).isEmpty(), "ancien");
    }

    private static PlanDto plan(String reason) {
        return new PlanDto(1L, TODAY, 1, PlanStatus.EXECUTED, "LIVE", null, null, null, Instant.EPOCH, Instant.EPOCH, reason, null, null,
                List.of(), false);
    }

    @Test
    @DisplayName("ordre limité au plafond : lu dans le motif d'exécution")
    void clamped() {
        assertTrue(UserEventDetector.clamped(plan(null)).isEmpty());
        assertEquals("ORDER_CLAMPED:2026-12-04", UserEventDetector.clamped(plan("BTC@1:CAP_ORDER_CLAMPED")).orElseThrow().dedupKey());
    }

    private static AssetDto line(String asset, long walletId, String carryOut, boolean simulated) {
        return new AssetDto(asset, RainbowLiveAction.BUY, AssetPlanOutcome.BLOCKED, PlanBlockReason.BELOW_MIN, null, null, null, List.of(), walletId,
                BigDecimal.ZERO, new BigDecimal(carryOut), simulated);
    }

    private static PlanDto planOf(AssetDto... assets) {
        return new PlanDto(1L, TODAY, 1, PlanStatus.BLOCKED, "LIVE", null, null, null, Instant.EPOCH, Instant.EPOCH, null, null, null,
                List.of(assets), false);
    }

    @Test
    @DisplayName("carry : une notification par lien dont le report sortant est positif, clé stable (pas de doublon)")
    void carryOpensPerLink() {
        List<NotificationEvent> events = UserEventDetector.carries(planOf(line("BTC", 7L, "4.2", false), line("ETH", 7L, "0", false), line("BTC", 8L, "1", false)));
        assertEquals(List.of("CARRY:7:BTC", "CARRY:8:BTC"), events.stream().map(NotificationEvent::dedupKey).toList());
        assertEquals("BTC", events.getFirst().assetSymbol());
        assertTrue(events.getFirst().message().contains("4.20 USDC"));
        assertEquals("CARRY:7:BTC", UserEventDetector.carries(planOf(line("BTC", 7L, "9.5", false))).getFirst().dedupKey(), "report cumulé : même clé");
    }

    @Test
    @DisplayName("carry : retombé à 0 ou simulation seule => aucun événement (la notification ouverte se clôt)")
    void carryClosesAndIgnoresSimulation() {
        assertTrue(UserEventDetector.carries(planOf(line("BTC", 7L, "0", false))).isEmpty());
        assertTrue(UserEventDetector.carries(planOf(line("BTC", 7L, "4.2", true))).isEmpty());
        assertTrue(UserEventDetector.carries(planOf()).isEmpty());
    }

    @Test
    @DisplayName("hors application : les nouveaux types ne sortent ni montant ni solde")
    void offAppTextsCarryNoAmount() {
        for (NotificationType type : NotificationType.values()) {
            if (type == NotificationType.DAILY_RECAP) {
                continue;
            }
            Notification n = Notification.builder().flow(NotificationFlow.USER).type(type).severity(NotificationSeverity.INFO)
                    .dedupKey("K").assetSymbol("BTC")
                    .message(type == NotificationType.CASH_LOW ? "w 3 j\nw : 1234 USDC" : "solde 1234,56 USDC").build();
            assertFalse(NotificationTexts.body(n).contains("1234"), type.name());
        }
    }
}
