package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.PlanDto;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLivePassBlock;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveRun;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("UserEventDetector : switch de régime, ordre limité, textes hors application")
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

    @Test
    @DisplayName("hors application : les nouveaux types ne sortent ni montant ni solde")
    void offAppTextsCarryNoAmount() {
        for (NotificationType type : NotificationType.values()) {
            if (type == NotificationType.DAILY_RECAP) {
                continue;
            }
            Notification n = Notification.builder().flow(NotificationFlow.USER).type(type).severity(NotificationSeverity.INFO)
                    .dedupKey("K").assetSymbol("BTC").message("solde 1234,56 USDC").build();
            assertFalse(NotificationTexts.body(n).contains("1234"), type.name());
        }
    }
}
