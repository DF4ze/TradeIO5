package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

/** Demande de retour refusée (règle métier) : {@code code} stable pour l'écran, message lisible. */
public class ReturnRefusedException extends RuntimeException {

    private final String code;

    public ReturnRefusedException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
