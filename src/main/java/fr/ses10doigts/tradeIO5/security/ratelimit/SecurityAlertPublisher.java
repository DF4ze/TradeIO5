package fr.ses10doigts.tradeIO5.security.ratelimit;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.service.notification.NotificationEvent;
import fr.ses10doigts.tradeIO5.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Alerte les admins (flux ADMIN : On App / mail / Telegram selon leurs réglages) sur un événement de sécurité. Best-effort. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SecurityAlertPublisher {

    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final NotificationService notifications;

    /** Une alerte par sujet et par heure (la clé de dédoublonnage porte l'heure). */
    public void alert(String subject, String message) {
	try {
	    String key = "SECURITY:" + subject + ":" + HOUR.format(ZonedDateTime.now(ZoneOffset.UTC));
	    notifications.publishToAdmins(new NotificationEvent(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM,
		    NotificationSeverity.WARNING, key, "Sécurité : " + message, null));
	} catch (RuntimeException e) {
	    log.warn("Alerte sécurité impossible ({}) : {}", subject, e.toString());
	}
    }
}
