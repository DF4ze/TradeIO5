package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.model.dto.dca.bench.PathQuoteDto;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BindingExecutionMode;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveBindingDtos.BindingDto;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveBindingDtos.CheckDto;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveBindingDtos.CheckedBindingDto;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.BindingPathQuoteService;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.RainbowLiveBindingService;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.RainbowLiveBindingService.CreateRequest;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.RainbowLiveBindingService.UpdateRequest;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * Bindings du bench grandeur nature (preset live + wallet réel par actif) de l'utilisateur connecté. Scopé à
 * l'utilisateur : binding, preset ou wallet d'un autre utilisateur ou inexistant ⇒ 404. Erreurs mappées par
 * {@link RainbowLiveControllerAdvice}. Lecture seule côté exchange, aucun ordre.
 */
@Slf4j
@RestController
@RequestMapping("/api/rainbow-live/bindings")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class RainbowLiveBindingController {

    private final RainbowLiveBindingService bindingService;
    private final fr.ses10doigts.tradeIO5.service.dca.atr.binding.LinkStateService linkStates;
    private final BindingPathQuoteService pathQuoteService;
    private final IAuthenticationFacade authenticationFacade;

    @GetMapping
    public List<BindingDto> list() {
        return bindingService.list(authenticationFacade.getConnectedUser()).stream().map(this::dto).toList();
    }

    @GetMapping("/{id}")
    public BindingDto get(@PathVariable Long id) {
        return dto(bindingService.get(authenticationFacade.getConnectedUser(), id));
    }

    @PostMapping
    public ResponseEntity<CheckedBindingDto> create(@RequestBody CreateRequest request) {
        User user = authenticationFacade.getConnectedUser();
        RainbowLiveBindingService.Checked created = bindingService.create(user, request);
        RainbowLiveBinding binding = created.binding();
        if (request.baseAmount() != null && request.baseAmount() > 0) { // Fee Test à la création (au mieux : un échec n'annule pas le lien)
            try {
                BigDecimal amount = BigDecimal.valueOf(request.baseAmount());
                binding = bindingService.recordFeeTest(user, binding.getId(), pathQuoteService.quote(user, binding.getId(), amount).quote(), amount);
            } catch (RuntimeException e) {
                log.warn("Fee Test à la création indisponible binding={} : {}", binding.getId(), e.toString());
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(checkedDto(new RainbowLiveBindingService.Checked(binding, created.check())));
    }

    @PutMapping("/{id}")
    public CheckedBindingDto update(@PathVariable Long id, @RequestBody UpdateRequest request) {
        return checkedDto(bindingService.update(authenticationFacade.getConnectedUser(), id, request));
    }

    /** Corps du PUT : {@code mode} prime ; sans mode, {@code enabled} vrai = ACTIVE, faux ou absent = DISABLED. */
    public record ExecutionRequest(Boolean enabled, BindingExecutionMode mode) {
        public ExecutionRequest(boolean enabled) {
            this(enabled, null);
        }

        BindingExecutionMode resolved() {
            return mode != null ? mode : Boolean.TRUE.equals(enabled) ? BindingExecutionMode.ACTIVE : BindingExecutionMode.DISABLED;
        }
    }

    /** Mode d'exécution du binding (défaut désactivé) : désactivé, simulation ou actif. */
    @PutMapping("/{id}/execution")
    public BindingDto setExecution(@PathVariable Long id, @RequestBody ExecutionRequest request) {
        return dto(bindingService.setExecutionMode(authenticationFacade.getConnectedUser(), id, request.resolved()));
    }

    /** Confirmation du 1ᵉʳ ordre réel (après armement admin). */
    @PostMapping("/{id}/confirm-first-live")
    public BindingDto confirmFirstLive(@PathVariable Long id) {
        return dto(bindingService.confirmFirstLive(authenticationFacade.getConnectedUser(), id));
    }

    /** Remet à zéro le carry (achats reportés) d'un lien : ignoré dès le prochain plan d'ordres. */
    @PostMapping("/{id}/reset-carry")
    public BindingDto resetCarry(@PathVariable Long id) {
        return dto(bindingService.resetCarry(authenticationFacade.getConnectedUser(), id));
    }

    /** Remet à zéro le carry de tous les liens de l'utilisateur. */
    @PostMapping("/reset-carry")
    public java.util.Map<String, Integer> resetCarryAll() {
        return java.util.Map.of("reset", bindingService.resetCarryAll(authenticationFacade.getConnectedUser()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        bindingService.delete(authenticationFacade.getConnectedUser(), id);
        return ResponseEntity.noContent().build();
    }

    /** Revérifie la disponibilité (appelle l'exchange en lecture seule). */
    @GetMapping("/{id}/check")
    public CheckDto check(@PathVariable Long id) {
        return CheckDto.of(bindingService.check(authenticationFacade.getConnectedUser(), id));
    }

    /**
     * Devis à la demande du chemin d'achat (frais réels du compte, carnet public, Fee Test) pour {@code amount} USD.
     * Lecture seule : un seul calcul, aucun ordre, aucune écriture.
     */
    /**
     * Recalcule le Fee Test du lien pour {@code amount} USD (montant de base du lien si absent) et le mémorise sur le lien
     * (route, coût %, niveau, montant, date). Appelle l'exchange en lecture seule ; aucun ordre.
     */
    @PostMapping("/{id}/fee-test")
    public BindingDto feeTest(@PathVariable Long id, @RequestParam(required = false) BigDecimal amount) {
        User user = authenticationFacade.getConnectedUser();
        RainbowLiveBinding binding = bindingService.get(user, id);
        BigDecimal quoted = amount != null ? amount : binding.getBaseAmount() == null ? null : BigDecimal.valueOf(binding.getBaseAmount());
        if (quoted == null || quoted.signum() <= 0) {
            throw new IllegalArgumentException("amount est requis (le lien n'a pas de montant de base propre)");
        }
        return dto(bindingService.recordFeeTest(user, id, pathQuoteService.quote(user, id, quoted).quote(), quoted));
    }

    @GetMapping("/{id}/path-quote")
    public PathQuoteDto pathQuote(@PathVariable Long id, @RequestParam BigDecimal amount) {
        return PathQuoteDto.of(pathQuoteService.quote(authenticationFacade.getConnectedUser(), id, amount));
    }

    private BindingDto dto(RainbowLiveBinding binding) {
        return BindingDto.of(binding, linkStates.of(binding));
    }

    private CheckedBindingDto checkedDto(RainbowLiveBindingService.Checked checked) {
        return CheckedBindingDto.of(checked, linkStates.of(checked.binding()));
    }
}
