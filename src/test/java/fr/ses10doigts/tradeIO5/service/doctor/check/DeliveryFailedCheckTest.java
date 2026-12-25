package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Docteur : message non parti")
class DeliveryFailedCheckTest {

    @Test
    @DisplayName("WARN sur le canal en échec, OK sur l'autre")
    void perChannel() {
        NotificationDeliveryRepository deliveries = mock(NotificationDeliveryRepository.class);
        DomainClock clock = mock(DomainClock.class);
        when(clock.now()).thenReturn(Instant.parse("2026-12-25T10:00:00Z"));
        when(deliveries.findUndelivered(any(), any(), any())).thenReturn(List.of(
                NotificationDelivery.builder().channel(DeliveryChannel.TELEGRAM).error("UNAVAILABLE").build()));

        List<CheckResult> results = new DeliveryFailedCheck(deliveries, clock).run();

        assertEquals(DoctorStatus.WARN, results.getFirst().status());
        assertEquals(DoctorStatus.OK, results.getLast().status());
    }
}
