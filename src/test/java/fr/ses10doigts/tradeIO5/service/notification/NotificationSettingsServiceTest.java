package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.user.UserTradingSettings;
import fr.ses10doigts.tradeIO5.repository.UserTradingSettingsRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("NotificationSettingsService : défauts, heures calmes (heure de Paris), CRIT SYSTEM jamais différé")
class NotificationSettingsServiceTest {

    // 2026-12-02 22:30 Paris (UTC+1 en décembre)
    private static final Instant NIGHT = Instant.parse("2026-12-02T21:30:00Z");
    private static final int H22 = 22 * 60;
    private static final int H07 = 7 * 60;

    private UserTradingSettingsRepository repository;
    private NotificationSettingsService service;
    private User user;

    @BeforeEach
    void setUp() {
        repository = mock(UserTradingSettingsRepository.class);
        service = new NotificationSettingsService(repository);
        user = User.builder().id(1L).username("alice").build();
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private void stored(UserTradingSettings s) {
        when(repository.findByUser(user)).thenReturn(Optional.of(s));
    }

    private Notification notif(NotificationFlow flow, NotificationType type, NotificationSeverity sev) {
        return Notification.builder().user(user).flow(flow).type(type).severity(sev).build();
    }

    @Test
    @DisplayName("défauts sans réglage : récap actif sur tous les canaux à 10:00, aucune heure calme")
    void defaults() {
        when(repository.findByUser(user)).thenReturn(Optional.empty());
        NotificationSettingsService.Settings s = service.get(user);
        assertTrue(s.recapEnabled() && s.recapMail() && s.recapTelegram());
        assertEquals(600, s.recapMinute());
        assertEquals(null, s.quietStartMin());
        assertTrue(service.recapWanted(user, DeliveryChannel.MAIL));
    }

    @Test
    @DisplayName("récap : désactivé ou canal décoché => non voulu ; On App suit l'activation")
    void recapWanted() {
        stored(UserTradingSettings.builder().user(user).recapMail(false).build());
        assertFalse(service.recapWanted(user, DeliveryChannel.MAIL));
        assertTrue(service.recapWanted(user, DeliveryChannel.TELEGRAM));
        stored(UserTradingSettings.builder().user(user).recapEnabled(false).build());
        assertFalse(service.recapWanted(user, DeliveryChannel.TELEGRAM));
        assertFalse(service.recapWanted(user, DeliveryChannel.ON_APP));
    }

    @Test
    @DisplayName("plage 22:00-07:00 (franchit minuit) : la nuit => fin à 07:00 Paris ; en journée => rien")
    void quietEndAcrossMidnight() {
        assertEquals(Optional.of(Instant.parse("2026-12-03T06:00:00Z")), NotificationSettingsService.quietEnd(H22, H07, NIGHT, NotificationDefaults.DEFAULT_ZONE));
        // 03:00 Paris : même plage, fin le jour même
        assertEquals(Optional.of(Instant.parse("2026-12-03T06:00:00Z")),
                NotificationSettingsService.quietEnd(H22, H07, Instant.parse("2026-12-03T02:00:00Z"), NotificationDefaults.DEFAULT_ZONE));
        assertEquals(Optional.empty(), NotificationSettingsService.quietEnd(H22, H07, Instant.parse("2026-12-03T12:00:00Z"), NotificationDefaults.DEFAULT_ZONE));
        // bornes : début inclus, fin exclue
        assertTrue(NotificationSettingsService.quietEnd(H22, H07, Instant.parse("2026-12-02T21:00:00Z"), NotificationDefaults.DEFAULT_ZONE).isPresent());
        assertEquals(Optional.empty(), NotificationSettingsService.quietEnd(H22, H07, Instant.parse("2026-12-03T06:00:00Z"), NotificationDefaults.DEFAULT_ZONE));
    }

    @Test
    @DisplayName("plage dans la journée (13:00-14:00), plage vide ou absente, heure d'été")
    void quietEndOtherShapes() {
        assertEquals(Optional.of(Instant.parse("2026-12-02T13:00:00Z")),
                NotificationSettingsService.quietEnd(13 * 60, 14 * 60, Instant.parse("2026-12-02T12:30:00Z"), NotificationDefaults.DEFAULT_ZONE));
        assertEquals(Optional.empty(), NotificationSettingsService.quietEnd(H22, H22, NIGHT, NotificationDefaults.DEFAULT_ZONE));
        assertEquals(Optional.empty(), NotificationSettingsService.quietEnd(null, H07, NIGHT, NotificationDefaults.DEFAULT_ZONE));
        // été (UTC+2) : 23:30 Paris = 21:30 UTC ; fin 07:00 Paris = 05:00 UTC
        assertEquals(Optional.of(Instant.parse("2026-07-02T05:00:00Z")),
                NotificationSettingsService.quietEnd(H22, H07, Instant.parse("2026-07-01T21:30:00Z"), NotificationDefaults.DEFAULT_ZONE));
    }

    @Test
    @DisplayName("deferUntil : CRIT SYSTEM admin jamais différé ; actif à valider, flux user et récap différés")
    void deferralRules() {
        stored(UserTradingSettings.builder().user(user).quietStartMin(H22).quietEndMin(H07).build());
        assertEquals(Optional.empty(), service.deferUntil(notif(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, NotificationSeverity.ERROR), NIGHT));
        assertTrue(service.deferUntil(notif(NotificationFlow.ADMIN, NotificationType.ASSET_TO_VALIDATE, NotificationSeverity.ERROR), NIGHT).isPresent());
        assertTrue(service.deferUntil(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR), NIGHT).isPresent());
        assertTrue(service.deferUntil(notif(NotificationFlow.USER, NotificationType.DAILY_RECAP, NotificationSeverity.INFO), NIGHT).isPresent());
        assertEquals(Optional.empty(), service.deferUntil(notif(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR),
                Instant.parse("2026-12-03T12:00:00Z")));
    }

