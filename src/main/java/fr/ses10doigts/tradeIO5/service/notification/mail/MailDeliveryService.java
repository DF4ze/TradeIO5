package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.DeliveryRetryPolicy;
import fr.ses10doigts.tradeIO5.service.notification.DeferredGroups;
import fr.ses10doigts.tradeIO5.service.notification.NotificationCatalog;
import fr.ses10doigts.tradeIO5.service.notification.NotificationChannelEnqueuer;
import fr.ses10doigts.tradeIO5.service.notification.NotificationPreferenceService;
import fr.ses10doigts.tradeIO5.service.notification.NotificationDigest;
import fr.ses10doigts.tradeIO5.service.notification.NotificationSettingsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Canal Mail du modèle Notification → Delivery, même contrat que Telegram : {@link #enqueue} crée une remise {@code PENDING} si le destinataire est
 * éligible ; {@link #deliverDue} (job de 30 s) l'envoie (remises différées par les heures calmes : regroupées en digest) : {@code SENT}, ou retry en backoff ({@link DeliveryRetryPolicy}), ou {@code FAILED} (échec
 * terminal : identifiants refusés, destinataire rejeté). Notification clôturée ou périmée, relais indisponible, adresse non vérifiée ou
 * non distribuable ⇒ {@code SKIPPED} (trace dans {@code error}). Garantie « au moins une fois ».
 *
 * <p>Éligibilité : la matrice des préférences ({@link NotificationPreferenceService}), seule. Contenu minimal ({@link MailMessageBuilder}).
 */
@Slf4j
@Service
public class MailDeliveryService implements NotificationChannelEnqueuer {

    private final NotificationDeliveryRepository deliveries;
    private final MailGateway gateway;
    private final NotificationPreferenceService preferences;
    private final MailMessageBuilder builder;
    private final MailUnsubscribeService unsubscribe;
    private final DomainClock clock;
    private final TransactionTemplate tx;
    private final NotificationSettingsService settings;
    private final MailRecipientResolver recipients;

    public MailDeliveryService(NotificationDeliveryRepository deliveries, MailGateway gateway, NotificationPreferenceService preferences,
                               MailMessageBuilder builder, MailUnsubscribeService unsubscribe, DomainClock clock,
                               PlatformTransactionManager txManager, NotificationSettingsService settings,
                               MailRecipientResolver recipients) {
        this.settings = settings;
        this.recipients = recipients;
        this.deliveries = deliveries;
        this.gateway = gateway;
        this.preferences = preferences;
        this.builder = builder;
        this.unsubscribe = unsubscribe;
        this.clock = clock;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void enqueue(Notification n) {
        if (!gateway.available() || !eligible(n)) {
            return;
        }
        Instant defer = settings.deferUntil(n, clock.now()).orElse(null);
        deliveries.save(NotificationDelivery.builder().notification(n).channel(DeliveryChannel.MAIL).status(DeliveryStatus.PENDING)
                .attempts(0).nextAttemptAt(defer).deferUntil(defer).build());
    }

    boolean eligible(Notification n) {
        return preferences.wants(n.getUser(), NotificationCatalog.of(n.getType(), n.getSeverity()), PreferenceChannel.MAIL);
    }

    /**
     * Envoie les remises dues : au plus {@link DeliveryRetryPolicy#BATCH} remises non différées (un mail chacune), puis au plus autant de groupes de
     * remises différées par les heures calmes (un digest par destinataire, flux USER et ADMIN réunis). Chaque mail dans sa transaction, l'échec de
     * l'un n'arrête pas les autres. @return mails traités
     */
    public int deliverDue() {
        if (!gateway.available()) {
            return 0;
        }
        List<List<Long>> batches = new ArrayList<>();
        deliveries.findDue(DeliveryChannel.MAIL, DeliveryStatus.PENDING, clock.now(), PageRequest.of(0, DeliveryRetryPolicy.BATCH))
                .forEach(d -> batches.add(List.of(d.getId())));
        batches.addAll(DeferredGroups.of(deliveries.findDueDeferred(DeliveryChannel.MAIL, DeliveryStatus.PENDING, clock.now()),
                n -> String.valueOf(n.getUser().getId())));
        int processed = 0;
        for (List<Long> ids : batches) {
            try {
                tx.executeWithoutResult(status -> deliver(ids));
                processed++;
            } catch (RuntimeException e) {
                log.warn("Remises mail {} : traitement impossible : {}", ids, e.toString());
            }
        }
        return processed;
    }

    /** Envoie en un seul mail les remises {@code ids} (même destinataire) encore à envoyer : unitaire s'il n'en reste qu'une, digest sinon. */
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
        if (!gateway.available()) {
            live.forEach(d -> skip(d, "SMTP indisponible"));
            return;
        }
        Notification first = live.getFirst().getNotification();
        Optional<String> to = recipients.recipient(first.getUser());
        if (to.isEmpty()) {
            live.forEach(d -> skip(d, "adresse absente, non vérifiée ou non distribuable"));
            return;
        }
        live.forEach(d -> d.setAttempts(d.getAttempts() + 1));
        try {
            if (live.size() == 1) {
                String unsubscribeUrl = unsubscribe.url(first.getUser(), NotificationCatalog.of(first.getType(), first.getSeverity())).orElse(null);
                send(to.get(), builder.build(first, gateway.appUrl(), unsubscribeUrl), unsubscribeUrl);
            } else {
                List<Notification> notifications = live.stream().map(NotificationDelivery::getNotification).toList();
                // Pas d'en-tête List-Unsubscribe (il ne vise qu'un type) : un lien par type dans le corps.
                send(to.get(), builder.buildDigest(NotificationDigest.of(notifications), gateway.appUrl(), unsubscribeLinks(notifications)), null);
            }
            live.forEach(d -> {
                d.setStatus(DeliveryStatus.SENT);
                d.setSentAt(now);
                d.setError(null);
                d.setNextAttemptAt(null);
            });
        } catch (MailTransportException e) {
            onFailure(live, e.getReason(), now);
        } catch (RuntimeException e) {
            onFailure(live, MailSendErrorReason.UNAVAILABLE, now);
        }
        live.forEach(deliveries::save);
    }

    private void send(String to, MailMessageBuilder.Content content, String unsubscribeUrl) {
        gateway.send(to, content.subject(), content.text(), content.html(), unsubscribeUrl);
    }

    private List<MailMessageBuilder.UnsubscribeLink> unsubscribeLinks(List<Notification> notifications) {
        Map<NotificationCatalog, Notification> byEvent = new EnumMap<>(NotificationCatalog.class);
        notifications.forEach(n -> byEvent.putIfAbsent(NotificationCatalog.of(n.getType(), n.getSeverity()), n));
        List<MailMessageBuilder.UnsubscribeLink> links = new ArrayList<>();
        byEvent.forEach((event, n) -> unsubscribe.url(n.getUser(), event)
                .ifPresent(url -> links.add(new MailMessageBuilder.UnsubscribeLink(event.label(), url))));
        return links;
    }

    /** L'issue d'un envoi vaut pour toutes ses remises ; elles gardent la même échéance d'essai, donc restent groupées. */
    private void onFailure(List<NotificationDelivery> sent, MailSendErrorReason reason, Instant now) {
        Instant next = now.plus(DeliveryRetryPolicy.waitAfter(sent.stream().mapToInt(NotificationDelivery::getAttempts).max().orElse(1), null));
        sent.forEach(d -> {
            d.setError(reason.name());
            boolean failed = !reason.isRetryable() || d.getAttempts() >= DeliveryRetryPolicy.MAX_ATTEMPTS;
            d.setStatus(failed ? DeliveryStatus.FAILED : DeliveryStatus.PENDING);
            d.setNextAttemptAt(failed ? null : next);
        });
    }

    private void skip(NotificationDelivery d, String why) {
        d.setStatus(DeliveryStatus.SKIPPED);
        d.setError(why);
        d.setNextAttemptAt(null);
        deliveries.save(d);
    }
}
