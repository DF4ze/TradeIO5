package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.MailRedirectSetting;
import fr.ses10doigts.tradeIO5.repository.notification.MailRedirectSettingRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRedirectService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("MailRedirectCheck : WARN si la redirection est active")
class MailRedirectCheckTest {

    private final MailGateway gateway = mock(MailGateway.class);
    private final MailRedirectSettingRepository repository = mock(MailRedirectSettingRepository.class);
    private final DomainClock clock = () -> Instant.EPOCH;
    private final MailRedirectCheck check = new MailRedirectCheck(gateway, new MailRedirectService(gateway, repository, clock));

    @Test
    @DisplayName("jamais réglée : active ; décochée : OK ; aucune boîte configurée : aucun résultat")
    void states() {
        when(gateway.available()).thenReturn(true);
        when(gateway.redirectTo()).thenReturn(Optional.of("test@mail.fr"));
        when(repository.findById(MailRedirectSetting.SINGLETON_ID)).thenReturn(Optional.empty());
        assertEquals(DoctorStatus.WARN, check.run().getFirst().status());
        when(repository.findById(MailRedirectSetting.SINGLETON_ID))
                .thenReturn(Optional.of(new MailRedirectSetting(1L, false, "admin", Instant.EPOCH)));
        assertEquals(DoctorStatus.OK, check.run().getFirst().status());
        when(gateway.redirectTo()).thenReturn(Optional.empty());
        assertTrue(check.run().isEmpty());
    }
}
