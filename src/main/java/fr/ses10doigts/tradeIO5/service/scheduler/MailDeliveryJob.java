package fr.ses10doigts.tradeIO5.service.scheduler;

import fr.ses10doigts.tradeIO5.service.notification.mail.MailDeliveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Envoie les remises Mail dues (30 s, {@code tradeio.notifications.mail.interval-ms}) ; sans effet si aucun relais SMTP n'est configuré. */
@Slf4j
@Component
@RequiredArgsConstructor
public class MailDeliveryJob {

    private final MailDeliveryService service;

    @Scheduled(initialDelayString = "${tradeio.notifications.mail.initial-delay-ms:60000}",
            fixedDelayString = "${tradeio.notifications.mail.interval-ms:30000}")
    public void run() {
        try {
            service.deliverDue();
        } catch (RuntimeException e) {
            log.warn("Remises mail : passe en échec : {}", e.toString());
        }
    }
}