    @Test
    @DisplayName("mise à jour : validation des heures (pas de 15 min pour le récap), plage vide = aucune")
    void update() {
        when(repository.findByUser(user)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.update(user, new NotificationSettingsService.Settings(true, true, true, 605, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> service.update(user, new NotificationSettingsService.Settings(true, true, true, 600, 1500, 60, null)));
        NotificationSettingsService.Settings ok = service.update(user, new NotificationSettingsService.Settings(true, false, true, 540, H22, H22, null));
        assertEquals(540, ok.recapMinute());
        assertEquals(null, ok.quietStartMin(), "plage vide = aucune");
        assertFalse(ok.recapMail());
        assertEquals(NotificationSettingsService.quietEnd(null, null, NIGHT, NotificationDefaults.DEFAULT_ZONE), Optional.empty());
    }

    @Test
    @DisplayName("fuseau : défaut Europe/Paris (valeur nulle ou inconnue), conservé si absent, 400 sur offset ou inconnu")
    void timeZone() {
        stored(UserTradingSettings.builder().user(user).build());
        assertEquals("Europe/Paris", service.get(user).timeZone());
        stored(UserTradingSettings.builder().user(user).timeZone("Mars/Olympus").build());
        assertEquals("Europe/Paris", service.get(user).timeZone());
        stored(UserTradingSettings.builder().user(user).timeZone("America/Montreal").build());
        assertEquals("America/Montreal", service.update(user, new NotificationSettingsService.Settings(true, true, true, 600, null, null, null)).timeZone());
        assertEquals("Asia/Tokyo", service.update(user, new NotificationSettingsService.Settings(true, true, true, 600, null, null, "Asia/Tokyo")).timeZone());
        for (String bad : new String[] {"+02:00", "Etc/GMT+2", "Mars/Olympus"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.update(user, new NotificationSettingsService.Settings(true, true, true, 600, null, null, bad)), bad);
        }
        assertTrue(NotificationSettingsService.timeZones().contains("Europe/Paris"));
    }

    @Test
    @DisplayName("deux users, fuseaux différents : même instant, nuit à Paris, journée à Tokyo")
    void perUserZone() {
        stored(UserTradingSettings.builder().user(user).quietStartMin(H22).quietEndMin(H07).build());
        User other = User.builder().id(2L).username("bob").build();
        when(repository.findByUser(other)).thenReturn(Optional.of(UserTradingSettings.builder().user(other).quietStartMin(H22).quietEndMin(H07)
                .timeZone("Asia/Tokyo").build()));
        Instant evening = Instant.parse("2026-12-02T22:30:00Z"); // 23:30 Paris, 07:30 Tokyo
        assertTrue(service.deferUntil(notif(NotificationFlow.USER, NotificationType.PLAN_PROBLEM, NotificationSeverity.ERROR), evening).isPresent());
        Notification forOther = Notification.builder().user(other).flow(NotificationFlow.USER).type(NotificationType.PLAN_PROBLEM)
                .severity(NotificationSeverity.ERROR).build();
        assertEquals(Optional.empty(), service.deferUntil(forOther, evening));
    }

    @Test
    @DisplayName("heure d'été (29/03) : fin de plage inexistante => instant du saut ; nuit raccourcie")
    void springForward() {
        assertEquals(Optional.of(Instant.parse("2026-03-29T01:00:00Z")),
                NotificationSettingsService.quietEnd(H22, 150, Instant.parse("2026-03-29T00:30:00Z"), NotificationDefaults.DEFAULT_ZONE));
        assertEquals(Optional.of(Instant.parse("2026-03-29T05:00:00Z")),
                NotificationSettingsService.quietEnd(H22, H07, Instant.parse("2026-03-28T22:00:00Z"), NotificationDefaults.DEFAULT_ZONE));
    }

    @Test
    @DisplayName("heure d'hiver (25/10) : fin doublée => 1re occurrence, 2e si la 1re est passée (jamais dans le passé)")
    void fallBack() {
        // 02:10 CEST (1er passage) : fin 02:30 CEST
        assertEquals(Optional.of(Instant.parse("2026-10-25T00:30:00Z")),
                NotificationSettingsService.quietEnd(H22, 150, Instant.parse("2026-10-25T00:10:00Z"), NotificationDefaults.DEFAULT_ZONE));
        // 02:10 CET (2e passage) : fin 02:30 CET
        assertEquals(Optional.of(Instant.parse("2026-10-25T01:30:00Z")),
                NotificationSettingsService.quietEnd(H22, 150, Instant.parse("2026-10-25T01:10:00Z"), NotificationDefaults.DEFAULT_ZONE));
    }
}
