package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.telegrambots.exception.TelegramSendErrorReason;
import fr.ses10doigts.telegrambots.exception.TelegramSendException;
import fr.ses10doigts.telegrambots.model.TelegramBotInfo;
import fr.ses10doigts.telegrambots.model.TelegramBotStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramBotsGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("TelegramBotCheck : token rejeté = CRIT, polling arrêté depuis 1 h = WARN, aucun bot = aucun résultat")
class TelegramBotCheckTest {

    private TelegramBotsGateway bots;
    private TelegramBotCheck check;
    private DomainClock clock;
    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    @BeforeEach
    void setUp() {
        bots = mock(TelegramBotsGateway.class);
        clock = mock(DomainClock.class);
        when(clock.now()).thenReturn(NOW);
        check = new TelegramBotCheck(bots, clock);
        when(bots.pollingStatus(any())).thenReturn(Optional.empty());
    }

    private List<CheckResult> runWithUserBotOnly() {
        when(bots.available(TelegramBotRole.USER)).thenReturn(true);
        return check.run();
    }

    @Test
    @DisplayName("aucun bot configuré : pas de résultat")
    void none() {
        assertTrue(check.run().isEmpty());
    }

    @Test
    @DisplayName("bot sain : OK")
    void ok() {
        when(bots.info(any(), any())).thenReturn(new TelegramBotInfo(1L, "tradeio_bot"));
        List<CheckResult> r = runWithUserBotOnly();
        assertEquals(1, r.size());
        assertEquals("OK", r.getFirst().status().name());
    }

    @Test
    @DisplayName("token rejeté : CRIT")
    void tokenRejected() {
        when(bots.info(any(), any())).thenThrow(new TelegramSendException(TelegramSendErrorReason.UNAUTHORIZED, 401, null, "x", null));
        assertEquals("CRIT", runWithUserBotOnly().getFirst().status().name());
    }

    @Test
    @DisplayName("Telegram injoignable : inconnu, pas d'alarme")
    void unreachable() {
        when(bots.info(any(), any())).thenThrow(new TelegramSendException(TelegramSendErrorReason.UNAVAILABLE, null, null, "x", null));
        assertEquals("UNKNOWN", runWithUserBotOnly().getFirst().status().name());
    }

    @Test
    @DisplayName("polling arrêté : inconnu pendant 1 h, puis WARN")
    void pollingDown() {
        when(bots.pollingStatus(TelegramBotRole.USER)).thenReturn(Optional.of(new TelegramBotStatus("user", true, true, false, "boom")));
        assertEquals("UNKNOWN", runWithUserBotOnly().getFirst().status().name());
        when(clock.now()).thenReturn(NOW.plusSeconds(3600));
        assertEquals("WARN", check.run().getFirst().status().name());
    }
}
