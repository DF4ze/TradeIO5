package fr.ses10doigts.tradeIO5.configuration;

import fr.ses10doigts.tradeIO5.service.dca.DcaMcpTools;
import fr.ses10doigts.tradeIO5.service.mcp.HelpMcpTools;
import fr.ses10doigts.tradeIO5.service.mcp.PortfolioMcpTools;
import fr.ses10doigts.tradeIO5.service.mcp.TrackingMcpTools;
import fr.ses10doigts.tradeIO5.service.tree.api.mcp.TreeAnalysisMcpTools;
import fr.ses10doigts.tradeIO5.service.tree.macro.MacroCalendarMcpTools;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Enregistre les tools MCP auprès du serveur (spring-ai-starter-mcp-server-webmvc) : chaque
 * méthode annotée {@code @Tool} devient un tool appelable.
 * <ul>
 *     <li>{@link TreeAnalysisMcpTools} : get_indicator, evaluate_strategy, get_opinion</li>
 *     <li>{@link DcaMcpTools} : calculate_dca (cf. docs/etudes/etude-dca-tool-mcp.md)</li>
 *     <li>{@link MacroCalendarMcpTools} : get_macro_calendar, check_macro_risk_window</li>
 *     <li>{@link PortfolioMcpTools} : get_holdings, get_links, get_fees (données de l'utilisateur du token)</li>
 *     <li>{@link TrackingMcpTools} : get_exposure, get_decisions, get_pnl, get_transactions (idem)</li>
 *     <li>{@link HelpMcpTools} : list_help, get_help (aide d'utilisation, source unique docs/user)</li>
 * </ul>
 */
@Configuration
public class McpServerConfig {

    @Bean
    public ToolCallbackProvider treeAnalysisToolCallbackProvider(TreeAnalysisMcpTools treeAnalysisMcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(treeAnalysisMcpTools)
                .build();
    }

    @Bean
    public ToolCallbackProvider dcaToolCallbackProvider(DcaMcpTools dcaMcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(dcaMcpTools)
                .build();
    }

    @Bean
    public ToolCallbackProvider macroCalendarToolCallbackProvider(MacroCalendarMcpTools macroCalendarMcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(macroCalendarMcpTools)
                .build();
    }

    @Bean
    public ToolCallbackProvider portfolioToolCallbackProvider(PortfolioMcpTools portfolioMcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(portfolioMcpTools)
                .build();
    }

    @Bean
    public ToolCallbackProvider trackingToolCallbackProvider(TrackingMcpTools trackingMcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(trackingMcpTools)
                .build();
    }

    @Bean
    public ToolCallbackProvider helpToolCallbackProvider(HelpMcpTools helpMcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(helpMcpTools)
                .build();
    }
}
