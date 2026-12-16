package fr.ses10doigts.tradeIO5.security.mcp;

import java.security.Principal;

/** Identité d'un appel MCP, issue du token : seule source du {@code userId} pour les tools. */
public record McpPrincipal(Long userId, String username) implements Principal {

    @Override
    public String getName() {
        return username;
    }
}
