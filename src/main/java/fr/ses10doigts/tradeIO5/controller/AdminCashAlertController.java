package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.notification.CashAlertSettingService;
import fr.ses10doigts.tradeIO5.service.notification.CashAlertSettingService.Tiers;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Paliers (jours d'autonomie) de l'alerte cash bas, réservé ROLE_ADMIN. */
@RestController
@RequestMapping("/api/admin/cash-alert")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminCashAlertController {

    private final CashAlertSettingService service;
    private final IAuthenticationFacade authenticationFacade;

    @GetMapping
    public Tiers get() {
        return service.tiers();
    }

    @PutMapping
    public Tiers put(@RequestBody Tiers request) {
        return service.update(request, authenticationFacade.getConnectedUser().getUsername());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<RainbowLiveControllerAdvice.ErrorResponse> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new RainbowLiveControllerAdvice.ErrorResponse(e.getMessage()));
    }
}
