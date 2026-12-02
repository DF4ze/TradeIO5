package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.user.UserTradingSettings;
import fr.ses10doigts.tradeIO5.repository.UserTradingSettingsRepository;
import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.Role;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("MailPreferencesService : défauts, types proposés, désinscription")
class MailPreferencesServiceTest {

    private UserTradingSettingsRepository repository;
    private MailPreferencesService service;
    private User user;
    private User admin;

    @BeforeEach
    void setUp() {
        repository = mock(UserTradingSettingsRepository.class);
        service = new MailPreferencesService(repository);
        user = User.builder().id(1L).username("alice").roles(Set.of()).build();
        admin = User.builder().id(2L).username("root").roles(Set.of(Role.builder().name(ERole.ROLE_ADMIN).build())).build();
        when(repository.findByUser(any())).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    @DisplayName("jamais réglé : défauts user (clé + plan) ; un admin reçoit aussi les types admin")
    void defaults() {
        assertEquals(EnumSet.of(NotificationType.CREDENTIAL_PROBLEM, NotificationType.PLAN_PROBLEM), service.types(user));
        assertTrue(service.types(admin).containsAll(MailPreferencesService.ADMIN_TYPES));
    }

    @Test
    @DisplayName("un non-admin ne peut pas choisir les types admin")
    void adminTypesFiltered() {
        Set<NotificationType> saved = service.setTypes(user, EnumSet.of(NotificationType.BUY_BLOCKED, NotificationType.DOCTOR_ALARM));
        assertEquals(EnumSet.of(NotificationType.BUY_BLOCKED), saved);
        ArgumentCaptor<UserTradingSettings> cap = ArgumentCaptor.forClass(UserTradingSettings.class);
        verify(repository).save(cap.capture());
        assertEquals("BUY_BLOCKED", cap.getValue().getMailTypes());
    }

    @Test
    @DisplayName("réglage vide conservé : aucun type (pas de retour aux défauts)")
    void emptyStaysEmpty() {
        UserTradingSettings s = UserTradingSettings.builder().user(user).mailTypes("").build();
        when(repository.findByUser(user)).thenReturn(Optional.of(s));
        assertTrue(service.types(user).isEmpty());
    }

    @Test
    @DisplayName("désinscription : retire un seul type, garde les autres")
    void unsubscribe() {
        UserTradingSettings s = UserTradingSettings.builder().user(user).mailTypes("CREDENTIAL_PROBLEM,PLAN_PROBLEM").build();
        when(repository.findByUser(user)).thenReturn(Optional.of(s));
        service.unsubscribe(user, NotificationType.PLAN_PROBLEM);
        assertEquals("CREDENTIAL_PROBLEM", s.getMailTypes());
        assertFalse(service.types(user).contains(NotificationType.PLAN_PROBLEM));
    }

    @Test
    @DisplayName("type retiré du code ignoré à la lecture")
    void unknownTypeIgnored() {
        assertEquals(EnumSet.of(NotificationType.BUY_BLOCKED), MailPreferencesService.parse("BUY_BLOCKED,ANCIEN_TYPE"));
    }
}
