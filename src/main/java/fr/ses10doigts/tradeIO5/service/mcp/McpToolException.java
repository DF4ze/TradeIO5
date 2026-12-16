package fr.ses10doigts.tradeIO5.service.mcp;

/** Erreur dont le message peut être renvoyé tel quel à l'agent (aucune donnée sensible). */
public class McpToolException extends RuntimeException {

    public McpToolException(String message) {
        super(message);
    }
}
