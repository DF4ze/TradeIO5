package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.DeliveryRetryPolicy;
import fr.ses10doigts.tradeIO5.service.notification.NotificationChannelEnqueuer;
import fr.ses10doigts.tradeIO5.service.notification.NotificationSettingsService;
import fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService;
import fr.ses10doigts.tradeIO5.service.ssh.SshAccessService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Canal Mail du modèle Notification → Delivery, même contrat que Telegram : {@link #enqueue} crée une remise {@code PENDING} si le destinataire est
 * éligible ; {@link #deliverDue} (job de 30 s) l'envoie : {@code SENT}, ou retry en backoff ({@link DeliveryRetryPolicy}), ou {@code FAILED} (échec
 * terminal : identifiants refusés, destinataire rejeté). Notification clôturée ou périmée, relais indisponible, adresse absente ou placeholder
 * non distribuable ⇒ {@code SKIPPED} (trace dans {@code error}). Garantie « au moins une fois ».
 *
 * <p>Éligibilité. Flux ADMIN : alarmes SYSTEM CRIT et « actif à valider » (gravité ERROR), si le type est coché. Flux USER : gravité WARNING ou plus,
 * type coché pour le mail et non coupé dans l'app. Contenu minimal ({@link MailMessageBuilder}).
 */
@Slf4j
@Service
public class MailDeliveryService implements NotificationChannelEnqueuer {

    private final NotificationDeliveryRepository deliveries;
    private final MailGateway gateway;
    private final MailPreferencesService mailPrefs;
    private final UserPreferencesService prefs;
    private final MailMessageBuilder builder;
    private final MailUnsubscribeService unsubscribe;
    private final DomainClock clock;
    private final TransactionTemplate tx;
    private final NotificationSettingsService settings;

    public MailDeliveryService(NotificationDeliveryRepository deliveries, MailGateway gateway, MailPreferencesService mailPrefs,
                               UserPreferencesService prefs, MailMessageBuilder builder, MailUnsubscribeService unsubscribe, DomainClock clock,
                               PlatformTransactionManager txManager, NotificationSettingsService settings) {
        this.settings = settings;
        this.deliveries = deliveries;
        this.gateway = gateway;
        this.mailPrefs = mailPrefs;
        this.prefs = prefs;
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
        if (n.getType() == NotificationType.DAILY_RECAP) {
            return n.getFlow() == NotificationFlow.USER && settings.recapWanted(n.getUser(), DeliveryChannel.MAIL);
        }
        Set<NotificationType> wanted = mailPrefs.types(n.getUser());
        if (n.getFlow() == NotificationFlow.ADMIN) {
            return n.getSeverity() == NotificationSeverity.ERROR && MailPreferencesService.ADMIN_TYPES.contains(n.getType())
                    && wanted.contains(n.getType());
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
        return wanted.contains(n.getType()) && !prefs.alertsDisabled(n.getUser()).contains(type);
    }

    /** Envoie les remises dues (au plus {@link DeliveryRetryPolicy#BATCH}) ; chaque remise dans sa transaction, l'échec de l'une n'arrête pas les autres. */
    public int deliverDue() {
        if (!gateway.available()) {
            return 0;
        }
        List<NotificationDelivery> due = deliveries.findDue(DeliveryChannel.MAIL, DeliveryStatus.PENDING, clock.now(), PageRequest.of(0, DeliveryRetryPolicy.BATCH));
        int processed = 0;
        for (NotificationDelivery d : due) {
            try {
                tx.executeWithoutResult(status -> deliverOne(d.getId()));
                processed++;
            } catch (RuntimeException e) {
                log.warn("Remise mail {} : traitement impossible : {}", d.getId(), e.toString());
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
        if (DeliveryRetryPolicy.isObsolete(n, d.getDeferUntil(), now)) {
            skip(d, "notification clôturée ou périmée");
            return;
        }
        if (!gateway.available()) {
            skip(d, "SMTP indisponible");
            return;
        }
        Optional<String> to = recipient(n.getUser());
        if (to.isEmpty()) {
            skip(d, "adresse absente ou non distribuable (placeholder)");
            return;
        }
        String unsubscribeUrl = unsubscribe.url(n.getUser(), n.getType()).orElse(null);
        MailMessageBuilder.Content content = builder.build(n, gateway.appUrl(), unsubscribeUrl);
        d.setAttempts(d.getAttempts() + 1);
        try {
            gateway.send(to.get(), content.subject(), content.text(), content.html(), unsubscribeUrl);
            d.setStatus(DeliveryStatus.SENT);
            d.setSentAt(now);
            d.setError(null);
            d.setNextAttemptAt(null);
        } catch (MailTransportException e) {
            onFailure(d, e.getReason(), now);
        } catch (RuntimeException e) {
            onFailure(d, MailSendErrorReason.UNAVAILABLE, now);
        }
        deliveries.save(d);
    }

    /** Destinataire effectif : la boîte de redirection des tests si définie, sinon l'adresse du user sauf placeholder ({@code @tradeio.local}). */
    public Optional<String> recipient(User user) {
        Optional<String> redirect = gateway.redirectTo();
        if (redirect.isPresent()) {
            return redirect;
        }
        String email = user.getEmail();
        if (email == null || email.isBlank() || email.trim().toLowerCase(Locale.ROOT).endsWith("@" + SshAccessService.EMAIL_DOMAIN)) {
            return Optional.empty();
        }
        return Optional.of(email.trim());
    }

    private void onFailure(NotificationDelivery d, MailSendErrorReason reason, Instant now) {
        d.setError(reason.name());
        if (!reason.isRetryable() || d.getAttempts() >= DeliveryRetryPolicy.MAX_ATTEMPTS) {
            d.setStatus(DeliveryStatus.FAILED);
            d.setNextAttemptAt(null);
            return;
        }
        d.setNextAttemptAt(now.plus(DeliveryRetryPolicy.waitAfter(d.getAttempts(), null)));
    }

    private void skip(NotificationDelivery d, String why) {
        d.setStatus(DeliveryStatus.SKIPPED);
        d.setError(why);
        d.setNextAttemptAt(null);
        deliveries.save(d);
    }
}
