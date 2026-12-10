package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderStep;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepSide;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationPreference;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.user.UserTradingSettings;
import fr.ses10doigts.tradeIO5.repository.UserTradingSettingsRepository;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderStepRepository;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationPreferenceRepository;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("DailyRecapService : dû (heure de Paris), fenêtre, contenu sans montant, rien à dire = rien")
class DailyRecapServiceTest {

    // 2026-12-03 10:05 Paris
    private static final Instant NOW = Instant.parse("2026-12-03T09:05:00Z");
    private static final int TEN = 600;
    private static final ZoneId PARIS = NotificationDefaults.DEFAULT_ZONE;

    private UserTradingSettingsRepository settingsRepository;
    private RainbowLiveOrderStepRepository steps;
    private NotificationRepository notifications;
    private NotificationService notificationService;
    private DailyRecapService service;
    private User user;
    private UserTradingSettings row;
    private NotificationPreferenceRepository preferenceRows;

    @BeforeEach
    void setUp() {
        settingsRepository = mock(UserTradingSettingsRepository.class);
        steps = mock(RainbowLiveOrderStepRepository.class);
        notifications = mock(NotificationRepository.class);
        notificationService = mock(NotificationService.class);
        user = User.builder().id(1L).username("alice").build();
        row = UserTradingSettings.builder().user(user).build();
        when(settingsRepository.findByUser(user)).thenReturn(Optional.of(row));
        when(steps.findSentBetween(any(), any(), any(), any())).thenReturn(List.of());
        when(notifications.findByUserAndFlowAndTypeNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any(), any(), any(), any())).thenReturn(List.of());
        when(notifications.findByUserAndFlowAndClearedAtIsNull(any(), any())).thenReturn(List.of());
        preferenceRows = mock(NotificationPreferenceRepository.class);
        service = new DailyRecapService(mock(UserRepository.class), settingsRepository, new NotificationSettingsService(settingsRepository), steps,
                mock(fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanAssetRepository.class), mock(fr.ses10doigts.tradeIO5.repository.WalletRepository.class),
                notifications, notificationService, new NotificationPreferenceService(preferenceRows), new FixedDomainClock(NOW), mock(PlatformTransactionManager.class));
    }

    private static RainbowLiveOrderStep step(String asset, StepSide side) {
        return RainbowLiveOrderStep.builder().assetSymbol(asset).side(side).status(StepStatus.FILLED).build();
    }

    @Test
    @DisplayName("dû : heure atteinte (Paris) et pas encore traité ce jour-là ; le jalon d'hier ne compte pas")
    void isDue() {
        assertFalse(DailyRecapService.isDue(TEN, null, Instant.parse("2026-12-03T08:59:00Z"), PARIS), "09:59 Paris : trop tôt");
        assertTrue(DailyRecapService.isDue(TEN, null, Instant.parse("2026-12-03T09:00:00Z"), PARIS), "10:00 Paris pile");
        assertTrue(DailyRecapService.isDue(TEN, Instant.parse("2026-12-02T09:00:05Z"), NOW, PARIS), "jalon d'hier");
        assertFalse(DailyRecapService.isDue(TEN, Instant.parse("2026-12-03T09:00:05Z"), NOW, PARIS), "déjà traité aujourd'hui");
        // rattrapage après arrêt : 15:00 Paris, jalon d'hier => dû
        assertTrue(DailyRecapService.isDue(TEN, Instant.parse("2026-12-02T09:00:05Z"), Instant.parse("2026-12-03T14:00:00Z"), PARIS));
        // jour de Paris, pas UTC : jalon à 23:30 UTC le 2 (00:30 Paris le 3) = déjà traité le 3
        assertFalse(DailyRecapService.isDue(TEN, Instant.parse("2026-12-02T23:30:00Z"), NOW, PARIS));
    }

    @Test
    @DisplayName("dû selon le fuseau du user : même instant, dû à Paris, pas à New York ; heure inexistante => à l'instant du saut")
    void isDuePerZone() {
        assertTrue(DailyRecapService.isDue(TEN, null, NOW, PARIS));
        assertFalse(DailyRecapService.isDue(TEN, null, NOW, ZoneId.of("America/New_York")));
        // 2026-03-29, Paris : 02:30 n'existe pas, dû à 03:00 (01:00 UTC)
        assertFalse(DailyRecapService.isDue(150, null, Instant.parse("2026-03-29T00:59:00Z"), PARIS));
        assertTrue(DailyRecapService.isDue(150, null, Instant.parse("2026-03-29T01:00:00Z"), PARIS));
        // changement vers l'ouest après le récap du jour : pas de second récap
        assertFalse(DailyRecapService.isDue(TEN, NOW, NOW.plusSeconds(8 * 3600), ZoneId.of("America/New_York")));
    }

    @Test
    @DisplayName("process : date et clé du récap dans le fuseau du user")
    void publishesInUserZone() {
        row.setTimeZone("Pacific/Auckland");
        row.setRecapMinute(0);
        when(steps.findSentBetween(any(), any(), any(), any())).thenReturn(List.of(step("BTC", StepSide.BUY)));
        Instant lateUtc = Instant.parse("2026-12-03T12:00:00Z");
        assertEquals(Boolean.TRUE, service.process(user, lateUtc));
        ArgumentCaptor<NotificationEvent> cap = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(notificationService).publish(eq(user), cap.capture());
        assertEquals("DAILY_RECAP:2026-12-04", cap.getValue().dedupKey());
    }

    @Test
    @DisplayName("message : comptes et actifs seulement, rien => vide")
    void message() {
        assertEquals(Optional.empty(), DailyRecapService.message(LocalDate.of(2026, 12, 3), Map.of(), Map.of(), Map.of()));
        Map<String, Integer> orders = new TreeMap<>(Map.of("BTC achat", 2, "ETH vente", 1));
        Optional<String> m = DailyRecapService.message(LocalDate.of(2026, 12, 3), orders, Map.of("SOL (KRAKEN)", 1),
                Map.of("plan d'ordres bloqué ou en échec (BTC)", 1));
        assertEquals("""
                Récap du 03/12

                ✅ Ordres exécutés
                • BTC achat ×2
                • ETH vente ×1

                🧪 Simulations
                • SOL (KRAKEN) ×1

                🔔 Événements
                • plan d'ordres bloqué ou en échec (BTC) ×1""", m.orElseThrow());
        assertFalse(m.orElseThrow().matches(".*\\d+[.,]\\d+.*"), "aucun montant décimal");
    }

    @Test
    @DisplayName("process : pas dû => null, rien écrit")
    void notDue() {
        assertNull(service.process(user, Instant.parse("2026-12-03T08:00:00Z")));
        verify(settingsRepository, never()).save(any());
        verify(notificationService, never()).publish(any(), any());
    }

    @Test
    @DisplayName("process : ordres + événements => récap INFO publié, jalon avancé, fenêtre = depuis le jalon")
    void publishes() {
        Instant last = Instant.parse("2026-12-02T09:00:05Z");
        row.setLastRecapAt(last);
        when(steps.findSentBetween(eq(user), eq(last), eq(NOW), any())).thenReturn(List.of(step("BTC", StepSide.BUY), step("BTC", StepSide.BUY), step("ETH", StepSide.SELL)));
        Notification n = Notification.builder().user(user).flow(NotificationFlow.USER).type(NotificationType.CREDENTIAL_PROBLEM)
                .severity(NotificationSeverity.ERROR).build();
        when(notifications.findByUserAndFlowAndTypeNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(eq(user), eq(NotificationFlow.USER),
                eq(NotificationType.DAILY_RECAP), eq(last), eq(NOW))).thenReturn(List.of(n));

        assertEquals(Boolean.TRUE, service.process(user, NOW));
        assertEquals(NOW, row.getLastRecapAt());
        ArgumentCaptor<NotificationEvent> cap = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(notificationService).publish(eq(user), cap.capture());
        NotificationEvent e = cap.getValue();
        assertEquals(NotificationType.DAILY_RECAP, e.type());
        assertEquals(NotificationSeverity.INFO, e.severity());
        assertEquals("DAILY_RECAP:2026-12-03", e.dedupKey());
        assertTrue(e.message().contains("BTC achat ×2") && e.message().contains("ETH vente ×1") && e.message().contains("clé"));
    }

    @Test
    @DisplayName("process : rien à dire => pas de notification, jalon avancé, récap précédent clos")
    void nothingToSay() {
        row.setLastRecapAt(Instant.parse("2026-12-02T09:00:05Z"));
        Notification previous = Notification.builder().user(user).flow(NotificationFlow.USER).type(NotificationType.DAILY_RECAP).severity(NotificationSeverity.INFO).build();
        when(notifications.findByUserAndFlowAndClearedAtIsNull(user, NotificationFlow.USER)).thenReturn(List.of(previous));

        assertEquals(Boolean.FALSE, service.process(user, NOW));
        verify(notificationService, never()).publish(any(), any());
        assertEquals(NOW, row.getLastRecapAt());
        assertNotNull(previous.getClearedAt());
    }

    private NotificationPreference off(NotificationCatalog event, PreferenceChannel channel) {
        return NotificationPreference.builder().user(user).eventCode(event.name()).channel(channel).enabled(false).build();
    }

    @Test
    @DisplayName("process : récap sans aucun canal => jalon avancé sans notification (pas de fenêtre géante à la réactivation)")
    void disabled() {
        when(preferenceRows.findByUser(user)).thenReturn(List.of(off(NotificationCatalog.DAILY_RECAP, PreferenceChannel.ON_APP),
                off(NotificationCatalog.DAILY_RECAP, PreferenceChannel.TELEGRAM), off(NotificationCatalog.DAILY_RECAP, PreferenceChannel.MAIL)));
        when(steps.findSentBetween(any(), any(), any(), any())).thenReturn(List.of(step("BTC", StepSide.BUY)));
        assertEquals(Boolean.FALSE, service.process(user, NOW));
        assertEquals(NOW, row.getLastRecapAt());
        verify(notificationService, never()).publish(any(), any());
    }

    @Test
    @DisplayName("process : seules les lignes cochées au récap y figurent (ordres exécutés et événements)")
    void recapColumn() {
        when(preferenceRows.findByUser(user)).thenReturn(List.of(off(NotificationCatalog.ORDERS_EXECUTED, PreferenceChannel.RECAP),
                off(NotificationCatalog.CREDENTIAL_PROBLEM, PreferenceChannel.RECAP)));
        when(steps.findSentBetween(any(), any(), any(), any())).thenReturn(List.of(step("BTC", StepSide.BUY)));
        when(notifications.findByUserAndFlowAndTypeNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any(), any(), any(), any()))
                .thenReturn(List.of(Notification.builder().user(user).flow(NotificationFlow.USER).type(NotificationType.CREDENTIAL_PROBLEM)
                        .severity(NotificationSeverity.ERROR).build()));
        assertEquals(Boolean.FALSE, service.process(user, NOW));
        verify(notificationService, never()).publish(any(), any());
    }
}
