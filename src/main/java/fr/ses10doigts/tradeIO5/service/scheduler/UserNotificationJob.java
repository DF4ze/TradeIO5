package fr.ses10doigts.tradeIO5.service.scheduler;

import fr.ses10doigts.tradeIO5.service.notification.AdminAlarmNotifier;
import fr.ses10doigts.tradeIO5.service.notification.NotificationDefaults;
import fr.ses10doigts.tradeIO5.service.notification.UserNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Évalue les notifications toutes les 5 min : flux user (alertes dérivées) puis rattrapage du flux admin (lecture en base uniquement, aucun appel exchange). */
@Component
@RequiredArgsConstructor
public class UserNotificationJob {

    private final UserNotificationService service;
    private final AdminAlarmNotifier adminAlarms;

    @Scheduled(initialDelayString = NotificationDefaults.INITIAL_DELAY_MS, fixedDelayString = NotificationDefaults.INTERVAL_MS)
    public void run() {
        service.syncAll();
        adminAlarms.syncOpenAlarms();
    }
}
