package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("MailUnsubscribeService : lien signé par user et par type")
class MailUnsubscribeServiceTest {

    private UserRepository users;
    private MailPreferencesService preferences;
    private MailGateway gateway;
    private MailUnsubscribeService service;
    private User alice;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        preferences = mock(MailPreferencesService.class);
        gateway = mock(MailGateway.class);
        when(gateway.appUrl()).thenReturn("https://tradeio.example");
        alice = User.builder().id(7L).username("alice").roles(Set.of()).build();
        when(users.findById(7L)).thenReturn(Optional.of(alice));
        service = new MailUnsubscribeService(users, preferences, gateway, "secret-de-test");
    }

    private static String param(String url, String key) {
        for (String kv : url.substring(url.indexOf('?') + 1).split("&")) {
            if (kv.startsWith(key + "=")) {
                return kv.substring(key.length() + 1);
            }
        }
        throw new AssertionError(key);
    }

    @Test
    @DisplayName("le lien généré se vérifie et désinscrit le bon type du bon user")
    void roundTrip() {
        String url = service.url(alice, NotificationType.PLAN_PROBLEM).orElseThrow();
        assertTrue(url.startsWith("https://tradeio.example" + MailUnsubscribeService.PATH + "?u=7&t=PLAN_PROBLEM&s="));
        var target = service.unsubscribe(7L, param(url, "t"), param(url, "s"));
        assertTrue(target.isPresent());
        verify(preferences).unsubscribe(alice, NotificationType.PLAN_PROBLEM);
    }

    @Test
    @DisplayName("signature d'un autre type, d'un autre user ou falsifiée : refusée, rien n'est modifié")
    void tampered() {
        String sig = param(service.url(alice, NotificationType.PLAN_PROBLEM).orElseThrow(), "s");
        assertTrue(service.unsubscribe(7L, "CREDENTIAL_PROBLEM", sig).isEmpty());
        assertTrue(service.unsubscribe(8L, "PLAN_PROBLEM", sig).isEmpty());
        assertTrue(service.unsubscribe(7L, "PLAN_PROBLEM", sig + "x").isEmpty());
        assertTrue(service.unsubscribe(7L, "N_IMPORTE_QUOI", sig).isEmpty());
        assertTrue(service.unsubscribe(null, "PLAN_PROBLEM", sig).isEmpty());
        verify(preferences, never()).unsubscribe(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("un type réservé aux admins n'est pas désinscriptible par un non-admin")
    void adminTypeForNonAdmin() {
        String sig = service.sign(7L, NotificationType.DOCTOR_ALARM);
        assertTrue(service.verify(7L, "DOCTOR_ALARM", sig).isEmpty());
    }

    @Test
    @DisplayName("sans secret ou sans URL d'app : aucun lien, aucune vérification possible")
    void disabled() {
        MailUnsubscribeService noSecret = new MailUnsubscribeService(users, preferences, gateway, "");
        assertTrue(noSecret.url(alice, NotificationType.PLAN_PROBLEM).isEmpty());
        assertTrue(noSecret.verify(7L, "PLAN_PROBLEM", "x").isEmpty());
        when(gateway.appUrl()).thenReturn("");
        assertFalse(service.url(alice, NotificationType.PLAN_PROBLEM).isPresent());
    }

    @Test
    @DisplayName("deux secrets différents donnent deux signatures différentes")
    void secretMatters() {
        MailUnsubscribeService other = new MailUnsubscribeService(users, preferences, gateway, "autre-secret");
        assertFalse(service.sign(7L, NotificationType.PLAN_PROBLEM).equals(other.sign(7L, NotificationType.PLAN_PROBLEM)));
        assertEquals(service.sign(7L, NotificationType.PLAN_PROBLEM), service.sign(7L, NotificationType.PLAN_PROBLEM));
    }
}
