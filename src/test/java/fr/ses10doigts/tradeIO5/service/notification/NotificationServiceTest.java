package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.NotificationDtos.NotificationPageDto;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationPreferenceRepository;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationRepository;
import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.Role;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.RoleRepository;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@DisplayName("NotificationService : notifier à la transition, flux user / admin séparés")
class NotificationServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-02T10:00:00Z");

    @Autowired private NotificationRepository notifications;
    @Autowired private NotificationDeliveryRepository deliveries;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private NotificationPreferenceRepository preferenceRows;

    private NotificationPreferenceService preferences;

    private FixedDomainClock clock;
    private NotificationService service;
    private User alice;
    private User bob;
    private User admin;

    @BeforeEach
    void setUp() {
        clock = new FixedDomainClock(T0);
        preferences = new NotificationPreferenceService(preferenceRows);
        service = new NotificationService(notifications, deliveries, users, clock, preferences);
        Role adminRole = roles.save(Role.builder().name(ERole.ROLE_ADMIN).build());
        alice = users.save(User.builder().username("alice").email("a@x.fr").password("x").enabled(true).roles(new HashSet<>()).build());
        bob = users.save(User.builder().username("bob").email("b@x.fr").password("x").enabled(true).roles(new HashSet<>()).build());
        admin = users.save(User.builder().username("root").email("r@x.fr").password("x").enabled(true).roles(new HashSet<>(Set.of(adminRole))).build());
    }

    private static NotificationEvent user(String key, NotificationSeverity severity) {
        return new NotificationEvent(NotificationFlow.USER, NotificationType.BUY_BLOCKED, severity, key, "Achat BTC bloqué", "BTC");
    }

    private static NotificationEvent alarm(String key, NotificationSeverity severity) {
        return new NotificationEvent(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, severity, "ALARM:" + key, "DATABASE : lente", null);
    }

    @Test
    @DisplayName("une condition qui dure ne notifie qu'une fois, même lue ; une remise On App est créée")
    void notifiesOnceWhileConditionLasts() {
        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING)));
        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING)));
        Long id = service.list(alice, false, 0, 20).items().getFirst().id();
        service.markRead(alice, id);
        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING)));

        assertEquals(1, notifications.count());
        assertEquals(1, deliveries.count());
        assertEquals(0, service.unreadCount(alice).total());
    }

    @Test
    @DisplayName("condition disparue : clôturée (reste consultable) ; réapparition : nouvelle notification")
    void clearedThenReappears() {
        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING)));
        service.syncUserFlow(alice, List.of());
        NotificationPageDto afterClear = service.list(alice, false, 0, 20);
        assertEquals(1, afterClear.total());
        assertFalse(afterClear.items().getFirst().active());
        assertNotNull(afterClear.items().getFirst().readAt());
        assertEquals(0, service.unreadCount(alice).total());

        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING)));
        assertEquals(2, service.list(alice, false, 0, 20).total());
        assertEquals(1, service.list(alice, false, 0, 20).items().stream().filter(n -> n.active()).count());
    }

    @Test
    @DisplayName("gravité en hausse : l'ancienne est clôturée, une nouvelle est créée ; en baisse : rien")
    void escalation() {
        service.syncUserFlow(alice, List.of(user("K", NotificationSeverity.WARNING)));
        service.syncUserFlow(alice, List.of(user("K", NotificationSeverity.ERROR)));
        assertEquals(2, notifications.count());
        service.syncUserFlow(alice, List.of(user("K", NotificationSeverity.WARNING)));
        assertEquals(2, notifications.count());
    }

    @Test
    @DisplayName("flux user : isolé par utilisateur, un admin n'est notifié que de ses propres actifs")
    void userFlowIsPerUser() {
        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING)));
        service.syncUserFlow(admin, List.of(user("BUY_BLOCKED:9", NotificationSeverity.WARNING)));

        assertEquals(1, service.list(alice, false, 0, 20).total());
        assertEquals(0, service.list(bob, false, 0, 20).total());
        assertEquals(1, service.list(admin, false, 0, 20).total());
        assertEquals("BUY_BLOCKED:9", notifications.findAll().stream().filter(n -> n.getUser().equals(admin)).findFirst().orElseThrow().getDedupKey());
    }

    @Test
    @DisplayName("flux admin : seulement les admins ; le non-admin ne le voit jamais")
    void adminFlowOnlyForAdmins() {
        service.publishToAdmins(alarm("DATABASE:db", NotificationSeverity.ERROR));
        service.syncUserFlow(admin, List.of(user("BUY_BLOCKED:9", NotificationSeverity.WARNING)));

        assertEquals(2, service.list(admin, false, 0, 20).total());
        assertEquals(1, service.unreadCount(admin).admin());
        assertEquals(1, service.unreadCount(admin).user());
        assertEquals(0, service.list(alice, false, 0, 20).total());
        assertEquals(0, service.unreadCount(alice).admin());

        service.clearForAdmins("ALARM:DATABASE:db");
        assertFalse(service.list(admin, false, 0, 20).items().stream().filter(n -> n.flow() == NotificationFlow.ADMIN).findFirst().orElseThrow().active());
    }

    @Test
    @DisplayName("marquer lu : filtre non-lus, tout lu, et 404 sur la notification d'un autre")
    void readHandling() {
        service.syncUserFlow(alice, List.of(user("A", NotificationSeverity.WARNING), user("B", NotificationSeverity.ERROR)));
        assertEquals(2, service.unreadCount(alice).total());
        Long first = service.list(alice, true, 0, 20).items().getFirst().id();

        service.markRead(alice, first);
        assertEquals(1, service.list(alice, true, 0, 20).total());
        assertNotNull(service.list(alice, false, 0, 20).items().stream().filter(n -> n.id().equals(first)).findFirst().orElseThrow().readAt());
        assertThrows(ResponseStatusException.class, () -> service.markRead(bob, first));

        assertEquals(1, service.markAllRead(alice));
        assertEquals(0, service.unreadCount(alice).total());
    }

    @Test
    @DisplayName("purge : seules les notifications clôturées avant la coupure partent, leurs remises avec")
    void purgeKeepsActive() {
        service.syncUserFlow(alice, List.of(user("A", NotificationSeverity.WARNING), user("B", NotificationSeverity.WARNING)));
        clock.set(T0.plus(Duration.ofDays(1)));
        service.syncUserFlow(alice, List.of(user("B", NotificationSeverity.WARNING)));
        clock.set(T0.plus(Duration.ofDays(100)));

        Instant cutoff = T0.plus(Duration.ofDays(50));
        deliveries.purgeOfNotificationsClearedBefore(cutoff);
        assertEquals(1, notifications.purgeClearedBefore(cutoff));

        assertEquals(1, notifications.count());
        assertEquals(1, deliveries.count());
        assertTrue(service.list(alice, false, 0, 20).items().getFirst().active());
    }

    @Test
    @DisplayName("l'alignement du flux user ne clôt jamais le récap quotidien (remplacé par le suivant, pas dérivé d'une condition)")
    void syncKeepsRecapOpen() {
        service.publish(alice, new NotificationEvent(NotificationFlow.USER, NotificationType.DAILY_RECAP, NotificationSeverity.INFO, "DAILY_RECAP:2026-12-02",
                "Récap du 02/12", null));
        service.syncUserFlow(alice, List.of());
        assertTrue(service.list(alice, false, 0, 20).items().getFirst().active());
    }

    @Test
    void syncKeepsCashLowOpen() {
        service.publish(alice, new NotificationEvent(NotificationFlow.USER, NotificationType.CASH_LOW, NotificationSeverity.WARNING, "CASH_LOW:1",
                "Cash bas", null));
        service.syncUserFlow(alice, List.of());
        assertTrue(service.list(alice, false, 0, 20).items().getFirst().active());
    }

    private void off(User who, NotificationCatalog event, PreferenceChannel... channels) {
        preferences.update(who, java.util.Arrays.stream(channels)
                .map(c -> new NotificationPreferenceService.Change(event.name(), c, false)).toList());
    }

    @Test
    @DisplayName("aucun canal voulu : rien n'est créé, et l'alerte ouverte est close")
    void noChannelNoNotification() {
        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING)));
        off(alice, NotificationCatalog.BUY_BLOCKED, PreferenceChannel.ON_APP, PreferenceChannel.TELEGRAM, PreferenceChannel.RECAP);
        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING), user("BUY_BLOCKED:8", NotificationSeverity.WARNING)));
        assertEquals(1, notifications.count());
        assertFalse(service.list(alice, false, 0, 20).items().getFirst().active());
    }

    @Test
    @DisplayName("récap seul : notification créée sans remise On App, absente de la liste et du compteur")
    void recapOnlyHiddenFromApp() {
        off(alice, NotificationCatalog.BUY_BLOCKED, PreferenceChannel.ON_APP, PreferenceChannel.TELEGRAM);
        service.syncUserFlow(alice, List.of(user("BUY_BLOCKED:7", NotificationSeverity.WARNING)));
        assertEquals(1, notifications.count());
        assertEquals(0, deliveries.count());
        assertEquals(0, service.list(alice, false, 0, 20).total());
        assertEquals(0, service.unreadCount(alice).total());
        assertEquals(0, service.markAllRead(alice));
    }

    @Test
    @DisplayName("événement critique : impossible à retirer de l'app")
    void criticalStaysInApp() {
        off(alice, NotificationCatalog.CREDENTIAL_PROBLEM, PreferenceChannel.values());
        service.publish(alice, new NotificationEvent(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR,
                "CREDENTIAL_PROBLEM:7", "clé", "BTC"));
        assertEquals(1, service.list(alice, false, 0, 20).total());
    }

    private static NotificationEvent regime(String day) {
        return new NotificationEvent(NotificationFlow.USER, NotificationType.REGIME_SWITCH, NotificationSeverity.INFO, "REGIME_SWITCH:4:" + day,
                "Bull -> Bear", "BTC");
    }

    @Test
    @DisplayName("événement ponctuel : reste ouvert sans condition, clos par le suivant de la même cible ou après sa durée de vie")
    void oneShot() {
        service.syncUserFlow(alice, List.of(regime("2026-12-02")));
        service.syncUserFlow(alice, List.of());
        assertTrue(service.list(alice, false, 0, 20).items().getFirst().active());
        service.syncUserFlow(alice, List.of(regime("2026-12-05")));
        assertEquals(1, service.list(alice, false, 0, 20).items().stream().filter(n -> n.active()).count());
        clock.set(T0.plus(Duration.ofDays(NotificationDefaults.ONE_SHOT_TTL_DAYS + 1)));
        service.syncUserFlow(alice, List.of());
        assertEquals(0, service.list(alice, false, 0, 20).items().stream().filter(n -> n.active()).count());
    }
}
