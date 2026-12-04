package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.security.jwt.JwtUtils;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.security.service.impl.UserDetailsImpl;
import fr.ses10doigts.tradeIO5.service.user.password.PasswordResetService;
import fr.ses10doigts.tradeIO5.service.user.password.PasswordService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/** Mot de passe de l'utilisateur connecté : changement (mot de passe actuel exigé) et envoi d'un lien de réinitialisation à son adresse. */
@RestController
@RequestMapping("/api/user/password")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class UserPasswordController {

    public record Change(String currentPassword, String newPassword, String confirmation) {
        @Override
        public String toString() {
            return "Change[***]";
        }
    }

    private final PasswordService passwords;
    private final PasswordResetService reset;
    private final IAuthenticationFacade authenticationFacade;
    private final JwtUtils jwtUtils;

    /** Les autres sessions sont invalidées ; celle-ci reçoit un nouveau cookie. 400 : mot de passe actuel faux ou nouveau refusé. */
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(@RequestBody Change body, HttpServletResponse response) {
        User user;
        try {
            user = passwords.change(authenticationFacade.getConnectedUser().getId(), body.currentPassword(), body.newPassword(), body.confirmation());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        response.addCookie(jwtUtils.generateJwtCookie(UserDetailsImpl.build(user)));
    }

    /** Mot de passe actuel oublié : lien envoyé à l'adresse du compte (409 indisponible ou adresse inutilisable, 429 temporisation, 502 envoi). */
    @PostMapping("/reset-link")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetLink() {
        User user = authenticationFacade.getConnectedUser();
        if (!reset.isEligible(user)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Aucune adresse e-mail utilisable : prévenez l'administrateur");
        }
        switch (reset.requestLink(user)) {
            case SENT -> {
            }
            case RATE_LIMITED -> throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Trop d'envois : patientez avant de redemander un lien");
            case FAILED -> throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Erreur technique à l'envoi : réessayez plus tard");
            case SMTP_UNAVAILABLE, APP_URL_MISSING -> throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Envoi d'e-mails indisponible : prévenez l'administrateur");
        }
    }

    /** Corps {@code {error}} : le motif doit atteindre l'écran. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> refused(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", e.getReason() == null ? "Requête refusée" : e.getReason()));
    }
}
