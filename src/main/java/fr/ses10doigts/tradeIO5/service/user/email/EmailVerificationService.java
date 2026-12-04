package fr.ses10doigts.tradeIO5.service.user.email;

import fr.ses10doigts.tradeIO5.model.entity.user.EmailVerificationToken;
import fr.ses10doigts.tradeIO5.repository.user.EmailVerificationTokenRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRedirectService;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailTransportException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Vérification d'adresse par lien : jeton aléatoire à usage unique ({@link #TOKEN_TTL}), seul le SHA-256 est stocké, un seul actif par user.
 * Limitation de débit en base : {@link #MIN_INTERVAL} entre deux envois, {@link #MAX_PER_DAY} par 24 h. Envoi direct par {@link MailGateway}
 * (hors Notification / Delivery : un retry différé imposerait de conserver le jeton en clair). Le jeton n'est jamais journalisé.
 */
@Slf4j
@Service
public class EmailVerificationService {

    public static final String PATH = "/verify-email";
    public static final Duration TOKEN_TTL = Duration.ofHours(72);
    public static final Duration MIN_INTERVAL = Duration.ofSeconds(60);
    public static final int MAX_PER_DAY = 5;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmailVerificationTokenRepository tokens;
    private final UserRepository users;
    private final EmailPolicy policy;
    private final MailGateway gateway;
    private final MailRedirectService redirect;
    private final DomainClock clock;
    private final TransactionTemplate tx;

    public EmailVerificationService(EmailVerificationTokenRepository tokens, UserRepository users, EmailPolicy policy, MailGateway gateway,
                                    MailRedirectService redirect, DomainClock clock, PlatformTransactionManager txManager) {
        this.tokens = tokens;
        this.users = users;
        this.policy = policy;
        this.gateway = gateway;
        this.redirect = redirect;
        this.clock = clock;
        this.tx = new TransactionTemplate(txManager);
    }

    /** Pose une nouvelle adresse (déjà validée) : non vérifiée, liens antérieurs révoqués. N'envoie rien. */
    public void assign(User user, String email) {
        tx.executeWithoutResult(s -> {
            user.setEmail(email);
            user.setEmailVerified(false);
            user.setEmailVerifiedAt(null);
            users.save(user);
            tokens.revokeActive(user, clock.now());
        });
    }

    /** Émet un nouveau lien (les précédents sont révoqués) et l'envoie à l'adresse du user. */
    public LinkSendStatus sendLink(User user) {
        if (!gateway.available()) {
            return LinkSendStatus.SMTP_UNAVAILABLE;
        }
        if (gateway.appUrl().isEmpty()) {
            return LinkSendStatus.APP_URL_MISSING;
        }
        if (policy.isBlocked(user.getEmail())) {
            return LinkSendStatus.FAILED;
        }
        Instant now = clock.now();
        String token = tx.execute(s -> issue(user, now));
        if (token == null) {
            return LinkSendStatus.RATE_LIMITED;
        }
        String link = gateway.appUrl() + PATH + "?token=" + token;
        String text = "TradeIO — confirmez votre adresse e-mail.\n\n" + link + "\n\nCe lien est valable " + TOKEN_TTL.toHours()
                + " h et ne sert qu'une fois. L'application doit être accessible (tunnel ouvert) au moment du clic."
                + "\nSi vous n'êtes pas à l'origine de cette demande, ignorez ce message.";
        try {
            gateway.send(redirect.activeAddress().orElse(user.getEmail()), "[TradeIO] Confirmez votre adresse e-mail", text, null, null);
        } catch (MailTransportException e) {
            log.warn("Lien de vérification non envoyé à l'utilisateur {} : {}", user.getId(), e.getReason());
            return LinkSendStatus.FAILED;
        }
        log.info("Lien de vérification envoyé à l'utilisateur {}", user.getId());
        return LinkSendStatus.SENT;
    }

    /** Le lien est-il utilisable ? (sans le consommer) */
    public boolean isUsable(String token) {
        return Boolean.TRUE.equals(tx.execute(s -> find(token, clock.now()).isPresent()));
    }

    /** Consomme le lien et marque l'adresse vérifiée. Faux si inconnu, expiré, utilisé, révoqué ou adresse changée depuis. */
    public boolean confirm(String token) {
        return Boolean.TRUE.equals(tx.execute(s -> {
            Instant now = clock.now();
            Optional<EmailVerificationToken> found = find(token, now);
            if (found.isEmpty() || tokens.markUsed(found.get().getId(), now) != 1) {
                return false;
            }
            User user = found.get().getUser();
            user.setEmailVerified(true);
            user.setEmailVerifiedAt(now);
            users.save(user);
            log.info("Adresse e-mail vérifiée pour l'utilisateur {}", user.getId());
            return true;
        }));
    }

    /** Supprime les jetons trop anciens pour être valides ou compter dans la limitation de débit. */
    public int purge() {
        Integer n = tx.execute(s -> tokens.deleteCreatedBefore(clock.now().minus(TOKEN_TTL)));
        return n == null ? 0 : n;
    }

    private String issue(User user, Instant now) {
        List<EmailVerificationToken> recent = tokens.findByUserAndCreatedAtAfterOrderByCreatedAtDesc(user, now.minus(Duration.ofDays(1)));
        if (recent.size() >= MAX_PER_DAY || (!recent.isEmpty() && recent.getFirst().getCreatedAt().plus(MIN_INTERVAL).isAfter(now))) {
            return null;
        }
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        tokens.revokeActive(user, now);
        tokens.save(EmailVerificationToken.builder().user(user).email(user.getEmail()).tokenHash(hash(token)).createdAt(now)
                .expiresAt(now.plus(TOKEN_TTL)).build());
        return token;
    }

    private Optional<EmailVerificationToken> find(String token, Instant now) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return tokens.findByTokenHash(hash(token.trim()))
                .filter(t -> t.getUsedAt() == null && t.getRevokedAt() == null && now.isBefore(t.getExpiresAt()))
                .filter(t -> t.getEmail().equalsIgnoreCase(t.getUser().getEmail()));
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
