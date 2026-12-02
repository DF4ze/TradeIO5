package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailSendErrorReason;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailTransportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("MailSmtpCheck : identifiants refusés = CRIT, injoignable = inconnu, aucun relais = aucun résultat")
class MailSmtpCheckTest {

    private MailGateway gateway;
    private DomainClock clock;
    private MailSmtpCheck check;
    private Instant now = Instant.parse("2026-12-02T10:00:00Z");

    @BeforeEach
    void setUp() {
        gateway = mock(MailGateway.class);
        clock = mock(DomainClock.class);
        when(clock.now()).thenAnswer(i -> now);
        when(gateway.available()).thenReturn(true);
        check = new MailSmtpCheck(gateway, clock);
    }

    @Test
    @DisplayName("aucun relais configuré : aucun résultat")
    void notConfigured() {
        when(gateway.available()).thenReturn(false);
        assertTrue(check.run().isEmpty());
    }

    @Test
    @DisplayName("connexion OK : OK ; AUTH : CRIT ; UNAVAILABLE : UNKNOWN")
    void verdicts() {
        assertEquals(DoctorStatus.OK, check.run().get(0).status());
        now = now.plus(Duration.ofMinutes(11));
        doThrow(new MailTransportException(MailSendErrorReason.AUTH, null)).when(gateway).testConnection();
        assertEquals(DoctorStatus.CRIT, check.run().get(0).status());
        now = now.plus(Duration.ofMinutes(11));
        doThrow(new MailTransportException(MailSendErrorReason.UNAVAILABLE, null)).when(gateway).testConnection();
        assertEquals(DoctorStatus.UNKNOWN, check.run().get(0).status());
    }

    @Test
    @DisplayName("verdict mis en cache : une seule connexion SMTP par fenêtre")
    void cached() {
        List<CheckResult> first = check.run();
        now = now.plus(Duration.ofMinutes(5));
        check.run();
        verify(gateway, times(1)).testConnection();
        now = now.plus(Duration.ofMinutes(6));
        check.run();
        verify(gateway, times(2)).testConnection();
        assertEquals("relais SMTP", first.get(0).subject());
    }
}
