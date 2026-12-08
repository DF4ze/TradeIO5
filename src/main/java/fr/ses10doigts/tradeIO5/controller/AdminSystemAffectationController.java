package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ExpertPreset;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.AffectationRuleException;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.SystemAffectationService;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.SystemAffectationService.Entry;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Affectations Système par actif (onglet admin « Affectations »), réservé ROLE_ADMIN : nom, Trend, Rainbow Up et Rainbow Down (presets SYSTEM),
 * propagés en place à tous les utilisateurs. Source unique : {@link SystemAffectationService}.
 */
@RestController
@RequestMapping("/api/admin/system-affectations")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminSystemAffectationController {

    private final SystemAffectationService service;
    private final IAuthenticationFacade authenticationFacade;

    /** {@code regime} : tag UP / DOWN d'un preset Rainbow (nul pour un Trend ou un preset non tagué). */
    public record PresetDto(Long id, String name, String baseRole, String regime) {
        static PresetDto of(ExpertPreset p) {
            return p == null ? null : new PresetDto(p.getId(), p.getName(), p.getBaseRole() == null ? null : p.getBaseRole().name(),
                    p instanceof fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowPreset r && r.getRegime() != null ? r.getRegime().name() : null);
        }
    }

    /** {@code defined} faux = trio des presets de base (aucune définition admin) ; {@code users} / {@code activeLinks} = impact d'une modification. */
    public record SystemAffectationDto(String asset, String name, PresetDto trend, PresetDto rainbowUp, PresetDto rainbowDown, boolean defined,
                                       int users, int activeLinks, String updatedBy, Instant updatedAt, List<PresetDto> trendPresets,
                                       List<PresetDto> rainbowPresets) {
    }

    public record SystemAffectationRequest(String name, Long trendPresetId, Long rainbowUpId, Long rainbowDownId) {
    }

    @GetMapping
    public List<SystemAffectationDto> list() {
        return service.list().stream().map(this::dto).toList();
    }

    @PutMapping("/{asset}")
    public SystemAffectationDto put(@PathVariable String asset, @RequestBody SystemAffectationRequest request) {
        String symbol = asset.trim().toUpperCase(Locale.ROOT);
        return dto(service.update(symbol, request.name(), request.trendPresetId(), request.rainbowUpId(), request.rainbowDownId(),
                authenticationFacade.getConnectedUser().getUsername()));
    }

    private SystemAffectationDto dto(Entry e) {
        SystemAffectationService.Candidates c = service.candidates(e.asset());
        return new SystemAffectationDto(e.asset(), e.name(), PresetDto.of(e.trend()), PresetDto.of(e.up()), PresetDto.of(e.down()), e.defined(),
                e.users(), e.activeLinks(), e.updatedBy(), e.updatedAt(), c.trends().stream().map(PresetDto::of).toList(),
                c.rainbows().stream().map(PresetDto::of).toList());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<RainbowLiveControllerAdvice.ErrorResponse> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new RainbowLiveControllerAdvice.ErrorResponse(e.getMessage()));
    }

    @ExceptionHandler(AffectationRuleException.class)
    public ResponseEntity<RainbowLiveControllerAdvice.ErrorResponse> conflict(AffectationRuleException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new RainbowLiveControllerAdvice.ErrorResponse(e.getMessage()));
    }
}
