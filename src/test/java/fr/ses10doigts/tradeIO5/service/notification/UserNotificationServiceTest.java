package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.AlertDto;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("UserNotificationService : alertes dérivées -> événements (clé de condition)")
class UserNotificationServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 2);

    @Test
    @DisplayName("clé = type + lien ; sans lien, actif ; sans actif, jour du plan")
    void keys() {
        assertEquals("BUY_BLOCKED:7", UserNotificationService.toEvent(new AlertDto(AlertType.BUY_BLOCKED, "WARNING", "BTC", 7L, "m", DAY)).dedupKey());
        assertEquals("NOT_TRADABLE:BTC", UserNotificationService.toEvent(new AlertDto(AlertType.NOT_TRADABLE, "WARNING", "BTC", null, "m", DAY)).dedupKey());
        assertEquals("PLAN_PROBLEM:2026-12-02", UserNotificationService.toEvent(new AlertDto(AlertType.PLAN_PROBLEM, "ERROR", null, null, "m", DAY)).dedupKey());
    }

    @Test
    @DisplayName("type et gravité repris des alertes")
    void mapping() {
        NotificationEvent e = UserNotificationService.toEvent(new AlertDto(AlertType.CREDENTIAL_PROBLEM, "ERROR", "ETH", 3L, "clé", DAY));
        assertEquals(NotificationType.CREDENTIAL_PROBLEM, e.type());
        assertEquals(NotificationSeverity.ERROR, e.severity());
        assertEquals("ETH", e.assetSymbol());
    }

    @Test
    @DisplayName("deux alertes de même clé : la plus grave est gardée")
    void sameKeyKeepsWorst() {
        List<NotificationEvent> events = UserNotificationService.events(List.of(
                new AlertDto(AlertType.BUY_BLOCKED, "WARNING", "BTC", 7L, "a", DAY), new AlertDto(AlertType.BUY_BLOCKED, "ERROR", "BTC", 7L, "b", DAY)));
        assertEquals(1, events.size());
        assertEquals(NotificationSeverity.ERROR, events.getFirst().severity());
    }

    @Test
    @DisplayName("lien suspendu : alarme -> événement USER LINK_SUSPENDED (clé = lien, actif lu dans le sujet), gravité WARNING")
    void linkEvent() {
        fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm alarm = fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm.builder().id(3L)
                .subject("lien#12 SOL (user 4)").message("Suspendu : SOL est en liste noire").build();
        NotificationEvent e = UserNotificationService.linkEvent(alarm);
        assertEquals("LINK_SUSPENDED:12", e.dedupKey());
        assertEquals("SOL", e.assetSymbol());
        assertEquals(NotificationType.LINK_SUSPENDED, e.type());
        assertEquals(NotificationSeverity.WARNING, e.severity());
    }

    @Test
    @DisplayName("clé rejetée : alarme -> événement CREDENTIAL_PROBLEM critique, clé = provider / portée")
    void keyEvent() {
        fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm alarm = fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm.builder().id(4L)
                .subject("REVOLUT_X/TRADE user#4").message("Clé refusée").build();
        NotificationEvent e = UserNotificationService.keyEvent(alarm);
        assertEquals("CREDENTIAL_PROBLEM:key:REVOLUT_X/TRADE", e.dedupKey());
        assertEquals(NotificationSeverity.ERROR, e.severity());
    }
}
