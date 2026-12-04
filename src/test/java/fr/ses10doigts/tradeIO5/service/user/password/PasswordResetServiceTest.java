package fr.ses10doigts.tradeIO5.service.user.password;

import fr.ses10doigts.tradeIO5.repository.user.PasswordResetTokenRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRedirectService;
import fr.ses10doigts.tradeIO5.service.user.email.EmailPolicy;
import fr.ses10doigts.tradeIO5.service.user.email.LinkSendStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DataJpaTest
@DisplayName("Mot de passe : lien de réinitialisation à usage unique, éligibilité, temporisation, changement")
class PasswordResetServiceTest {

    @Autowired
    private PasswordResetTokenRepository tokens;
    @Autowired
    private UserRepository users;
    @Autowired
    private PlatformTransactionManager txManager;
    @Autowired
    private jakarta.persistence.EntityManager em;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private Instant now = Instant.parse("2026-12-04T10:00:00Z");
    private MailGateway gateway;
    private PasswordService passwords;
    private PasswordResetService service;
    private User user;

    @BeforeEach
    void setUp() {
        gateway = mock(MailGateway.class);
        MailRedirectService redirect = mock(MailRedirectService.class);
        when(gateway.available()).thenReturn(true);
        when(gateway.appUrl()).thenReturn("http://localhost:9003");
        when(redirect.activeAddress()).thenReturn(Optional.empty());
        DomainClock clock = () -> now;
        passwords = new PasswordService(users, tokens, encoder, clock);
        service = new PasswordResetService(tokens, users, passwords, new EmailPolicy(EmailPolicy.DEFAULT_BLOCKED), gateway, redirect, clock,
                txManager, Runnable::run);
        user = users.save(User.builder().username("alice").email("alice@mail.fr").password(encoder.encode("ancien-secret")).enabled(true).build());
    }

    private String lastToken() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(gateway, atLeastOnce()).send(anyString(), anyString(), text.capture(), isNull(), isNull());
        String s = text.getValue();
        int i = s.indexOf("?token=") + 7;
        return s.substring(i, s.indexOf('\n', i));
    }

    private User reload() {
        return users.findById(user.getId()).orElseThrow();
    }

    @Test
    @DisplayName("demande par adresse puis reset : mot de passe posé, adresse vérifiée, lien consommé")
    void resetOnce() {
        service.requestByEmail("  Alice@Mail.fr ");
        String token = lastToken();
        assertTrue(service.reset(token, "nouveau-secret", "nouveau-secret"));
        assertTrue(encoder.matches("nouveau-secret", reload().getPassword()));
        assertTrue(reload().isEmailVerified());
        assertEquals(now, reload().getPasswordChangedAt());
        assertFalse(service.reset(token, "autre-secret", "autre-secret"));
    }

    @Test
    @DisplayName("mot de passe refusé : lien toujours utilisable ; expiré : inutilisable")
    void refusedThenExpired() {
        service.requestLink(user);
        String token = lastToken();
        assertThrows(IllegalArgumentException.class, () -> service.reset(token, "court", "court"));
        assertThrows(IllegalArgumentException.class, () -> service.reset(token, "nouveau-secret", "different-secret"));
        assertTrue(service.isUsable(token));
        now = now.plus(PasswordResetService.TOKEN_TTL).plusSeconds(1);
        assertFalse(service.isUsable(token));
    }

    @Test
    @DisplayName("adresse inconnue ou compte désactivé : aucun envoi")
    void silentWhenIneligible() {
        service.requestByEmail("inconnu@mail.fr");
        user.setEnabled(false);
        users.save(user);
        service.requestByEmail("alice@mail.fr");
        verify(gateway, never()).send(anyString(), anyString(), anyString(), isNull(), isNull());
        assertTrue(tokens.findAll().isEmpty());
    }

    @Test
    @DisplayName("temporisation : second lien refusé avant 5 min")
    void throttled() {
        assertEquals(LinkSendStatus.SENT, service.requestLink(user));
        assertEquals(LinkSendStatus.RATE_LIMITED, service.requestLink(user));
        now = now.plus(Duration.ofMinutes(5)).plusSeconds(1);
        assertEquals(LinkSendStatus.SENT, service.requestLink(user));
    }

    @Test
    @DisplayName("changement : actuel exigé, liens en cours révoqués")
    void change() {
        service.requestLink(user);
        String token = lastToken();
        Long id = user.getId();
        assertThrows(IllegalArgumentException.class, () -> passwords.change(id, "faux", "nouveau-secret", "nouveau-secret"));
        passwords.change(id, "ancien-secret", "nouveau-secret", "nouveau-secret");
        // le test tient dans une seule transaction : vider le cache pour relire la révocation en base
        em.flush();
        em.clear();
        assertTrue(encoder.matches("nouveau-secret", reload().getPassword()));
        assertFalse(service.isUsable(token));
    }
}
