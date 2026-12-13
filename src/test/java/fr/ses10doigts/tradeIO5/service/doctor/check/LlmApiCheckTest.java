package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.service.connector.LlmAccountClient;
import fr.ses10doigts.tradeIO5.service.connector.LlmCallMonitor;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("LlmApiCheck - crédit et appels LLM")
class LlmApiCheckTest {

    private final LlmCallMonitor monitor = new LlmCallMonitor();
    private final LlmAccountClient account = mock(LlmAccountClient.class);
    private final LlmApiCheck check = new LlmApiCheck(monitor, account, new FixedDomainClock(Instant.parse("2026-12-13T12:00:00Z")));

    @Test
    @DisplayName("aucun appel => inconnu ; crédit sous le seuil => WARN")
    void noCallAndLowCredit() {
        when(account.remainingUsd()).thenReturn(Optional.of(new BigDecimal("0.25")));
        var results = check.run();
        assertEquals(DoctorStatus.UNKNOWN, results.getFirst().status());
        assertEquals(DoctorStatus.WARN, results.getLast().status());
    }

    @Test
    @DisplayName("402 => CRIT, puis OK au succès suivant")
    void noCreditThenRecovery() {
        when(account.remainingUsd()).thenReturn(Optional.empty());
        monitor.failure(402, "Insufficient credits");
        assertEquals(DoctorStatus.CRIT, check.run().getFirst().status());
        monitor.success();
        assertEquals(DoctorStatus.OK, check.run().getFirst().status());
    }
}
