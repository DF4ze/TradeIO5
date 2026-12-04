package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.user.email.EmailPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Destinataire des notifications : adresse autorisée <b>et</b> vérifiée seulement ; la redirection de test ne fait que réécrire ce destinataire. */
@Component
@RequiredArgsConstructor
public class MailRecipientResolver {

    private final EmailPolicy policy;
    private final MailRedirectService redirect;

    public Optional<String> recipient(User user) {
        String email = user.getEmail();
        if (email == null || email.isBlank() || !user.isEmailVerified() || policy.isBlocked(email)) {
            return Optional.empty();
        }
        return Optional.of(redirect.activeAddress().orElse(email.trim()));
    }
}
