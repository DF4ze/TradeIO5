package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRecipientResolver;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailTransportException;
import fr.ses10doigts.tradeIO5.service.user.email.EmailState;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

/**
 * Canal Mail de l'utilisateur connecté : adresse et état de vérification (lecture seule) ; les événements envoyés se règlent dans la matrice des préférences. {@code available} faux ⇒ la carte est
 * réduite à l'adresse dans l'UI. Aucun identifiant SMTP dans les réponses.
 */
@RestController
@RequestMapping("/api/user/mail")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class UserMailController {

    private final MailGateway gateway;
    private final MailRecipientResolver recipients;
    private final IAuthenticationFacade authenticationFacade;
    private final Environment environment;

    /** {@code testEnabled} : bouton de test (profil dev seulement). */
    public record MailState(boolean available, String address, EmailState addressState, Instant verifiedAt, boolean testEnabled) {
    }

    @GetMapping
    public MailState get() {
        User user = authenticationFacade.getConnectedUser();
        return new MailState(gateway.available(), user.getEmail(), EmailState.of(user), user.getEmailVerifiedAt(), devProfile());
    }

    /** Dev seulement : envoie un mail de test à l'adresse effective du user (404 hors profil dev, 409 si SMTP ou adresse indisponible, 502 si refusé). */
    @PostMapping("/test")
    public void test() {
        if (!devProfile()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        User user = authenticationFacade.getConnectedUser();
        if (!gateway.available()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SMTP non configuré");
        }
        String to = recipients.recipient(user).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Adresse non vérifiée ou non distribuable"));
        try {
            gateway.send(to, "[TradeIO] e-mail de test", "TradeIO — e-mail de test. Si vous lisez ceci, l'envoi fonctionne.", null, null);
        } catch (MailTransportException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Envoi refusé : " + e.getReason());
        }
    }

    private boolean devProfile() {
        return environment.acceptsProfiles(Profiles.of("dev"));
    }
}
