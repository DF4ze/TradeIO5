package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.telegrambots.exception.TelegramSendErrorReason;
import fr.ses10doigts.telegrambots.exception.TelegramSendException;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramLink;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.repository.notification.TelegramLinkRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.DeliveryRetryPolicy;
import fr.ses10doigts.tradeIO5.service.notification.NotificationChannelEnqueuer;
import fr.ses10doigts.tradeIO5.service.notification.NotificationSettingsService;
import fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Canal Telegram du modèle Notification → Delivery. {@link #enqueue} crée une remise {@code PENDING} si le destinataire est lié et le type éligible ;
 * {@link #deliverDue} (job de 30 s) l'envoie : {@code SENT}, ou retry en backoff (1, 5, 15 min, {@code FAILED} au 4<sup>e</sup> échec), ou échec terminal
 * immédiat (bot bloqué, chat introuvable : la liaison est alors supprimée). Une notification clôturée entre-temps ou de plus d'1 h n'est plus envoyée
 * ({@code SKIPPED}). Garantie « au moins une fois » : un arrêt entre l'envoi et l'écriture de {@code SENT} peut renvoyer le message une fois.
 *
 * <p>Éligibilité. Flux ADMIN (bot SYSTEM) : alarmes SYSTEM CRIT et « actif à valider » (gravité ERROR) seulement. Flux USER (bot USER) : gravité WARNING
 * ou plus, type choisi par le user pour Telegram et non coupé dans l'app.
 */
@Slf4j
@Service
public class TelegramDeliveryService implements NotificationChannelEnqueuer {

    private final NotificationDeliveryRepository deliveries;
    private final TelegramLinkRepository links;
    private final TelegramLinkService linkService;
    private final TelegramBotsGateway bots;
    private final TelegramPreferencesService telegramPrefs;
    private final UserPreferencesService prefs;
    private final DomainClock clock;
    private final TransactionTemplate tx;
    private final NotificationSettingsService settings;

    public TelegramDeliveryService(NotificationDeliveryRepository deliveries, TelegramLinkRepository links, TelegramLinkService linkService, TelegramBotsGateway bots,
                                   TelegramPreferencesService telegramPrefs, UserPreferencesService prefs, DomainClock clock,
                                   PlatformTransactionManager txManager, NotificationSettingsService settings) {
        this.settings = settings;
        this.deliveries = deliveries;
        this.links = links;
        this.linkService = linkService;
        this.bots = bots;
        this.telegramPrefs = telegramPrefs;
        this.prefs = prefs;
        this.clock = clock;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void enqueue(Notification n) {
        TelegramBotRole role = TelegramBotRole.of(n.getFlow());
        if (!bots.available(role) || linkService.find(n.getUser(), role).isEmpty() || !eligible(n)) {
            return;
        }
        Instant defer = settings.deferUntil(n, clock.now()).orElse(null);
        deliveries.save(NotificationDelivery.builder().notification(n).channel(DeliveryChannel.TELEGRAM).status(DeliveryStatus.PENDING)
                .attempts(0).nextAttemptAt(defer).deferUntil(defer).build());
    }

    boolean eligible(Notification n) {
        if (n.getType() == NotificationType.DAILY_RECAP) {
            return n.getFlow() == NotificationFlow.USER && settings.recapWanted(n.getUser(), DeliveryChannel.TELEGRAM);
        }
        if (n.getFlow() == NotificationFlow.ADMIN) {
            return n.getSeverity() == NotificationSeverity.ERROR
                    && (n.getType() == NotificationType.DOCTOR_ALARM || n.getType() == NotificationType.ASSET_TO_VALIDATE);
        }
        if (n.getSeverity().rank() < NotificationSeverity.WARNING.rank()) {
            return false;
        }
        AlertType type;
        try {
            type = AlertType.valueOf(n.getType().name());
        } catch (IllegalArgumentException e) {
            return false;
        }
        Set<AlertType> wanted = telegramPrefs.types(n.getUser());
        return wanted.contains(type) && !prefs.alertsDisabled(n.getUser()).contains(type);
    }

    /** Envoie les remises dues (au plus {@link DeliveryRetryPolicy#BATCH}) ; chaque remise dans sa transaction, l'échec de l'une n'arrête pas les autres. */
    public int deliverDue() {
        if (!bots.available(TelegramBotRole.SYSTEM) && !bots.available(TelegramBotRole.USER)) {
            return 0;
        }
        List<NotificationDelivery> due = deliveries.findDue(DeliveryChannel.TELEGRAM, DeliveryStatus.PENDING, clock.now(), PageRequest.of(0, DeliveryRetryPolicy.BATCH));
        int processed = 0;
        for (NotificationDelivery d : due) {
            try {
                tx.executeWithoutResult(status -> deliverOne(d.getId()));
                processed++;
            } catch (RuntimeException e) {
                log.warn("Remise Telegram {} : traitement impossible : {}", d.getId(), e.toString());
            }
        }
        return processed;
    }

    void deliverOne(Long deliveryId) {
        Optional<NotificationDelivery> found = deliveries.findById(deliveryId);
        if (found.isEmpty() || found.get().getStatus() != DeliveryStatus.PENDING) {
            return;
        }
        NotificationDelivery d = found.get();
        Notification n = d.getNotification();
        Instant now = clock.now();
        TelegramBotRole role = TelegramBotRole.of(n.getFlow());
        if (DeliveryRetryPolicy.isObsolete(n, d.getDeferUntil(), now)) {
            skip(d, "notification clôturée ou périmée");
            return;
        }
        if (!bots.available(role)) {
            skip(d, "bot indisponible");
            return;
        }
        Optional<TelegramLink> link = linkService.find(n.getUser(), role);
        if (link.isEmpty()) {
            skip(d, "compte plus lié");
            return;
        }
        d.setAttempts(d.getAttempts() + 1);
        try {
            bots.send(role, link.get().getChatId(), TelegramMessageFormatter.text(n, bots.appUrl()));
            d.setStatus(DeliveryStatus.SENT);
            d.setSentAt(now);
            d.setError(null);
            d.setNextAttemptAt(null);
        } catch (TelegramSendException e) {
            onFailure(d, link.get(), e.getReason(), e.getHttpStatus(), e.getRetryAfterSeconds(), now);
        } catch (RuntimeException e) {
            onFailure(d, link.get(), TelegramSendErrorReason.UNAVAILABLE, null, null, now);
        }
        deliveries.save(d);
    }

    private void onFailure(NotificationDelivery d, TelegramLink link, TelegramSendErrorReason reason, Integer http, Integer retryAfter, Instant now) {
        d.setError(cut(reason + (http != null ? " (http " + http + ")" : "")));
        if (!reason.isRetryable()) {
            d.setStatus(DeliveryStatus.FAILED);
            d.setNextAttemptAt(null);
            if (reason == TelegramSendErrorReason.BOT_BLOCKED || reason == TelegramSendErrorReason.CHAT_NOT_FOUND) {
                links.delete(link);
                log.info("Telegram : liaison supprimée (user {}, bot {}) : {}", link.getUser().getUsername(), link.getBot(), reason);
            }
            return;
        }
        if (d.getAttempts() >= DeliveryRetryPolicy.MAX_ATTEMPTS) {
            d.setStatus(DeliveryStatus.FAILED);
            d.setNextAttemptAt(null);
            return;
        }
        d.setNextAttemptAt(now.plus(DeliveryRetryPolicy.waitAfter(d.getAttempts(), retryAfter)));
    }

    private void skip(NotificationDelivery d, String why) {
        d.setStatus(DeliveryStatus.SKIPPED);
        d.setError(why);
        d.setNextAttemptAt(null);
        deliveries.save(d);
    }

    private static String cut(String text) {
        return text.length() <= 500 ? text : text.substring(0, 500);
    }
}
