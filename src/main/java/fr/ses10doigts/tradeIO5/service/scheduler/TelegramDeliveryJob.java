package fr.ses10doigts.tradeIO5.service.scheduler;

import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramDeliveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Envoie les remises Telegram dues (30 s, {@code tradeio.notifications.telegram.interval-ms}) ; sans effet si aucun bot n'est configuré. */
@Slf4j
@Component
@RequiredArgsConstructor
public class TelegramDeliveryJob {

    private final TelegramDeliveryService service;

    @Scheduled(initialDelayString = "${tradeio.notifications.telegram.initial-delay-ms:60000}",
            fixedDelayString = "${tradeio.notifications.telegram.interval-ms:30000}")
    public void run() {
        try {
            service.deliverDue();
        } catch (RuntimeException e) {
            log.warn("Remises Telegram : passe en échec : {}", e.toString());
        }
    }
}
