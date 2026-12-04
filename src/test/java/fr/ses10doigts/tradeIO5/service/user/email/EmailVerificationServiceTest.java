package fr.ses10doigts.tradeIO5.service.user.email;

import fr.ses10doigts.tradeIO5.model.entity.user.EmailVerificationToken;
import fr.ses10doigts.tradeIO5.repository.user.EmailVerificationTokenRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRedirectService;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailTransportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DataJpaTest
@DisplayName("EmailVerificationService : jeton haché à usage unique, expiration, révocation, temporisation du renvoi user")
class EmailVerificationServiceTest {

    @Autowired
    private EmailVerificationTokenRepository tokens;
    @Autowired
    private UserRepository users;
    @Autowired
    private PlatformTransactionManager txManager;

    private Instant now = Instant.parse("2026-12-04T10:00:00Z");
    private MailGateway gateway;
    private MailRedirectService redirect;
    private EmailVerificationService service;
    private User user;

    @BeforeEach
    void setUp() {
        gateway = mock(MailGateway.class);
        redirect = mock(MailRedirectService.class);
        when(gateway.available()).thenReturn(true);
        when(gateway.appUrl()).thenReturn("http://localhost:9003");
        when(redirect.activeAddress()).thenReturn(Optional.empty());
        DomainClock clock = () -> now;
        service = new EmailVerificationService(tokens, users, new EmailPolicy(EmailPolicy.DEFAULT_BLOCKED), gateway, redirect, clock, txManager);
        user = users.save(User.builder().username("alice").email("alice@mail.fr").password("x").enabled(true).build());
    }

    /** Jeton du dernier mail envoyé. */
    private String lastToken() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(gateway, atLeastOnce()).send(anyString(), anyString(), text.capture(), isNull(), isNull());
        String s = text.getValue();
        int i = s.indexOf("?token=") + 7;
        return s.substring(i, s.indexOf('\n', i));
    }

    @Test
    @DisplayName("lien envoyé, haché en base, consommable une seule fois")
    void singleUse() {
        assertEquals(LinkSendStatus.SENT, service.sendLink(user));
        String token = lastToken();
        EmailVerificationToken stored = tokens.findAll().getFirst();
        assertNotEquals(token, stored.getTokenHash());
        assertEquals(fr.ses10doigts.tradeIO5.service.user.LinkTokens.hash(token), stored.getTokenHash());
        assertTrue(service.isUsable(token));
        assertTrue(service.confirm(token));
        assertTrue(users.findById(user.getId()).orElseThrow().isEmailVerified());
        assertFalse(service.confirm(token));
    }

    @Test
    @DisplayName("expiré, inconnu, remplacé par un nouveau lien ou adresse changée : refusé")
    void rejected() {
        service.sendLink(user);
        String first = lastToken();
        now = now.plus(Duration.ofMinutes(2));
        service.sendLink(user);
        String second = lastToken();
        assertFalse(service.confirm(first));
        assertFalse(service.confirm("inconnu"));
        assertFalse(service.confirm(null));
        service.assign(user, "autre@mail.fr");
        assertFalse(service.confirm(second));
        now = now.plus(Duration.ofMinutes(2));
        service.sendLink(user);
        String third = lastToken();
        now = now.plus(EmailVerificationService.TOKEN_TTL);
        assertFalse(service.confirm(third));
    }

    @Test
    @DisplayName("renvoi user : immédiat, puis 5 min, 30 min, puis blocage jusqu'à 24 h après le premier")
    void userLadder() {
        Instant first = now;
        assertNull(service.nextSendAt(user));
        assertEquals(LinkSendStatus.SENT, service.requestLink(user).status());
        assertEquals(first.plus(Duration.ofMinutes(5)), service.nextSendAt(user));
        assertEquals(LinkSendStatus.RATE_LIMITED, service.requestLink(user).status());
        now = now.plus(Duration.ofMinutes(5));
        assertEquals(LinkSendStatus.SENT, service.requestLink(user).status());
        now = now.plus(Duration.ofMinutes(29));
        assertEquals(LinkSendStatus.RATE_LIMITED, service.requestLink(user).status());
        now = now.plus(Duration.ofMinutes(1));
        assertEquals(first.plus(fr.ses10doigts.tradeIO5.service.user.LinkThrottle.WINDOW), service.requestLink(user).nextSendAt());
        now = first.plus(fr.ses10doigts.tradeIO5.service.user.LinkThrottle.WINDOW).minusSeconds(1);
        assertEquals(LinkSendStatus.RATE_LIMITED, service.requestLink(user).status());
        now = first.plus(fr.ses10doigts.tradeIO5.service.user.LinkThrottle.WINDOW);
        assertEquals(LinkSendStatus.SENT, service.requestLink(user).status());
    }

    @Test
    @DisplayName("envoi admin : sans temporisation")
    void adminBypass() {
        for (int i = 0; i < 8; i++) {
            assertEquals(LinkSendStatus.SENT, service.sendLink(user));
        }
    }

    @Test
    @DisplayName("échec SMTP : non compté, lien précédent conservé, courte pause pour le user")
    void failureNotCounted() {
        service.sendLink(user);
        String previous = lastToken();
        now = now.plus(Duration.ofMinutes(5));
        doThrow(mock(MailTransportException.class)).when(gateway).send(anyString(), anyString(), anyString(), isNull(), isNull());
        assertEquals(LinkSendStatus.FAILED, service.requestLink(user).status());
        assertEquals(1, tokens.count());
        assertTrue(service.isUsable(previous));
        assertEquals(now.plus(EmailVerificationService.FAILURE_COOLDOWN), service.nextSendAt(user));
        now = now.plus(EmailVerificationService.FAILURE_COOLDOWN);
        assertNull(service.nextSendAt(user));
    }

    @Test
    @DisplayName("redirection active : le lien part à la boîte de test ; relais absent : rien n'est émis")
    void redirectAndUnavailable() {
        when(redirect.activeAddress()).thenReturn(Optional.of("test@mail.fr"));
        service.sendLink(user);
        verify(gateway).send(eq("test@mail.fr"), any(), any(), isNull(), isNull());
        when(gateway.available()).thenReturn(false);
        assertEquals(LinkSendStatus.SMTP_UNAVAILABLE, service.sendLink(user));
        assertEquals(1, tokens.count());
    }
}
