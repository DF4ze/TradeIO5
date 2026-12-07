package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequestDay;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ReturnPreviewService;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ReturnPreviewService.Preview;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ReturnRefusedException;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ReturnRequestService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService.ReturnLimits;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Retour dans la bande de l'utilisateur connecté : aperçu (dry-run), création, annulation, lecture. Refus métier ⇒ 409
 * ({@code code} stable), requête invalide ⇒ 400.
 */
@RestController
@RequestMapping("/api/user/return-requests")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class UserReturnRequestController {

    private final ReturnPreviewService previewService;
    private final ReturnRequestService requestService;
    private final ExecutionControlService executionControl;
    private final IAuthenticationFacade authenticationFacade;

    /** Corps de l'aperçu et de la création ; {@code limitPct} : mouvement limite en % (mode {@code LIMIT_PRICE} seulement). */
    public record ReturnBody(Long walletId, ReturnMode mode, Double limitPct) {
    }

    public record DayDto(LocalDate day, double amountUsd, String fmaxJson) {
    }

    public record RequestDto(Long id, Long walletId, ReturnDirection direction, ReturnMode mode, ReturnStatus status, double bandMin,
                             double bandMax, Double limitPct, LocalDate startDay, Instant createdAt, Instant endedAt, String endReason,
                             List<DayDto> days) {
    }

    /** {@code enabled} : interrupteur admin ; {@code active} nul sans demande en cours ; {@code history} : plus récent d'abord. */
    public record StateDto(boolean enabled, RequestDto active, List<RequestDto> history) {
    }

    public record ErrorDto(String code, String error) {
    }

    @PostMapping("/preview")
    public Preview preview(@RequestBody ReturnBody body) {
        return previewService.preview(authenticationFacade.getConnectedUser(), body.walletId(), body.mode(), body.limitPct());
    }

    @PostMapping
    public ResponseEntity<RequestDto> create(@RequestBody ReturnBody body) {
        ReturnRequest created = previewService.create(authenticationFacade.getConnectedUser(), body.walletId(), body.mode(), body.limitPct());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(created));
    }

    @DeleteMapping("/{id}")
    public RequestDto cancel(@PathVariable Long id) {
        Long userId = authenticationFacade.getConnectedUser().getId();
        ReturnRequest request = requestService.byId(id);
        if (!userId.equals(request.getUserId())) {
            throw new IllegalArgumentException("Demande inconnue");
        }
        return toDto(requestService.cancel(id));
    }

    @GetMapping
    public StateDto state(@RequestParam Long walletId) {
        Long userId = authenticationFacade.getConnectedUser().getId();
        List<RequestDto> history = requestService.historyOf(userId, walletId).stream().map(this::toDto).toList();
        RequestDto active = history.stream().filter(r -> r.status() == ReturnStatus.ACTIVE).findFirst().orElse(null);
        return new StateDto(ReturnLimits.of(executionControl.current()).enabled(), active, history);
    }

    private RequestDto toDto(ReturnRequest r) {
        List<DayDto> days = requestService.daysOf(r.getId()).stream().map(UserReturnRequestController::dayOf).toList();
        return new RequestDto(r.getId(), r.getWalletId(), r.getDirection(), r.getMode(), r.getStatus(), r.getBandMin(), r.getBandMax(),
                r.getLimitPct(), r.getStartDay(), r.getCreatedAt(), r.getEndedAt(), r.getEndReason(), days);
    }

    private static DayDto dayOf(ReturnRequestDay d) {
        return new DayDto(d.getDay(), d.getAmountUsd() == null ? 0.0 : d.getAmountUsd(), d.getFmaxJson());
    }

    @ExceptionHandler(ReturnRefusedException.class)
    public ResponseEntity<ErrorDto> refused(ReturnRefusedException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorDto(e.code(), e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorDto> conflict(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorDto("CONFLICT", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorDto> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ErrorDto("BAD_REQUEST", e.getMessage()));
    }
}
