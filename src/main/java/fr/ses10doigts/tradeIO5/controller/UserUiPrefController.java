package fr.ses10doigts.tradeIO5.controller;

import com.fasterxml.jackson.databind.JsonNode;
import fr.ses10doigts.tradeIO5.controller.RainbowLiveControllerAdvice.ErrorResponse;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.preferences.UserUiPrefService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Préférences d'affichage de l'utilisateur connecté, synchronisées entre ses appareils (disposition de l'accueil {@code home.layout}, astuce tactile lue {@code home.touchHint}).
 * {@code GET} : 404 tant que rien n'est enregistré (le front applique alors le modèle du mode d'affichage) ; {@code PUT} valide et normalise ;
 * {@code DELETE} revient au modèle. Valeur ou clé invalide : 400, rien n'est écrit.
 */
@RestController
@RequestMapping("/api/user/ui-prefs")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class UserUiPrefController {

    public record PutRequest(JsonNode value) {
    }

    public record PrefResponse(String key, JsonNode value) {
    }

    private final UserUiPrefService service;
    private final IAuthenticationFacade authenticationFacade;

    @GetMapping("/{key:.+}")
    public ResponseEntity<PrefResponse> get(@PathVariable String key) {
        return service.get(authenticationFacade.getConnectedUser(), key)
                .map(v -> ResponseEntity.ok(new PrefResponse(key, v)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{key:.+}")
    public PrefResponse put(@PathVariable String key, @RequestBody PutRequest request) {
        return new PrefResponse(key, service.put(authenticationFacade.getConnectedUser(), key, request.value()));
    }

    @DeleteMapping("/{key:.+}")
    public ResponseEntity<Void> delete(@PathVariable String key) {
        service.delete(authenticationFacade.getConnectedUser(), key);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(e.getMessage()));
    }
}
