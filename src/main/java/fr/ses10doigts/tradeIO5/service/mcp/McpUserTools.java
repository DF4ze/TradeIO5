package fr.ses10doigts.tradeIO5.service.mcp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.security.mcp.McpPrincipal;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Base des tools MCP portant des données utilisateur : identité de l'appelant (uniquement le {@link McpPrincipal}) et erreurs
 * JSON sans détail interne.
 */
@Slf4j
public abstract class McpUserTools {

    private final UserRepository users;
    protected final ObjectMapper objectMapper = new ObjectMapper();

    protected McpUserTools(UserRepository users) {
        this.users = users;
    }

    protected User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof McpPrincipal principal)) {
            throw new McpToolException("Appel non authentifié");
        }
        return users.findById(principal.userId()).orElseThrow(() -> new McpToolException("Appel non authentifié"));
    }

    protected String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize MCP tool result", e);
        }
    }

    /** Comme les autres tools, aucune exception ne sort ; mais ni pile ni message interne (données utilisateur). */
    protected String toJsonOrError(String toolName, Supplier<String> supplier) {
        try {
            return supplier.get();
        } catch (McpToolException | IllegalArgumentException e) {
            return error(toolName, e.getMessage());
        } catch (ResponseStatusException e) {
            return error(toolName, e.getReason());
        } catch (Exception e) {
            log.error("❌ Tool MCP '{}' a échoué", toolName, e);
            return error(toolName, "Erreur interne");
        }
    }

    private String error(String toolName, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("error", true);
        error.put("tool", toolName);
        error.put("message", message);
        return toJson(error);
    }

    /** Code de l'exchange du wallet (null si inconnu). */
    protected static String exchange(Wallet w) {
        return w.getWebProviderCode() == null ? null : w.getWebProviderCode().name();
    }

    /** Identifie un wallet par son id (pour filtrer), son nom et son exchange ; id seul si le wallet est inconnu. */
    protected static void putWallet(Map<String, Object> out, Long walletId, Map<Long, Wallet> wallets) {
        out.put("walletId", walletId);
        Wallet w = wallets.get(walletId);
        if (w != null) {
            out.put("wallet", w.getName());
            out.put("exchange", exchange(w));
        }
    }

    protected static BigDecimal usd(Double value) {
        return value == null ? null : BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
