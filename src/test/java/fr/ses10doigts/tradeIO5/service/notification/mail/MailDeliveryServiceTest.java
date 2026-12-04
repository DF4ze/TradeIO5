package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import fr.ses10doigts.tradeIO5.service.notification.NotificationCatalog;
import fr.ses10doigts.tradeIO5.service.notification.NotificationPreferenceService;
import fr.ses10doigts.tradeIO5.service.notification.NotificationSettingsService;
import fr.ses10doigts.tradeIO5.service.user.email.EmailPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("MailDeliveryService : éligibilité, remise, retries, échecs terminaux, placeholder")
class MailDeliveryServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-02T10:00:00Z");

    private NotificationDeliveryRepository deliveries;
    private MailGateway gateway;
    private NotificationPreferenceService preferences;
    private Set<NotificationCatalog> wanted;
    private MailMessageBuilder builder;
    private MailUnsubscribeService unsubscribe;
    private MailDeliveryService service;
    private User user;
    private MailRedirectService redirect;
    private NotificationSettingsService settings;

    @BeforeEach
    void setUp() {
        redirect = mock(MailRedirectService.class);
        deliveries = mock(NotificationDeliveryRepository.class);
        gateway = mock(MailGateway.class);
        preferences = mock(NotificationPreferenceService.class);
        wanted = EnumSet.of(NotificationCatalog.CREDENTIAL_PROBLEM, NotificationCatalog.SYSTEM_CRIT);
        when(preferences.wants(any(), any(), eq(PreferenceChannel.MAIL))).thenAnswer(i -> wanted.contains(i.<NotificationCatalog>getArgument(1)));
        builder = mock(MailMessageBuilder.class);
        unsubscribe = mock(MailUnsubscribeService.class);
        settings = mock(NotificationSettingsService.class);
        service = new MailDeliveryService(deliveries, gateway, preferences, builder, unsubscribe, new FixedDomainClock(T0),
                mock(PlatformTransactionManager.class), settings,
                new MailRecipientResolver(new EmailPolicy(EmailPolicy.DEFAULT_BLOCKED), redirect));
        when(redirect.activeAddress()).thenReturn(Optional.empty());
        user = User.builder().id(1L).username("alice").email("alice@mail.fr").emailVerified(true).build();
        when(gateway.available()).thenReturn(true);
        when(gateway.appUrl()).thenReturn("https://tradeio.example");
        when(unsubscribe.url(any(), any())).thenReturn(Optional.of("https://tradeio.example/unsub"));
        when(builder.build(any(), any(), any())).thenReturn(new MailMessageBuilder.Content("sujet", "texte", "<p>html</p>"));
    }

    private Notification notif(NotificationFlow flow, NotificationType type, NotificationSeverity sev) {
        return Notification.builder().id(5L).user(user).flow(flow).type(type).severity(sev).dedupKey("K").createdAt(T0).build();
    }

    private NotificationDelivery pending(Notification n) {
        NotificationDelivery d = NotificationDelivery.builder().id(9L).notification(n).channel(DeliveryChannel.MAIL)
                .status(DeliveryStatus.PENDING).attempts(0).build();
        when(deliveries.findById(9L)).thenReturn(Optional.of(d));
        return d;
    }

    private Notification credential() {
        return notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR);
    }

    @Test
    @DisplayName("éligibilité : la case E-mail de l'événement ; alarme système scindée CRIT / WARN")
    void eligibility() {
        assertTrue(service.eligible(credential()));
        assertFalse(service.eligible(notif(NotificationFlow.USER, NotificationType.PLAN_PROBLEM, NotificationSeverity.ERROR)));
        assertTrue(service.eligible(notif(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, NotificationSeverity.ERROR)));
        assertFalse(service.eligible(notif(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, NotificationSeverity.WARNING)));
        assertFalse(service.eligible(notif(NotificationFlow.ADMIN, NotificationType.ASSET_TO_VALIDATE, NotificationSeverity.ERROR)), "case décochée");
    }

    @Test
    @DisplayName("enqueue : remise MAIL PENDING si relais dispo et éligible, rien sinon")
    void enqueue() {
        service.enqueue(credential());
        ArgumentCaptor<NotificationDelivery> cap = ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(deliveries).save(cap.capture());
        assertEquals(DeliveryChannel.MAIL, cap.getValue().getChannel());
        assertEquals(DeliveryStatus.PENDING, cap.getValue().getStatus());

        when(gateway.available()).thenReturn(false);
        service.enqueue(credential());
        when(gateway.available()).thenReturn(true);
        service.enqueue(notif(NotificationFlow.USER, NotificationType.PLAN_PROBLEM, NotificationSeverity.ERROR));
        verify(deliveries).save(any());
    }

    @Test
    @DisplayName("envoi réussi : SENT une seule fois, avec le lien de désinscription")
    void sent() {
        NotificationDelivery d = pending(credential());
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.SENT, d.getStatus());
        assertEquals(1, d.getAttempts());
        assertEquals(T0, d.getSentAt());
        verify(gateway).send("alice@mail.fr", "sujet", "texte", "<p>html</p>", "https://tradeio.example/unsub");
        service.deliver(List.of(9L));
        verify(gateway).send(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("redirection active : un destinataire éligible est réécrit vers la boîte de test")
    void redirected() {
        when(redirect.activeAddress()).thenReturn(Optional.of("test@mail.fr"));
        NotificationDelivery d = pending(credential());
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.SENT, d.getStatus());
        verify(gateway).send(eq("test@mail.fr"), any(), any(), any(), any());
    }

    @Test
    @DisplayName("adresse non vérifiée, placeholder ou absente : SKIPPED sans envoi, même avec la redirection")
    void notDeliverableSkipped() {
        when(redirect.activeAddress()).thenReturn(Optional.of("test@mail.fr"));
        user.setEmailVerified(false);
        NotificationDelivery d = pending(credential());
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.SKIPPED, d.getStatus());
        user.setEmailVerified(true);
        for (String email : new String[] { "Alice@TradeIO.local", "oklm@example.com", " " }) {
            user.setEmail(email);
            d = pending(credential());
            service.deliver(List.of(9L));
            assertEquals(DeliveryStatus.SKIPPED, d.getStatus(), email);
        }
        verify(gateway, never()).send(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("échec retryable : backoff 1, 5, 15 min, FAILED au 4e échec")
    void retries() {
        doThrow(new MailTransportException(MailSendErrorReason.UNAVAILABLE, null)).when(gateway).send(any(), any(), any(), any(), any());
        NotificationDelivery d = pending(credential());
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.PENDING, d.getStatus());
        assertEquals(T0.plus(Duration.ofMinutes(1)), d.getNextAttemptAt());
        service.deliver(List.of(9L));
        assertEquals(T0.plus(Duration.ofMinutes(5)), d.getNextAttemptAt());
        service.deliver(List.of(9L));
        assertEquals(T0.plus(Duration.ofMinutes(15)), d.getNextAttemptAt());
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.FAILED, d.getStatus());
        assertEquals(4, d.getAttempts());
        assertNull(d.getNextAttemptAt());
        assertEquals("UNAVAILABLE", d.getError());
    }

    @Test
    @DisplayName("identifiants refusés ou destinataire rejeté : FAILED immédiat, tracé")
    void terminalFailures() {
        doThrow(new MailTransportException(MailSendErrorReason.AUTH, null)).when(gateway).send(any(), any(), any(), any(), any());
        NotificationDelivery d = pending(credential());
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.FAILED, d.getStatus());
        assertEquals("AUTH", d.getError());
        assertEquals(1, d.getAttempts());
    }

    @Test
    @DisplayName("notification clôturée, périmée ou relais retiré : SKIPPED sans envoi")
    void skipped() {
        Notification cleared = credential();
        cleared.setClearedAt(T0);
        NotificationDelivery d = pending(cleared);
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.SKIPPED, d.getStatus());

        Notification old = credential();
        old.setCreatedAt(T0.minus(Duration.ofHours(2)));
        d = pending(old);
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.SKIPPED, d.getStatus());

        d = pending(credential());
        when(gateway.available()).thenReturn(false);
        service.deliver(List.of(9L));
        assertEquals(DeliveryStatus.SKIPPED, d.getStatus());
        verify(gateway, never()).send(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("heures calmes : remise différée (next_attempt_at et defer_until = fin de plage), péremption depuis la fin de plage")
    void quietHoursDeferral() {
        Instant end = T0.plus(Duration.ofHours(8));
        Notification n = notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR);
        when(settings.deferUntil(n, T0)).thenReturn(Optional.of(end));
        service.enqueue(n);
        ArgumentCaptor<NotificationDelivery> cap = ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(deliveries).save(cap.capture());
        assertEquals(end, cap.getValue().getNextAttemptAt());
        assertEquals(end, cap.getValue().getDeferUntil());
        assertEquals(DeliveryStatus.PENDING, cap.getValue().getStatus());
    }

    private NotificationDelivery deferred(long id, NotificationFlow flow, NotificationType type) {
        Notification n = notif(flow, type, NotificationSeverity.ERROR);
        n.setCreatedAt(T0.minus(Duration.ofHours(8)));
        NotificationDelivery d = NotificationDelivery.builder().id(id).notification(n).channel(DeliveryChannel.MAIL)
                .status(DeliveryStatus.PENDING).attempts(0).deferUntil(T0).nextAttemptAt(T0).build();
        when(deliveries.findById(id)).thenReturn(Optional.of(d));
        return d;
    }

    @Test
    @DisplayName("réveil : un seul digest USER + ADMIN, un lien de désinscription par type, pas d'en-tête List-Unsubscribe")
    void digest() {
        wanted.add(NotificationCatalog.ASSET_TO_VALIDATE);
        when(builder.buildDigest(any(), any(), any())).thenReturn(new MailMessageBuilder.Content("digest", "t", "h"));
        NotificationDelivery a = deferred(1L, NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM);
        NotificationDelivery b = deferred(2L, NotificationFlow.ADMIN, NotificationType.ASSET_TO_VALIDATE);
        when(deliveries.findDueDeferred(any(), any(), any())).thenReturn(List.of(a, b));
        assertEquals(1, service.deliverDue());
        verify(gateway).send("alice@mail.fr", "digest", "t", "h", null);
        verify(unsubscribe).url(user, NotificationCatalog.CREDENTIAL_PROBLEM);
        verify(unsubscribe).url(user, NotificationCatalog.ASSET_TO_VALIDATE);
        assertEquals(DeliveryStatus.SENT, a.getStatus());
        assertEquals(DeliveryStatus.SENT, b.getStatus());
    }

    @Test
    @DisplayName("réveil : désinscription pendant la nuit => SKIPPED, la remise restante part en unitaire")
    void unsubscribedDuringNight() {
        NotificationDelivery a = deferred(1L, NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM);
        NotificationDelivery gone = deferred(2L, NotificationFlow.USER, NotificationType.PLAN_PROBLEM);
        service.deliver(List.of(1L, 2L));
        assertEquals(DeliveryStatus.SENT, a.getStatus());
        assertEquals(DeliveryStatus.SKIPPED, gone.getStatus());
        verify(builder, never()).buildDigest(any(), any(), any());
    }
}
