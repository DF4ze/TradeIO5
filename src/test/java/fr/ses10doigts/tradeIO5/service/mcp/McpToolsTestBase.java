package fr.ses10doigts.tradeIO5.service.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.execution.BookResult;
import fr.ses10doigts.tradeIO5.model.dto.execution.FeeRate;
import fr.ses10doigts.tradeIO5.model.dto.execution.InstrumentInfo;
import fr.ses10doigts.tradeIO5.model.dto.execution.PathEstimation;
import fr.ses10doigts.tradeIO5.model.dto.market.OrderBookSnapshot;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowAtrConfig;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.exchange.ApiCredential;
import fr.ses10doigts.tradeIO5.model.entity.exchange.WebProvider;
import fr.ses10doigts.tradeIO5.model.enumerate.WalletSource;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.repository.ProviderRepository;
import fr.ses10doigts.tradeIO5.repository.WalletRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.OkxBalanceReader;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.OkxOrderBookClient;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.OkxTradingFeeProvider;
import fr.ses10doigts.tradeIO5.service.connector.balance.CredentialRejectedException;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.AssetAffectationService;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ExpertFixtures;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveDefaultPresets;
import fr.ses10doigts.tradeIO5.service.market.eligibility.AssetEligibilityService;
import fr.ses10doigts.tradeIO5.service.market.instrument.InstrumentCatalog;
import fr.ses10doigts.tradeIO5.service.user.mcp.McpTokenService;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Socle des tests de tools MCP : application réelle (vrai serveur MCP, vraie base), exchanges simulés, deux utilisateurs. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.ai.mcp.server.protocol=STREAMABLE", "spring.ai.mcp.server.type=SYNC",
                "spring.ai.mcp.server.annotation-scanner.enabled=false"})
@Import(McpPortfolioToolsTest.Fixtures.class)
abstract class McpToolsTestBase {

    @TestConfiguration
    @Import(ExpertFixtures.class)
    static class Fixtures {
    }

    @LocalServerPort protected int port;
    @Autowired protected McpTokenService tokens;
    @Autowired protected UserRepository users;
    @Autowired protected WalletRepository wallets;
    @Autowired protected ProviderRepository providers;
    @Autowired protected RainbowLiveBindingRepository bindings;
    @Autowired protected ExpertFixtures fixtures;
    @Autowired protected JdbcTemplate jdbc;

    @MockitoSpyBean protected OkxBalanceReader balances;
    @MockitoSpyBean protected OkxTradingFeeProvider fees;
    @MockitoSpyBean protected OkxOrderBookClient books;
    @MockitoSpyBean protected InstrumentCatalog catalog;
    @MockitoSpyBean protected AssetEligibilityService eligibility;

    protected final ObjectMapper json = new ObjectMapper();
    protected User alice;
    protected User bob;
    protected Wallet aliceWallet;
    protected Wallet aliceBroken;
    protected Wallet bobWallet;

    @BeforeEach
    void setUp() {
        WebProvider okx = providers.findByCode(WebProviderCode.OKX).orElseGet(() -> providers.save(
                WebProvider.builder().code(WebProviderCode.OKX).name("OKX").apiBaseUrl("https://okx.test").build()));
        alice = user();
        bob = user();
        aliceWallet = wallet(alice, okx, "alice-okx", "KEY-alice");
        aliceBroken = wallet(user(), okx, "tmp", "KEY-broken");   // credential d'un autre compte : unicité (user, provider, portée)
        aliceBroken.setUser(alice);
        aliceBroken = wallets.save(aliceBroken);
        bobWallet = wallet(bob, okx, "bob-okx", "KEY-bob");

        doAnswer(call -> {
            ApiCredential credential = call.getArgument(0);
            if (credential.getApiKey().equals("KEY-broken")) {
                throw new CredentialRejectedException("refus SECRET KEY-broken");
            }
            return Map.of("USDC", new BigDecimal(credential.getApiKey().equals("KEY-bob") ? "999" : "150.555"));
        }).when(balances).getAvailableBalances(any());
        doReturn(new FeeRate(new BigDecimal("0.08"), new BigDecimal("0.10"))).when(fees).getFeeRate(any(), anyString());
        doReturn(new BookResult(new OrderBookSnapshot(
                List.of(new OrderBookSnapshot.OrderBookLevel(new BigDecimal("99990"), BigDecimal.TEN)),
                List.of(new OrderBookSnapshot.OrderBookLevel(new BigDecimal("100010"), BigDecimal.TEN))), PathEstimation.BOOK))
                .when(books).fetchBook(any(), anyString(), anyInt());
        List<InstrumentInfo> live = List.of(new InstrumentInfo("BTC-USDC", "BTC", "USDC",
                new BigDecimal("0.00001"), new BigDecimal("0.00000001"), new BigDecimal("0.1")));
        doReturn(live).when(catalog).liveInstruments(any());
        doReturn(live).when(catalog).storedLiveInstruments(any());
        doReturn(new AssetEligibilityService.Result("BTC", WebProviderCode.OKX, true, null, null, false, 2000))
                .when(eligibility).check(anyString(), any());

        RainbowAtrConfig config = RainbowLiveDefaultPresets.configFor("BTC");
        bindings.save(RainbowLiveBinding.builder().user(alice).assetSymbol("BTC")
                .affectation(fixtures.affectation(alice, "BTC", "live", config.toTuning(), config.toGlobals()))
                .wallet(aliceWallet).bagPercent(100).priority(0).baseAmount(25.0).build());
    }

    protected JsonNode call(McpSyncClient client, String tool, Map<String, Object> args) {
        McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest(tool, args));
        String text = ((McpSchema.TextContent) result.content().getFirst()).text();
        try {
            JsonNode node = json.readTree(text);
            return node.isTextual() ? json.readTree(node.asText()) : node;
        } catch (Exception e) {
            throw new AssertionError(text, e);
        }
    }

    protected User user() {
        String name = "u" + UUID.randomUUID().toString().substring(0, 8);
        return users.save(User.builder().username(name).email(name + "@example.org").password("x")
                .enabled(true).roles(new java.util.HashSet<>()).build());
    }

    protected Wallet wallet(User user, WebProvider okx, String name, String key) {
        ApiCredential credential = fixturesCredential(user, okx, key);
        return wallets.save(Wallet.builder().name(name).source(WalletSource.EXCHANGE).webProviderCode(WebProviderCode.OKX)
                .webProvider(okx).credential(credential).user(user).build());
    }

    @Autowired protected fr.ses10doigts.tradeIO5.repository.ApiCredentialRepository credentials;

    protected ApiCredential fixturesCredential(User user, WebProvider okx, String key) {
        return credentials.save(ApiCredential.builder().user(user).webProvider(okx).apiKey(key).secretKey("s").enabled(true).build());
    }

    protected McpSyncClient client(User user) {
        String token = tokens.create(user, "agent").token();
        McpSyncClient client = McpClient.sync(HttpClientStreamableHttpTransport.builder("http://localhost:" + port)
                .endpoint("/mcp").customizeRequest(r -> r.header("Authorization", "Bearer " + token)).build()).build();
        client.initialize();
        return client;
    }
}
