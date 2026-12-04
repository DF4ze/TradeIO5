package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationPreferenceRepository;
import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.Role;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.RoleRepository;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel.MAIL;
import static fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel.ON_APP;
import static fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel.RECAP;
import static fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel.TELEGRAM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@DisplayName("NotificationPreferenceService : défauts, verrous, rôle, retour aux défauts")
class NotificationPreferenceServiceTest {

    @Autowired private NotificationPreferenceRepository rows;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;

    private NotificationPreferenceService service;
    private User alice;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new NotificationPreferenceService(rows);
        Role adminRole = roles.save(Role.builder().name(ERole.ROLE_ADMIN).build());
        alice = users.save(User.builder().username("alice").email("a@x.fr").password("x").enabled(true).roles(new HashSet<>()).build());
        admin = users.save(User.builder().username("root").email("r@x.fr").password("x").enabled(true).roles(new HashSet<>(Set.of(adminRole))).build());
    }

    private void set(User user, NotificationCatalog event, PreferenceChannel channel, boolean enabled) {
        service.update(user, List.of(new NotificationPreferenceService.Change(event.name(), channel, enabled)));
    }

    @Test
    @DisplayName("nouveau user : défauts selon la gravité, aucune ligne écrite")
    void defaults() {
        assertEquals(EnumSet.of(ON_APP, TELEGRAM, MAIL, RECAP), service.channels(alice, NotificationCatalog.CREDENTIAL_PROBLEM));
        assertEquals(EnumSet.of(ON_APP, TELEGRAM, RECAP), service.channels(alice, NotificationCatalog.PLAN_INCOMPLETE));
        assertEquals(EnumSet.of(ON_APP, RECAP), service.channels(alice, NotificationCatalog.DATA_UNAVAILABLE));
        assertEquals(EnumSet.of(RECAP), service.channels(alice, NotificationCatalog.ORDERS_EXECUTED));
        assertEquals(EnumSet.of(ON_APP, TELEGRAM, MAIL), service.channels(alice, NotificationCatalog.DAILY_RECAP));
        assertEquals(0, rows.count());
    }

    @Test
    @DisplayName("flux admin : défauts chez un admin, rien chez un user ; événement sans source jamais proposé")
    void adminAndUnavailable() {
        assertEquals(EnumSet.of(ON_APP, TELEGRAM, MAIL), service.channels(admin, NotificationCatalog.SYSTEM_CRIT));
        assertEquals(EnumSet.of(ON_APP), service.channels(admin, NotificationCatalog.SYSTEM_WARN));
        assertEquals(EnumSet.of(ON_APP, TELEGRAM), service.channels(admin, NotificationCatalog.ASSET_TO_VALIDATE));
        assertTrue(service.channels(alice, NotificationCatalog.SYSTEM_CRIT).isEmpty());
        assertTrue(service.channels(admin, NotificationCatalog.MACRO_EVENT).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> set(alice, NotificationCatalog.SYSTEM_CRIT, MAIL, true));
        assertThrows(IllegalArgumentException.class, () -> set(alice, NotificationCatalog.MACRO_EVENT, ON_APP, true));
        assertThrows(IllegalArgumentException.class, () -> set(alice, NotificationCatalog.ORDERS_EXECUTED, MAIL, true));
    }

    @Test
    @DisplayName("case verrouillée : reste cochée ; les autres canaux du même événement se coupent")
    void locked() {
        for (NotificationCatalog event : NotificationCatalog.values()) {
            if (event.level() == NotificationCatalog.Level.CRITICAL) {
                User who = event.flow() == NotificationFlow.ADMIN ? admin : alice;
                for (PreferenceChannel channel : event.applicable()) {
                    set(who, event, channel, false);
                }
                assertEquals(EnumSet.of(ON_APP), service.channels(who, event), event.name());
            }
        }
    }

    @Test
    @DisplayName("réglage enregistré puis défauts rétablis")
    void updateAndReset() {
        set(alice, NotificationCatalog.DATA_UNAVAILABLE, TELEGRAM, true);
        set(alice, NotificationCatalog.DATA_UNAVAILABLE, TELEGRAM, true);
        set(alice, NotificationCatalog.BUY_BLOCKED, ON_APP, false);
        assertTrue(service.wants(alice, NotificationCatalog.DATA_UNAVAILABLE, TELEGRAM));
        assertEquals(2, rows.count());
        service.reset(alice);
        assertEquals(0, rows.count());
        assertTrue(service.wants(alice, NotificationCatalog.BUY_BLOCKED, ON_APP));
    }
}
