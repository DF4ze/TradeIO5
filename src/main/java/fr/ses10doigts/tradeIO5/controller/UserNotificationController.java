package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.model.dto.NotificationDtos.NotificationPageDto;
import fr.ses10doigts.tradeIO5.model.dto.NotificationDtos.UnreadCountDto;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.notification.NotificationService;
import fr.ses10doigts.tradeIO5.service.notification.NotificationSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** Canal On App : notifications de l'utilisateur connecté (flux admin en plus pour un admin). */
@RestController
@RequestMapping("/api/user/notifications")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class UserNotificationController {

    private final NotificationService service;
    private final NotificationSettingsService settings;
    private final IAuthenticationFacade authenticationFacade;

    @GetMapping
    public NotificationPageDto list(@RequestParam(defaultValue = "false") boolean unread, @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return service.list(authenticationFacade.getConnectedUser(), unread, page, size);
    }

    @GetMapping("/unread-count")
    public UnreadCountDto unreadCount() {
        return service.unreadCount(authenticationFacade.getConnectedUser());
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Void> read(@PathVariable Long id) {
        service.markRead(authenticationFacade.getConnectedUser(), id);
        return ResponseEntity.noContent().build();
    }

    /** Récap quotidien et heures calmes du user (minutes depuis minuit, dans son fuseau) ; {@code quietStartMin} / {@code quietEndMin} nuls = pas d'heures calmes. */
    @GetMapping("/settings")
    public NotificationSettingsService.Settings settings() {
        return settings.get(authenticationFacade.getConnectedUser());
    }

    /** Fuseaux proposés pour {@code timeZone}. */
    @GetMapping("/settings/time-zones")
    public List<String> timeZones() {
        return NotificationSettingsService.timeZones();
    }

    /** Remplace ces réglages ; 400 si une heure est invalide (hors 0-1439, ou heure du récap hors pas de 15 min) ou le fuseau inconnu. */
    @PutMapping("/settings")
    public NotificationSettingsService.Settings updateSettings(@RequestBody NotificationSettingsService.Settings request) {
        try {
            return settings.update(authenticationFacade.getConnectedUser(), request);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PostMapping("/read-all")
    public Map<String, Integer> readAll() {
        return Map.of("updated", service.markAllRead(authenticationFacade.getConnectedUser()));
    }
}
