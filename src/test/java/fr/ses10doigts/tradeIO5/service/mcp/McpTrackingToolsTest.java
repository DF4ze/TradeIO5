package fr.ses10doigts.tradeIO5.service.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import fr.ses10doigts.tradeIO5.model.entity.currency.Transaction;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBindingRun;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveLiveBlock;
import fr.ses10doigts.tradeIO5.model.enumerate.TradeSide;
import fr.ses10doigts.tradeIO5.repository.TransactionRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRunRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.execution.run.SpotOrderRouter;
import fr.ses10doigts.tradeIO5.service.market.dataset.MarketDatasetEngine;
import fr.ses10doigts.tradeIO5.service.portfolio.UsdValuationService;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verifyNoInteractions;

/** Tools « suivi », et garantie qu'aucun tool MCP n'écrit. */
class McpTrackingToolsTest extends McpToolsTestBase {

    private static final int TRADES = 320;
    private static final Set<String> TRACKING = Set.of("get_exposure", "get_decisions", "get_pnl", "get_transactions");

    @Autowired private TransactionRepository transactions;
    @Autowired private RainbowLiveBindingRunRepository bindingRuns;
    @MockitoSpyBean private UsdValuationService valuation;
    @MockitoBean private MarketDatasetEngine datasets;
    @MockitoBean private SpotOrderRouter orders;

    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);

    @BeforeEach
    void seed() {
        NavigableMap<LocalDate, Double> closes = new TreeMap<>(Map.of(today.minusDays(400), 100_000.0));
        doAnswer(c -> closes).when(valuation).closes(anyString(), any());
        doAnswer(c -> 100_000.0).when(valuation).latestPrice(anyString(), any());
        LocalDateTime start = LocalDateTime.now(ZoneOffset.UTC).minusDays(10);
        List<Transaction> trades = new ArrayList<>();
        for (int i = 0; i < TRADES; i++) {
            trades.add(trade(alice, aliceWallet, start.plusMinutes(i), "0.001"));
        }
        trades.add(trade(bob, bobWallet, start, "7"));
        transactions.saveAll(trades);
        RainbowLiveBinding link = bindings.findByUserOrderByPriorityAscAssetSymbolAsc(alice).getFirst();
        bindingRuns.save(RainbowLiveBindingRun.builder().binding(link).day(today)
                .live(RainbowLiveLiveBlock.builder().status(PortfolioStatus.OK).walletId(aliceWallet.getId()).fetchedAt(Instant.now())
                        .actionType(RainbowLiveAction.BUY).actionAmountUsdc(31.0).actionQuantity(0.00031)
                        .modulation("{\"signalBuyUsd\":25.0,\"power\":1.24,\"exposureBefore\":40.0}").build())
                .build());
    }

    @Test
    void trackingToolsOnlyShowTheTokenOwner() {
        try (McpSyncClient a = client(alice); McpSyncClient b = client(bob)) {
            JsonNode decision = call(a, "get_decisions", Map.of()).get("decisions").get(0);
            assertEquals(31.0, decision.get("amountUsd").asDouble(), 1e-9);
            assertEquals("NO_ORDER", decision.get("execution").asText());
            assertEquals(1.24, decision.get("why").get("modulation").get("power").asDouble(), 1e-9);
            assertEquals(0, call(b, "get_decisions", Map.of()).get("total").asInt());

            JsonNode exposure = call(a, "get_exposure", Map.of());
            assertEquals(40.0, exposure.get("links").get(0).get("lastPassExposurePct").asDouble(), 1e-9);
            assertEquals(0, call(b, "get_exposure", Map.of()).get("links").size());

            assertEquals(1, call(a, "get_pnl", Map.of()).get("assets").size());
            assertEquals(1, call(b, "get_transactions", Map.of()).get("total").asInt());
            assertFalse(call(b, "get_pnl", Map.of()).toString().contains("KEY-"));

            for (String tool : TRACKING) {
                JsonNode foreign = call(a, tool, Map.of("walletId", bobWallet.getId()));
                assertTrue(foreign.path("error").asBoolean(), tool);
                assertTrue(foreign.get("message").asText().startsWith("Wallet inconnu"), tool);
            }
        }
    }

    @Test
    void transactionsArePaginatedBeyondTheFrontLimit() {
        try (McpSyncClient a = client(alice)) {
            Set<String> seen = new HashSet<>();
            int page = 1;
            JsonNode out;
            do {
                out = call(a, "get_transactions", Map.of("page", page++));
                assertEquals(TRADES, out.get("total").asInt());
                out.get("transactions").forEach(t -> seen.add(t.get("at").asText()));
            } while (out.has("nextPage"));
            assertEquals(TRADES, seen.size());
        }
    }

    /** Tout tool enregistré doit figurer ici : un nouveau tool sans arguments de test fait échouer. */
    @Test
    void noToolWrites() {
        Map<String, Map<String, Object>> args = new LinkedHashMap<>();
        args.put("get_holdings", Map.of());
        args.put("get_links", Map.of());
        args.put("get_fees", Map.of("assetSymbol", "BTC"));
        args.put("get_exposure", Map.of());
        args.put("get_decisions", Map.of());
        args.put("get_pnl", Map.of());
        args.put("get_transactions", Map.of());
        args.put("get_indicator", Map.of("symbol", "BTC", "indicatorType", "RSI", "timeframe", "D1"));
        args.put("evaluate_strategy", Map.of("symbol", "BTC", "strategyType", "TrendConfirmationStrategy", "timeframe", "D1"));
        args.put("get_opinion", Map.of("symbol", "BTC", "scope", "ASSET"));
        args.put("calculate_dca", Map.of("symbol", "BTC", "frequency", "D1", "amountPerPurchase", 10, "startDate", "2026-01-01"));
        args.put("get_macro_calendar", Map.of("fromDate", "2026-01-01", "toDate", "2026-01-02"));
        args.put("check_macro_risk_window", Map.of("windowHours", 1, "minImpact", "HIGH"));
        args.put("list_help", Map.of());
        args.put("get_help", Map.of("id", "demarrer"));
        try (McpSyncClient a = client(alice)) {
            assertEquals(args.keySet(), a.listTools().tools().stream().map(McpSchema.Tool::name).collect(Collectors.toSet()));
            Map<String, List<String>> before = tables();
            args.forEach((tool, arguments) -> {
                McpSchema.CallToolResult result = a.callTool(new McpSchema.CallToolRequest(tool, arguments));
                if (TRACKING.contains(tool) || Set.of("get_holdings", "get_links", "get_fees", "list_help").contains(tool)) {
                    String text = ((McpSchema.TextContent) result.content().getFirst()).text();
                    assertFalse(text.contains("\\\"error\\\":true") || text.contains("\"error\":true"), tool + " : " + text);
                }
            });
            assertEquals(before, tables());
            verifyNoInteractions(orders);
        }
    }

    /** Contenu de toutes les tables hors caches et dernière utilisation du token. */
    private Map<String, List<String>> tables() {
        Map<String, List<String>> content = new LinkedHashMap<>();
        jdbc.queryForList("select table_name from information_schema.tables where table_schema = 'PUBLIC' order by 1", String.class)
                .stream().filter(t -> !t.matches("(?i).*(cache|candle|market_data|exchange_instrument|mcp_token).*"))
                .forEach(t -> content.put(t, jdbc.queryForList("select * from \"" + t + "\"").stream()
                        .map(Object::toString).sorted().toList()));
        return content;
    }

    private Transaction trade(User user, Wallet wallet, LocalDateTime at, String quantity) {
        return Transaction.builder().externalTransactionId(UUID.randomUUID().toString()).user(user).webProvider(wallet.getWebProvider())
                .wallet(wallet).asset("BTC").quantity(new BigDecimal(quantity)).price(new BigDecimal("90000")).timestamp(at)
                .side(TradeSide.BUY).fee(new BigDecimal("0.1")).feeCurrency("USDC").quoteCurrency("USDC").build();
    }
}
