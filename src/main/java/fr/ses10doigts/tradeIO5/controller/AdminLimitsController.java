package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.configuration.initializer.ExecutionControlInitializer;
import fr.ses10doigts.tradeIO5.model.entity.execution.ExecutionControl;
import fr.ses10doigts.tradeIO5.service.admin.AdminLimitsService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService.Limits;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import lombok.RequiredArgsConstructor;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import org.springframework.http.ResponseEntity;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import org.springframework.security.access.prepost.PreAuthorize;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import org.springframework.web.bind.annotation.ExceptionHandler;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import org.springframework.web.bind.annotation.GetMapping;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import org.springframework.web.bind.annotation.PutMapping;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import org.springframework.web.bind.annotation.RequestBody;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import org.springframework.web.bind.annotation.RequestMapping;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Plafonds de dépense et seuils Fee Test, réservé ROLE_ADMIN. Le {@code GET} renvoie, par paramètre, la valeur, le défaut codé et
 * la borne haute ; le {@code PUT} remplace le jeu complet (validé) et écrit une ligne {@code LIMITS} au journal.
 */
@RestController
@RequestMapping("/api/admin/limits")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminLimitsController {

    private final ExecutionControlService controlService;
    private final AdminLimitsService adminService;
    private final IAuthenticationFacade authenticationFacade;
    private final BuyPotentialService potentials;

    /** Liens réels pouvant dépasser 80 % du plafond, et valeur proposée (nulle si aucun). Lecture seule : l'application passe par le PUT. */
    public record ProposalDto(BigDecimal currentCapUsd, BigDecimal proposedCapUsd, List<Potential> lines) {
    }

    /** Un paramètre : valeur courante, défaut codé et borne haute (la borne basse est toujours exclusive de 0, hors Fee Test). */
    public record ParameterDto(BigDecimal value, BigDecimal defaultValue, BigDecimal max) {
    }

    public record LimitsDto(Map<String, ParameterDto> parameters, Instant updatedAt, String updatedBy) {
        static LimitsDto of(ExecutionControl c) {
            Limits l = Limits.of(c);
            Map<String, ParameterDto> p = new LinkedHashMap<>();
            p.put("absoluteMaxOrderUsd", new ParameterDto(l.absoluteMaxOrderUsd(), ExecutionControlInitializer.DEFAULT_ABSOLUTE_MAX_ORDER_USD,
                    ExecutionControlService.MAX_ABSOLUTE_USD));
            p.put("feeWarnPct", new ParameterDto(l.feeWarnPct(), ExecutionControlInitializer.DEFAULT_FEE_TEST_WARN_PCT,
                    ExecutionControlService.MAX_FEE_PCT));
            p.put("feeRedPct", new ParameterDto(l.feeRedPct(), ExecutionControlInitializer.DEFAULT_FEE_TEST_RED_PCT,
                    ExecutionControlService.MAX_FEE_PCT));
            return new LimitsDto(p, c.getUpdatedAt(), c.getUpdatedBy());
        }
    }

    @GetMapping
    public LimitsDto get() {
        return LimitsDto.of(controlService.current());
    }

    @GetMapping("/proposal")
    public ProposalDto proposal() {
        BigDecimal cap = ExecutionControlService.absoluteMaxOrderUsd(controlService.current());
        BigDecimal warnFrom = cap.multiply(BuyPotentialService.WARN_RATIO);
        List<Potential> lines = potentials.all().stream().filter(p -> p.maxUsd().compareTo(warnFrom) > 0).toList();
        return new ProposalDto(cap, lines.isEmpty() ? null : BuyPotentialService.proposedCap(lines.getFirst().maxUsd()), lines);
    }

    @PutMapping
    public LimitsDto put(@RequestBody Limits request) {
        return LimitsDto.of(adminService.update(request, authenticationFacade.getConnectedUser().getUsername()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<RainbowLiveControllerAdvice.ErrorResponse> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new RainbowLiveControllerAdvice.ErrorResponse(e.getMessage()));
    }
}
