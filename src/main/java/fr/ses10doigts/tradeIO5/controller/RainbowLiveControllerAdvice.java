package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.connector.balance.BalanceUnavailableException;
import fr.ses10doigts.tradeIO5.service.connector.balance.CredentialRejectedException;
import fr.ses10doigts.tradeIO5.service.connector.instrument.InstrumentLookupException;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.PathQuoteUnavailableException;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.RainbowLiveBindingConflictException;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.RainbowLiveBindingNotFoundException;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.RainbowLiveBindingStateException;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.AssetAffectationNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Mapping d'erreurs limité à {@link RainbowLiveController}, {@link RainbowLiveBindingController}, {@link RainbowLiveOnboardingController}, {@link RainbowLiveAssetsController} et {@link ExchangeController} (pas de handler global). */
@RestControllerAdvice(assignableTypes = {RainbowLiveController.class, RainbowLiveBindingController.class,
        RainbowLiveOnboardingController.class, RainbowLiveAssetsController.class,
        ExchangeController.class})
public class RainbowLiveControllerAdvice {

    public record ErrorResponse(String error) {
    }

    @ExceptionHandler(AssetAffectationNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(AssetAffectationNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResponse(e.getMessage()));
    }

    @ExceptionHandler(fr.ses10doigts.tradeIO5.service.dca.atr.bench.AffectationRuleException.class)
    public ResponseEntity<ErrorResponse> affectationRule(fr.ses10doigts.tradeIO5.service.dca.atr.bench.AffectationRuleException e) {
        return ResponseEntity.status(e.getReason() == fr.ses10doigts.tradeIO5.service.dca.atr.bench.AffectationRuleException.Reason.SYSTEM_READ_ONLY
                ? HttpStatus.FORBIDDEN : HttpStatus.CONFLICT).body(new ErrorResponse(e.getMessage()));
    }

    @ExceptionHandler(RainbowLiveBindingNotFoundException.class)
    public ResponseEntity<ErrorResponse> bindingNotFound(RainbowLiveBindingNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResponse(e.getMessage()));
    }

    @ExceptionHandler({RainbowLiveBindingConflictException.class, RainbowLiveBindingStateException.class})
    public ResponseEntity<ErrorResponse> bindingConflict(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(e.getMessage()));
    }

    /** Clé API rejetée par l'exchange : 409 (pas 401/403 : le front redirige vers /login). */
    @ExceptionHandler(CredentialRejectedException.class)
    public ResponseEntity<ErrorResponse> credentialRejected(CredentialRejectedException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(e.getMessage()));
    }

    @ExceptionHandler({BalanceUnavailableException.class, InstrumentLookupException.class, PathQuoteUnavailableException.class})
    public ResponseEntity<ErrorResponse> unavailable(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ErrorResponse(e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(e.getMessage()));
    }
}
