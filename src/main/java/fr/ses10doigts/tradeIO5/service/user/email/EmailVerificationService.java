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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vérification d'adresse par lien : jeton aléatoire à usage unique ({@link #TOKEN_TTL}), seul le SHA-256 est stocké, un seul actif par user.
 * Envoi admin / création ({@link #sendLink}) sans limite. Renvoi par le user ({@link #requestLink}) temporisé sur les liens émis en base (toutes
 * origines) : {@link #USER_DELAYS}, puis blocage jusqu'à repasser sous le quota sur {@link #WINDOW}. Un envoi en échec ne compte pas (jeton supprimé,
 * liens antérieurs conservés) mais impose {@link #FAILURE_COOLDOWN} au user (en mémoire). Envoi direct par {@link MailGateway}
 * (hors Notification / Delivery : un retry différé imposerait de conserver le jeton en clair). Le jeton n'est jamais journalisé.
 */
@Slf4j
@Service
public class EmailVerificationService {

    public static final String PATH = "/verify-email";
    public static final Duration TOKEN_TTL = Duration.ofHours(72);
    public static final Duration WINDOW = Duration.ofDays(1);
    /** Attente après le n-ième lien de la fenêtre ; au-delà, quota atteint ({@code taille + 1} liens). */
    public static final List<Duration> USER_DELAYS = List.of(Duration.ofMinutes(5), Duration.ofMinutes(30));
    public static final Duration FAILURE_COOLDOWN = Duration.ofMinutes(1);

    /** Issue d'un renvoi demandé par le user ; {@code nextSendAt} nul = renvoi possible immédiatement. */
    public record UserSend(LinkSendStatus status, Instant nextSendAt) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmailVerificationTokenRepository tokens;
    private final UserRepository users;
    private final EmailPolicy policy;
    private final MailGateway gateway;
    private final MailRedirectService redirect;
    private final DomainClock clock;
    private final TransactionTemplate tx;
    private final Map<Long, Instant> failedUntil = new ConcurrentHashMap<>();
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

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

    /** Renvoi demandé par le user lui-même : {@link #sendLink} sous temporisation. */
    public UserSend requestLink(User user) {
        if (!inFlight.add(user.getId())) {
            return new UserSend(LinkSendStatus.RATE_LIMITED, clock.now().plus(FAILURE_COOLDOWN));
        }
        try {
            Instant next = nextSendAt(user);
            if (next != null) {
                return new UserSend(LinkSendStatus.RATE_LIMITED, next);
            }
            LinkSendStatus status = sendLink(user);
            if (status == LinkSendStatus.FAILED) {
                failedUntil.put(user.getId(), clock.now().plus(FAILURE_COOLDOWN));
            }
            return new UserSend(status, nextSendAt(user));
        } finally {
            inFlight.remove(user.getId());
        }
    }

    /** Instant à partir duquel le user peut redemander un lien ; nul = maintenant. */
    public Instant nextSendAt(User user) {
        Instant now = clock.now();
        List<EmailVerificationToken> recent = tx.execute(s -> tokens.findByUserAndCreatedAtAfterOrderByCreatedAtDesc(user, now.minus(WINDOW)));
        Instant next = null;
        if (recent.size() > USER_DELAYS.size()) {
            next = recent.get(USER_DELAYS.size()).getCreatedAt().plus(WINDOW);
        } else if (!recent.isEmpty()) {
            next = recent.getFirst().getCreatedAt().plus(USER_DELAYS.get(recent.size() - 1));
        }
        Instant failure = failedUntil.get(user.getId());
        if (failure != null && (next == null || failure.isAfter(next))) {
            next = failure;
        }
        return next != null && next.isAfter(now) ? next : null;
    }

    /** Émet un nouveau lien et l'envoie à l'adresse du user, sans limite de débit ; les précédents sont révoqués si l'envoi réussit. */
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
        String token = newToken();
        EmailVerificationToken issued = tx.execute(s -> tokens.save(EmailVerificationToken.builder().user(user).email(user.getEmail())
                .tokenHash(hash(token)).createdAt(now).expiresAt(now.plus(TOKEN_TTL)).build()));
        String link = gateway.appUrl() + PATH + "?token=" + token;
        String text = "TradeIO — confirmez votre adresse e-mail.\n\n" + link + "\n\nCe lien est valable " + TOKEN_TTL.toHours()
                + " h et ne sert qu'une fois. L'application doit être accessible (tunnel ouvert) au moment du clic."
                + "\nSi vous n'êtes pas à l'origine de cette demande, ignorez ce message.";
        try {
            gateway.send(redirect.activeAddress().orElse(user.getEmail()), "[TradeIO] Confirmez votre adresse e-mail", text, null, null);
        } catch (MailTransportException e) {
            tx.executeWithoutResult(s -> tokens.deleteById(issued.getId()));
            log.warn("Lien de vérification non envoyé à l'utilisateur {} : {}", user.getId(), e.getReason());
            return LinkSendStatus.FAILED;
        }
        tx.executeWithoutResult(s -> tokens.revokeActiveBefore(user, issued.getId(), now));
        failedUntil.remove(user.getId());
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

    private static String newToken() {
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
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
