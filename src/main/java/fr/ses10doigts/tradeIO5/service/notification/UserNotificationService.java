package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.AlertDto;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.preferences.UserAlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Flux USER : transforme les alertes dérivées de {@link UserAlertService} (état courant des actifs du user, types coupés exclus) en
 * notifications, à la transition. Chaque user, admin compris, n'est notifié que de ses propres actifs.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserNotificationService {

    private final UserAlertService alerts;
    private final NotificationService notifications;
    private final UserRepository users;

    /** Évalue tous les users actifs ; l'échec d'un user n'arrête pas les autres. */
    public void syncAll() {
        for (User user : users.findByEnabledTrueAndArchivedAtIsNull()) {
            try {
                sync(user);
            } catch (RuntimeException e) {
                log.warn("Notifications : évaluation impossible pour {} : {}", user.getUsername(), e.toString());
            }
        }
    }

    public void sync(User user) {
        notifications.syncUserFlow(user, events(alerts.alerts(user)));
    }

    static List<NotificationEvent> events(List<AlertDto> alerts) {
        Map<String, NotificationEvent> byKey = new LinkedHashMap<>();
        for (AlertDto a : alerts) {
            NotificationEvent event = toEvent(a);
            byKey.merge(event.dedupKey(), event, (x, y) -> y.severity().rank() > x.severity().rank() ? y : x);
        }
        return List.copyOf(byKey.values());
    }

    /** Clé : type + lien (sinon actif, sinon jour du plan) ; un plan en échec un nouveau jour est une nouvelle condition. */
    static NotificationEvent toEvent(AlertDto a) {
        NotificationType type = NotificationType.from(a.type());
        String target = a.bindingId() != null ? a.bindingId().toString() : a.assetSymbol() != null ? a.assetSymbol()
                : a.day() == null ? "" : a.day().toString();
        return new NotificationEvent(NotificationFlow.USER, type, NotificationSeverity.valueOf(a.severity()), type + ":" + target,
                a.message(), a.assetSymbol());
    }
}
