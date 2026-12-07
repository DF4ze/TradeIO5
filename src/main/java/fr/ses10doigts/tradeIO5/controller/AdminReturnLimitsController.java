package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.admin.AdminLimitsService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService.ReturnLimits;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Interrupteur du retour dans la bande et plafonds dédiés (par ordre, par jour), réservé ROLE_ADMIN. Le {@code PUT} remplace le trio
 * (validé : jour ≥ ordre) et écrit une ligne {@code LIMITS} au journal.
 */
@RestController
@RequestMapping("/api/admin/return-limits")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminReturnLimitsController {

    private final ExecutionControlService controlService;
    private final AdminLimitsService adminService;
    private final IAuthenticationFacade authenticationFacade;

    @GetMapping
    public ReturnLimits get() {
        return ReturnLimits.of(controlService.current());
    }

    @PutMapping
    public ReturnLimits put(@RequestBody ReturnLimits request) {
        return ReturnLimits.of(adminService.updateReturn(request, authenticationFacade.getConnectedUser().getUsername()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<RainbowLiveControllerAdvice.ErrorResponse> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new RainbowLiveControllerAdvice.ErrorResponse(e.getMessage()));
    }
}
