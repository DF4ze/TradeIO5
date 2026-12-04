package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.notification.NotificationCatalog;
import fr.ses10doigts.tradeIO5.service.notification.NotificationPreferenceService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * Désinscription par événement depuis un lien de mail, sans connexion : décoche la case E-mail de la matrice. Lien sans état : signature HMAC-SHA256
 * de {@code userId:CODE} (code de {@link NotificationCatalog}) avec {@code tradeio.mail.unsubscribe-secret} (secret gitignoré), donc sans table ni
 * expiration. Secret ou URL d'app absents ⇒ pas de lien dans les mails (le user se désinscrit dans Réglages).
 */
@Service
public class MailUnsubscribeService {

    public static final String PATH = "/api/auth/mail/unsubscribe";

    /** Cible vérifiée d'un lien. */
    public record Target(User user, NotificationCatalog event) {
    }

    private final UserRepository users;
    private final NotificationPreferenceService preferences;
    private final MailGateway gateway;
    private final String secret;

    public MailUnsubscribeService(UserRepository users, NotificationPreferenceService preferences, MailGateway gateway,
                                  @Value("${tradeio.mail.unsubscribe-secret:}") String secret) {
        this.users = users;
        this.preferences = preferences;
        this.gateway = gateway;
        this.secret = secret == null ? "" : secret;
    }

    /** Lien de désinscription de l'événement pour ce user ; vide si secret ou URL d'app non configurés. */
    public Optional<String> url(User user, NotificationCatalog event) {
        if (secret.isBlank() || gateway.appUrl().isEmpty() || user.getId() == null) {
            return Optional.empty();
        }
        return Optional.of(gateway.appUrl() + PATH + "?u=" + user.getId() + "&t=" + event.name() + "&s=" + sign(user.getId(), event.name()));
    }

    /**
     * Vérifie un lien (signature en temps constant, sur le code tel que reçu : les liens d'anciens noms restent valides) ; vide si invalide, si
     * l'utilisateur est inconnu ou si l'événement ne lui est pas proposé par e-mail.
     */
    @Transactional(readOnly = true)
    public Optional<Target> verify(Long userId, String code, String signature) {
        if (secret.isBlank() || userId == null || code == null || signature == null) {
            return Optional.empty();
        }
        Optional<NotificationCatalog> event = NotificationCatalog.parse(code)
                .filter(e -> e.applicable().contains(PreferenceChannel.MAIL));
        if (event.isEmpty()
                || !MessageDigest.isEqual(sign(userId, code).getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        return users.findById(userId).filter(u -> NotificationPreferenceService.offered(u, event.get())).map(u -> new Target(u, event.get()));
    }

    /** Décoche la case E-mail de l'événement pour le user ciblé. @return la cible, vide si le lien est invalide */
    @Transactional
    public Optional<Target> unsubscribe(Long userId, String code, String signature) {
        Optional<Target> target = verify(userId, code, signature);
        target.ifPresent(t -> preferences.update(t.user(),
                List.of(new NotificationPreferenceService.Change(t.event().name(), PreferenceChannel.MAIL, false))));
        return target;
    }

    String sign(Long userId, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal((userId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC indisponible", e);
        }
    }
}
