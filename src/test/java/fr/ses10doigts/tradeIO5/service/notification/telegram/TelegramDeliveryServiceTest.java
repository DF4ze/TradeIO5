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
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import fr.ses10doigts.tradeIO5.service.notification.NotificationSettingsService;
import fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("TelegramDeliveryService : éligibilité, remise, retries, échecs terminaux")
class TelegramDeliveryServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-02T10:00:00Z");

    private NotificationDeliveryRepository deliveries;
    private TelegramLinkRepository links;
    private TelegramLinkService linkService;
    private TelegramBotsGateway bots;
    private TelegramPreferencesService telegramPrefs;
    private UserPreferencesService prefs;
    private TelegramDeliveryService service;
    private User user;
    private NotificationSettingsService settings;
    private TelegramLink link;

    @BeforeEach
    void setUp() {
        deliveries = mock(NotificationDeliveryRepository.class);
        links = mock(TelegramLinkRepository.class);
        linkService = mock(TelegramLinkService.class);
        bots = mock(TelegramBotsGateway.class);
        telegramPrefs = mock(TelegramPreferencesService.class);
        prefs = mock(UserPreferencesService.class);
        settings = mock(NotificationSettingsService.class);
        service = new TelegramDeliveryService(deliveries, links, linkService, bots, telegramPrefs, prefs, new FixedDomainClock(T0), mock(PlatformTransactionManager.class), settings);
        user = User.builder().id(1L).username("alice").build();
        link = TelegramLink.builder().user(user).bot(TelegramBotRole.USER).chatId(42L).linkedAt(T0).build();
        when(bots.available(any())).thenReturn(true);
        when(bots.appUrl()).thenReturn("");
        when(linkService.find(any(), any())).thenReturn(Optional.of(link));
        when(telegramPrefs.types(user)).thenReturn(EnumSet.of(AlertType.CREDENTIAL_PROBLEM));
        when(prefs.alertsDisabled(user)).thenReturn(Set.of());
    }

    private Notification notif(NotificationFlow flow, NotificationType type, NotificationSeverity sev) {
        return Notification.builder().id(5L).user(user).flow(flow).type(type).severity(sev).dedupKey("K").createdAt(T0).build();
    }

    private NotificationDelivery pending(Notification n) {
        NotificationDelivery d = NotificationDelivery.builder().id(9L).notification(n).channel(DeliveryChannel.TELEGRAM)
                .status(DeliveryStatus.PENDING).attempts(0).build();
        when(deliveries.findById(9L)).thenReturn(Optional.of(d));
        return d;
    }

    @Test
    @DisplayName("user : seulement les types choisis pour Telegram et non coupés dans l'app")
    void userEligibility() {
        assertTrue(service.eligible(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR)));
        assertFalse(service.eligible(notif(NotificationFlow.USER, NotificationType.PLAN_PROBLEM, NotificationSeverity.ERROR)));
        when(prefs.alertsDisabled(user)).thenReturn(Set.of(AlertType.CREDENTIAL_PROBLEM));
        assertFalse(service.eligible(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR)));
    }

    @Test
    @DisplayName("admin : alarme CRIT et actif à valider seulement")
    void adminEligibility() {
        assertTrue(service.eligible(notif(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, NotificationSeverity.ERROR)));
        assertTrue(service.eligible(notif(NotificationFlow.ADMIN, NotificationType.ASSET_TO_VALIDATE, NotificationSeverity.ERROR)));
        assertFalse(service.eligible(notif(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, NotificationSeverity.WARNING)));
    }

    @Test
    @DisplayName("enqueue : remise PENDING si lié et éligible ; rien si non lié ou bot indisponible")
    void enqueue() {
        service.enqueue(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        ArgumentCaptor<NotificationDelivery> cap = ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(deliveries).save(cap.capture());
        assertEquals(DeliveryChannel.TELEGRAM, cap.getValue().getChannel());
        assertEquals(DeliveryStatus.PENDING, cap.getValue().getStatus());

        when(linkService.find(any(), any())).thenReturn(Optional.empty());
        service.enqueue(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        when(linkService.find(any(), any())).thenReturn(Optional.of(link));
        when(bots.available(any())).thenReturn(false);
        service.enqueue(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        verify(deliveries).save(any());
    }

    @Test
    @DisplayName("envoi réussi : SENT, un seul envoi")
    void sent() {
        NotificationDelivery d = pending(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        service.deliverOne(9L);
        assertEquals(DeliveryStatus.SENT, d.getStatus());
        assertEquals(1, d.getAttempts());
        assertEquals(T0, d.getSentAt());
        verify(bots).send(eq(TelegramBotRole.USER), eq(42L), any());
        service.deliverOne(9L);
        verify(bots).send(any(), anyLong(), any());
    }

    @Test
    @DisplayName("échec retryable : retry en backoff (1 min puis 5), FAILED au 4e échec")
    void retries() {
        doThrow(new TelegramSendException(TelegramSendErrorReason.UNAVAILABLE, 502, null, "x", null)).when(bots).send(any(), anyLong(), any());
        NotificationDelivery d = pending(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        service.deliverOne(9L);
        assertEquals(DeliveryStatus.PENDING, d.getStatus());
        assertEquals(T0.plus(Duration.ofMinutes(1)), d.getNextAttemptAt());
        service.deliverOne(9L);
        assertEquals(T0.plus(Duration.ofMinutes(5)), d.getNextAttemptAt());
        service.deliverOne(9L);
        assertEquals(T0.plus(Duration.ofMinutes(15)), d.getNextAttemptAt());
        service.deliverOne(9L);
        assertEquals(DeliveryStatus.FAILED, d.getStatus());
        assertEquals(4, d.getAttempts());
        assertNull(d.getNextAttemptAt());
    }

    @Test
    @DisplayName("rate limit : respecte retry-after s'il dépasse le backoff")
    void retryAfter() {
        doThrow(new TelegramSendException(TelegramSendErrorReason.RATE_LIMITED, 429, 120, "x", null)).when(bots).send(any(), anyLong(), any());
        NotificationDelivery d = pending(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        service.deliverOne(9L);
        assertEquals(T0.plus(Duration.ofSeconds(120)), d.getNextAttemptAt());
    }

    @Test
    @DisplayName("bot bloqué : FAILED immédiat et liaison supprimée")
    void blocked() {
        doThrow(new TelegramSendException(TelegramSendErrorReason.BOT_BLOCKED, 403, null, "x", null)).when(bots).send(any(), anyLong(), any());
        NotificationDelivery d = pending(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        service.deliverOne(9L);
        assertEquals(DeliveryStatus.FAILED, d.getStatus());
        verify(links).delete(link);
    }

    @Test
    @DisplayName("token rejeté : FAILED sans suppression de la liaison")
    void unauthorized() {
        doThrow(new TelegramSendException(TelegramSendErrorReason.UNAUTHORIZED, 401, null, "x", null)).when(bots).send(any(), anyLong(), any());
        NotificationDelivery d = pending(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        service.deliverOne(9L);
        assertEquals(DeliveryStatus.FAILED, d.getStatus());
        verify(links, never()).delete(any());
    }

    @Test
    @DisplayName("notification clôturée, périmée ou compte délié : SKIPPED sans envoi")
    void skipped() {
        Notification cleared = notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR);
        cleared.setClearedAt(T0);
        NotificationDelivery d = pending(cleared);
        service.deliverOne(9L);
        assertEquals(DeliveryStatus.SKIPPED, d.getStatus());

        Notification old = notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR);
        old.setCreatedAt(T0.minus(Duration.ofHours(2)));
        d = pending(old);
        service.deliverOne(9L);
        assertEquals(DeliveryStatus.SKIPPED, d.getStatus());

        d = pending(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR));
        when(linkService.find(any(), any())).thenReturn(Optional.empty());
        service.deliverOne(9L);
        assertEquals(DeliveryStatus.SKIPPED, d.getStatus());
        verify(bots, never()).send(any(), anyLong(), any());
    }

    @Test
    @DisplayName("récap : éligible seulement si le user l'a voulu sur ce canal (sans seuil de gravité), flux user seulement")
    void recapEligibility() {
        Notification recap = notif(NotificationFlow.USER, NotificationType.DAILY_RECAP, NotificationSeverity.INFO);
        when(settings.recapWanted(user, DeliveryChannel.TELEGRAM)).thenReturn(true);
        assertTrue(service.eligible(recap));
        when(settings.recapWanted(user, DeliveryChannel.TELEGRAM)).thenReturn(false);
        assertFalse(service.eligible(recap));
        when(settings.recapWanted(user, DeliveryChannel.TELEGRAM)).thenReturn(true);
        assertFalse(service.eligible(notif(NotificationFlow.ADMIN, NotificationType.DAILY_RECAP, NotificationSeverity.INFO)));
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
}
