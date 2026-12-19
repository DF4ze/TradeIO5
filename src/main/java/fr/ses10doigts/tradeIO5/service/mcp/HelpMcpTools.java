package fr.ses10doigts.tradeIO5.service.mcp;

import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.help.HelpPage;
import fr.ses10doigts.tradeIO5.service.help.HelpService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tools MCP d'aide : {@code list_help} et {@code get_help}. Même source que la page Aide ({@link HelpService}) ; lecture seule,
 * contenu public (pages {@code public: true} de {@code docs/user/}).
 */
@Component
public class HelpMcpTools extends McpUserTools {

    private final HelpService help;

    public HelpMcpTools(UserRepository users, HelpService help) {
        super(users);
        this.help = help;
    }

    @Tool(name = "list_help", description = "Sommaire de l'aide d'utilisation de TradeIO (comment démarrer, rôle de chaque page, "
            + "lecture des écrans) : id, titre, groupe, résumé. À appeler pour répondre à une question sur le fonctionnement de "
            + "l'application, puis get_help sur la page utile. Ne contient aucune donnée de l'utilisateur.")
    public String listHelp() {
        return toJsonOrError("list_help", () -> {
            List<Map<String, Object>> pages = help.list().stream().map(p -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", p.id());
                m.put("titre", p.titre());
                m.put("groupe", p.groupe());
                m.put("resume", p.resume());
                return m;
            }).toList();
            return toJson(Map.of("pages", pages));
        });
    }

    @Tool(name = "get_help", description = "Contenu markdown d'une page d'aide de TradeIO (id rendu par list_help).")
    public String getHelp(@ToolParam(description = "Identifiant de la page, ex: demarrer") String id) {
        return toJsonOrError("get_help", () -> {
            HelpPage page = help.find(id == null ? "" : id.trim())
                    .orElseThrow(() -> new McpToolException("Page d'aide inconnue : utiliser un id de list_help"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", page.id());
            m.put("titre", page.titre());
            m.put("markdown", page.markdown());
            return toJson(m);
        });
    }
}
