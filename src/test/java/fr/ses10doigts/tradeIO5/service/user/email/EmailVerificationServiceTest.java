package fr.ses10doigts.tradeIO5.service.user.email;

import fr.ses10doigts.tradeIO5.model.entity.user.EmailVerificationToken;
import fr.ses10doigts.tradeIO5.repository.user.EmailVerificationTokenRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRedirectService;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DataJpaTest
@DisplayName("EmailVerificationService : jeton haché à usage unique, expiration, révocation, limitation de débit")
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
        assertEquals(EmailVerificationService.hash(token), stored.getTokenHash());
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
    @DisplayName("1 envoi par minute, 5 par 24 h")
    void rateLimit() {
        assertEquals(LinkSendStatus.SENT, service.sendLink(user));
        assertEquals(LinkSendStatus.RATE_LIMITED, service.sendLink(user));
        for (int i = 1; i < EmailVerificationService.MAX_PER_DAY; i++) {
            now = now.plus(Duration.ofMinutes(2));
            assertEquals(LinkSendStatus.SENT, service.sendLink(user));
        }
        now = now.plus(Duration.ofMinutes(2));
        assertEquals(LinkSendStatus.RATE_LIMITED, service.sendLink(user));
        now = now.plus(Duration.ofDays(1));
        assertEquals(LinkSendStatus.SENT, service.sendLink(user));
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
