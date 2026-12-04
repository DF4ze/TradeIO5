package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.notification.NotificationMatrixService;
import fr.ses10doigts.tradeIO5.service.notification.NotificationPreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Matrice événement × canal de l'utilisateur connecté (les lignes d'administration n'existent que pour un admin). */
@RestController
@RequestMapping("/api/user/notifications/preferences")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class UserNotificationPreferenceController {

    public record ChangesRequest(List<NotificationPreferenceService.Change> changes) {
    }

    private final NotificationPreferenceService preferences;
    private final NotificationMatrixService matrix;
    private final IAuthenticationFacade authenticationFacade;

    @GetMapping
    public NotificationMatrixService.Matrix get() {
        return matrix.view(authenticationFacade.getConnectedUser());
    }

    /** Modifie des cases ; 400 (rien écrit) si l'une n'est pas proposée à ce user. Une case verrouillée reste cochée. */
    @PutMapping
    public NotificationMatrixService.Matrix put(@RequestBody ChangesRequest request) {
        User user = authenticationFacade.getConnectedUser();
        try {
            preferences.update(user, request.changes());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return matrix.view(user);
    }

    @PostMapping("/reset")
    public NotificationMatrixService.Matrix reset() {
        User user = authenticationFacade.getConnectedUser();
        preferences.reset(user);
        return matrix.view(user);
    }
}
