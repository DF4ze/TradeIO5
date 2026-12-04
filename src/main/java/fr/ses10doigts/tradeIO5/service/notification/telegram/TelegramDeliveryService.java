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
import fr.ses10doigts.tradeIO5.service.notification.DeferredGroups;
import fr.ses10doigts.tradeIO5.service.notification.NotificationChannelEnqueuer;
import fr.ses10doigts.tradeIO5.service.notification.NotificationDigest;
import fr.ses10doigts.tradeIO5.service.notification.NotificationSettingsService;
import fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Canal Telegram du modèle Notification → Delivery. {@link #enqueue} crée une remise {@code PENDING} si le destinataire est lié et le type éligible ;
 * {@link #deliverDue} (job de 30 s) l'envoie (remises différées par les heures calmes : regroupées en digest) : {@code SENT}, ou retry en backoff (1, 5, 15 min, {@code FAILED} au 4<sup>e</sup> échec), ou échec terminal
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

    /**
     * Envoie les remises dues : au plus {@link DeliveryRetryPolicy#BATCH} remises non différées (une par message), puis au plus autant de groupes de
     * remises différées par les heures calmes (un digest par destinataire et bot). Chaque message dans sa transaction, l'échec de l'un n'arrête pas
     * les autres. @return messages traités
     */
    public int deliverDue() {
        if (!bots.available(TelegramBotRole.SYSTEM) && !bots.available(TelegramBotRole.USER)) {
            return 0;
        }
        List<List<Long>> batches = new ArrayList<>();
        deliveries.findDue(DeliveryChannel.TELEGRAM, DeliveryStatus.PENDING, clock.now(), PageRequest.of(0, DeliveryRetryPolicy.BATCH))
                .forEach(d -> batches.add(List.of(d.getId())));
        batches.addAll(DeferredGroups.of(deliveries.findDueDeferred(DeliveryChannel.TELEGRAM, DeliveryStatus.PENDING, clock.now()),
                n -> n.getUser().getId() + ":" + TelegramBotRole.of(n.getFlow())));
        int processed = 0;
        for (List<Long> ids : batches) {
            try {
                tx.executeWithoutResult(status -> deliver(ids));
                processed++;
            } catch (RuntimeException e) {
                log.warn("Remises Telegram {} : traitement impossible : {}", ids, e.toString());
            }
        }
        return processed;
    }

    /** Envoie en un seul message les remises {@code ids} (même destinataire, même bot) encore à envoyer : unitaire s'il n'en reste qu'une, digest sinon. */
    void deliver(List<Long> ids) {
        Instant now = clock.now();
        List<NotificationDelivery> live = new ArrayList<>();
        for (Long id : ids) {
            deliveries.findById(id).filter(d -> d.getStatus() == DeliveryStatus.PENDING).ifPresent(d -> {
                if (DeliveryRetryPolicy.isObsolete(d.getNotification(), d.getDeferUntil(), now)) {
                    skip(d, "notification clôturée ou périmée");
                } else if (d.getDeferUntil() != null && !eligible(d.getNotification())) {
                    skip(d, "plus éligible au réveil");
                } else {
                    live.add(d);
                }
            });
        }
        if (live.isEmpty()) {
            return;
        }
        Notification first = live.getFirst().getNotification();
        TelegramBotRole role = TelegramBotRole.of(first.getFlow());
        if (!bots.available(role)) {
            live.forEach(d -> skip(d, "bot indisponible"));
            return;
        }
        Optional<TelegramLink> link = linkService.find(first.getUser(), role);
        if (link.isEmpty()) {
            live.forEach(d -> skip(d, "compte plus lié"));
            return;
        }
        live.forEach(d -> d.setAttempts(d.getAttempts() + 1));
        try {
            String text = live.size() == 1 ? TelegramMessageFormatter.text(first, bots.appUrl())
                    : TelegramMessageFormatter.digest(NotificationDigest.of(live.stream().map(NotificationDelivery::getNotification).toList()), bots.appUrl());
            bots.send(role, link.get().getChatId(), text);
            live.forEach(d -> {
                d.setStatus(DeliveryStatus.SENT);
                d.setSentAt(now);
                d.setError(null);
                d.setNextAttemptAt(null);
            });
        } catch (TelegramSendException e) {
            onFailure(live, link.get(), e.getReason(), e.getHttpStatus(), e.getRetryAfterSeconds(), now);
        } catch (RuntimeException e) {
            onFailure(live, link.get(), TelegramSendErrorReason.UNAVAILABLE, null, null, now);
        }
        live.forEach(deliveries::save);
    }

    /** L'issue d'un envoi vaut pour toutes ses remises ; elles gardent la même échéance d'essai, donc restent groupées. */
    private void onFailure(List<NotificationDelivery> sent, TelegramLink link, TelegramSendErrorReason reason, Integer http, Integer retryAfter, Instant now) {
        String error = cut(reason + (http != null ? " (http " + http + ")" : ""));
        Instant next = now.plus(DeliveryRetryPolicy.waitAfter(sent.stream().mapToInt(NotificationDelivery::getAttempts).max().orElse(1), retryAfter));
        sent.forEach(d -> {
            d.setError(error);
            boolean failed = !reason.isRetryable() || d.getAttempts() >= DeliveryRetryPolicy.MAX_ATTEMPTS;
            d.setStatus(failed ? DeliveryStatus.FAILED : DeliveryStatus.PENDING);
            d.setNextAttemptAt(failed ? null : next);
        });
        if (reason == TelegramSendErrorReason.BOT_BLOCKED || reason == TelegramSendErrorReason.CHAT_NOT_FOUND) {
            links.delete(link);
            log.info("Telegram : liaison supprimée (user {}, bot {}) : {}", link.getUser().getUsername(), link.getBot(), reason);
        }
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
