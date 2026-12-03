package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;

/**
 * Désinscription par type depuis un lien de mail, sans connexion. Lien sans état : signature HMAC-SHA256 de {@code userId:TYPE} avec
 * {@code tradeio.mail.unsubscribe-secret} (secret gitignoré), donc sans table ni expiration. Secret ou URL d'app absents ⇒ pas de lien dans les mails
 * (le user se désinscrit dans Réglages).
 */
@Service
public class MailUnsubscribeService {

    public static final String PATH = "/api/auth/mail/unsubscribe";

    /** Cible vérifiée d'un lien. */
    public record Target(User user, NotificationType type) {
    }

    private final UserRepository users;
    private final MailPreferencesService preferences;
    private final MailGateway gateway;
    private final String secret;

    public MailUnsubscribeService(UserRepository users, MailPreferencesService preferences, MailGateway gateway,
                                  @Value("${tradeio.mail.unsubscribe-secret:}") String secret) {
        this.users = users;
        this.preferences = preferences;
        this.gateway = gateway;
        this.secret = secret == null ? "" : secret;
    }

    /** Lien de désinscription du type pour ce user ; vide si secret ou URL d'app non configurés. */
    public Optional<String> url(User user, NotificationType type) {
        if (secret.isBlank() || gateway.appUrl().isEmpty() || user.getId() == null) {
            return Optional.empty();
        }
        return Optional.of(gateway.appUrl() + PATH + "?u=" + user.getId() + "&t=" + type.name() + "&s=" + sign(user.getId(), type));
    }

    /** Vérifie un lien (signature en temps constant) ; vide si invalide, si l'utilisateur est inconnu ou le type non choisissable par lui. */
    public Optional<Target> verify(Long userId, String type, String signature) {
        if (secret.isBlank() || userId == null || type == null || signature == null) {
            return Optional.empty();
        }
        NotificationType parsed;
        try {
            parsed = NotificationType.valueOf(type);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        byte[] expected = sign(userId, parsed).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        return users.findById(userId).filter(u -> parsed == NotificationType.DAILY_RECAP || MailPreferencesService.choosable(u).contains(parsed)).map(u -> new Target(u, parsed));
    }

    /** Retire le type des envois par mail du user ciblé. @return la cible, vide si le lien est invalide */
    public Optional<Target> unsubscribe(Long userId, String type, String signature) {
        Optional<Target> target = verify(userId, type, signature);
        target.ifPresent(t -> preferences.unsubscribe(t.user(), t.type()));
        return target;
    }

    String sign(Long userId, NotificationType type) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal((userId + ":" + type.name()).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC indisponible", e);
        }
    }
}
