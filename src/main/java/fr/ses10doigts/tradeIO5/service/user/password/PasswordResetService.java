package fr.ses10doigts.tradeIO5.service.user.password;

import fr.ses10doigts.tradeIO5.model.entity.user.PasswordResetToken;
import fr.ses10doigts.tradeIO5.repository.user.PasswordResetTokenRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRedirectService;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailTransportException;
import fr.ses10doigts.tradeIO5.service.user.LinkThrottle;
import fr.ses10doigts.tradeIO5.service.user.LinkTokens;
import fr.ses10doigts.tradeIO5.service.user.email.EmailPolicy;
import fr.ses10doigts.tradeIO5.service.user.email.LinkSendStatus;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Réinitialisation de mot de passe par lien : jeton haché à usage unique ({@link #TOKEN_TTL}), un seul actif par user, temporisé par
 * {@link LinkThrottle}. La demande publique ({@link #requestByEmail}) est traitée hors du thread HTTP : ni la réponse ni sa durée ne disent
 * si l'adresse existe. Envoi direct par {@link MailGateway} ; le jeton n'est jamais journalisé.
 */
@Slf4j
@Service
public class PasswordResetService {

    public static final String PATH = "/reset-password";
    public static final Duration TOKEN_TTL = Duration.ofHours(1);
    private static final int QUEUE_SIZE = 50;

    private final PasswordResetTokenRepository tokens;
    private final UserRepository users;
    private final PasswordService passwords;
    private final EmailPolicy policy;
    private final MailGateway gateway;
    private final MailRedirectService redirect;
    private final DomainClock clock;
    private final TransactionTemplate tx;
    private final Executor executor;

    @Autowired
    public PasswordResetService(PasswordResetTokenRepository tokens, UserRepository users, PasswordService passwords, EmailPolicy policy,
                                MailGateway gateway, MailRedirectService redirect, DomainClock clock, PlatformTransactionManager txManager) {
        this(tokens, users, passwords, policy, gateway, redirect, clock, txManager, newWorker());
    }

    PasswordResetService(PasswordResetTokenRepository tokens, UserRepository users, PasswordService passwords, EmailPolicy policy,
                         MailGateway gateway, MailRedirectService redirect, DomainClock clock, PlatformTransactionManager txManager,
                         Executor executor) {
        this.tokens = tokens;
        this.users = users;
        this.passwords = passwords;
        this.policy = policy;
        this.gateway = gateway;
        this.redirect = redirect;
        this.clock = clock;
        this.tx = new TransactionTemplate(txManager);
        this.executor = executor;
    }

    private static ExecutorService newWorker() {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(QUEUE_SIZE),
                Thread.ofPlatform().daemon().name("password-reset").factory(), new ThreadPoolExecutor.DiscardPolicy());
    }

    @PreDestroy
    void shutdown() {
        if (executor instanceof ExecutorService service) {
            service.shutdown();
        }
    }

    /** Le canal permet-il d'envoyer un lien ? (indépendant de toute adresse) */
    public boolean available() {
        return gateway.available() && !gateway.appUrl().isEmpty();
    }

    /** Demande publique : envoie un lien si un compte éligible porte cette adresse. Aucun retour. */
    public void requestByEmail(String rawEmail) {
        String email = EmailPolicy.normalize(rawEmail);
        if (email.isEmpty() || email.length() > EmailPolicy.MAX_LENGTH) {
            return;
        }
        executor.execute(() -> {
            try {
                users.findByEmailIgnoreCase(email).ifPresent(this::requestLink);
            } catch (RuntimeException e) {
                log.error("Demande de réinitialisation de mot de passe en échec : {}", e.getClass().getSimpleName());
            }
        });
    }

    /** Un lien peut-il être envoyé à ce compte ? Exclus : désactivé, compte technique System, adresse non distribuable. */
    public boolean isEligible(User user) {
        return user.isEnabled() && !User.SYSTEM_USERNAME.equals(user.getUsername()) && !policy.isBlocked(user.getEmail());
    }

    /** Émet et envoie un lien sous temporisation ; les précédents sont révoqués si l'envoi réussit. */
    public synchronized LinkSendStatus requestLink(User user) {
        if (!gateway.available()) {
            return LinkSendStatus.SMTP_UNAVAILABLE;
        }
        if (gateway.appUrl().isEmpty()) {
            return LinkSendStatus.APP_URL_MISSING;
        }
        if (!isEligible(user)) {
            return LinkSendStatus.FAILED;
        }
        Instant now = clock.now();
        List<Instant> issued = tx.execute(s -> tokens.findByUserAndCreatedAtAfterOrderByCreatedAtDesc(user, now.minus(LinkThrottle.WINDOW))
                .stream().map(PasswordResetToken::getCreatedAt).toList());
        if (LinkThrottle.nextSendAt(issued, now) != null) {
            return LinkSendStatus.RATE_LIMITED;
        }
        String token = LinkTokens.newToken();
        PasswordResetToken saved = tx.execute(s -> tokens.save(PasswordResetToken.builder().user(user).email(user.getEmail())
                .tokenHash(LinkTokens.hash(token)).createdAt(now).expiresAt(now.plus(TOKEN_TTL)).build()));
        String text = "TradeIO — réinitialisation du mot de passe du compte « " + user.getUsername() + " ».\n\n" + gateway.appUrl() + PATH
                + "?token=" + token + "\n\nCe lien est valable " + TOKEN_TTL.toMinutes()
                + " min et ne sert qu'une fois. L'application doit être accessible (tunnel ouvert) au moment du clic."
                + "\nSi vous n'êtes pas à l'origine de cette demande, ignorez ce message : votre mot de passe reste inchangé.";
        try {
            gateway.send(redirect.activeAddress().orElse(user.getEmail()), "[TradeIO] Réinitialisation de votre mot de passe", text, null, null);
        } catch (MailTransportException e) {
            tx.executeWithoutResult(s -> tokens.deleteById(saved.getId()));
            log.warn("Lien de réinitialisation non envoyé à l'utilisateur {} : {}", user.getId(), e.getReason());
            return LinkSendStatus.FAILED;
        }
        tx.executeWithoutResult(s -> tokens.revokeActiveBefore(user, saved.getId(), now));
        log.info("Lien de réinitialisation envoyé à l'utilisateur {}", user.getId());
        return LinkSendStatus.SENT;
    }

    /** Le lien est-il utilisable ? (sans le consommer) */
    public boolean isUsable(String token) {
        return Boolean.TRUE.equals(tx.execute(s -> find(token, clock.now()).isPresent()));
    }

    /**
     * Consomme le lien et pose le mot de passe ; l'adresse, prouvée par la réception, devient vérifiée.
     *
     * @return faux si le lien est inutilisable
     * @throws IllegalArgumentException mot de passe refusé (le lien reste utilisable)
     */
    public boolean reset(String token, String password, String confirmation) {
        if (!isUsable(token)) {
            return false;
        }
        PasswordPolicy.require(password, confirmation);
        return Boolean.TRUE.equals(tx.execute(s -> {
            Instant now = clock.now();
            Optional<PasswordResetToken> found = find(token, now);
            if (found.isEmpty() || tokens.markUsed(found.get().getId(), now) != 1) {
                return false;
            }
            User user = found.get().getUser();
            if (!user.isEmailVerified()) {
                user.setEmailVerified(true);
                user.setEmailVerifiedAt(now);
            }
            passwords.apply(user, password);
            return true;
        }));
    }

    /** Supprime les jetons trop anciens pour être valides ou compter dans la temporisation. */
    public int purge() {
        Integer n = tx.execute(s -> tokens.deleteCreatedBefore(clock.now().minus(LinkThrottle.WINDOW)));
        return n == null ? 0 : n;
    }

    private Optional<PasswordResetToken> find(String token, Instant now) {
        if (!LinkTokens.isPlausible(token)) {
            return Optional.empty();
        }
        return tokens.findByTokenHash(LinkTokens.hash(token.trim()))
                .filter(t -> t.getUsedAt() == null && t.getRevokedAt() == null && now.isBefore(t.getExpiresAt()))
                .filter(t -> t.getEmail().equalsIgnoreCase(t.getUser().getEmail()) && isEligible(t.getUser()));
    }
}
