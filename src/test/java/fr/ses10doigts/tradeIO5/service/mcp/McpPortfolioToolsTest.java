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
import org.junit.jupiter.api.Test;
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

/** Tools « cash ». */
class McpPortfolioToolsTest extends McpToolsTestBase {

    @Test
    void holdingsShowOnlyOwnWalletsAndListUnreadableOnes() {
        try (McpSyncClient client = client(alice)) {
            JsonNode out = call(client, "get_holdings", Map.of());
            assertEquals(1, out.get("wallets").size());
            assertEquals(150.56, out.get("cashUsd").asDouble(), 1e-9);
            assertTrue(out.get("wallets").get(0).get("autonomyDays").asDouble() >= 0);
            assertEquals(aliceBroken.getId(), out.get("unreadable").get(0).get("walletId").asLong());
            assertFalse(out.toString().contains("KEY-"));
            assertFalse(out.toString().contains("bob"));

            JsonNode foreign = call(client, "get_holdings", Map.of("walletId", bobWallet.getId()));
            JsonNode unknown = call(client, "get_holdings", Map.of("walletId", 999999));
            assertTrue(foreign.get("error").asBoolean());
            assertEquals(unknown.get("message").asText().replace("999999", ""),
                    foreign.get("message").asText().replace(String.valueOf(bobWallet.getId()), ""));
        }
    }

    @Test
    void linksAreScopedToTheTokenOwner() {
        try (McpSyncClient a = client(alice); McpSyncClient b = client(bob)) {
            JsonNode link = call(a, "get_links", Map.of("assetSymbol", "btc")).get("links").get(0);
            assertEquals(aliceWallet.getId(), link.get("walletId").asLong());
            assertEquals(25.0, link.get("baseAmountUsd").asDouble(), 1e-9);
            assertEquals("DISABLED", link.get("executionMode").asText());
            assertFalse(link.get("suspended").asBoolean());
            assertEquals(0, call(b, "get_links", Map.of()).get("links").size());
        }
    }

    @Test
    void feesCoverEveryOwnWalletWithOrWithoutLinkAndAreReplayed() {
        try (McpSyncClient a = client(alice); McpSyncClient b = client(bob)) {
            JsonNode out = call(a, "get_fees", Map.of("assetSymbol", "BTC"));
            assertEquals(2, out.get("wallets").size());
            JsonNode linked = byId(out, aliceWallet.getId());
            assertTrue(linked.has("legs"), linked::toString);
            assertEquals(25.0, linked.get("amountUsd").asDouble(), 1e-9);
            assertEquals(0.10, linked.get("legs").get(0).get("takerPct").asDouble(), 1e-9);
            assertTrue(linked.get("costUsd").asDouble() > 0);
            JsonNode unlinked = byId(out, aliceBroken.getId());   // sans lien ni montant : taux seuls
            assertFalse(unlinked.has("costUsd"));
            assertFalse(out.toString().contains("KEY-"));
            assertFalse(out.toString().contains("bob"));

            call(a, "get_fees", Map.of("assetSymbol", "BTC"));
            verify(books, times(2)).fetchBook(any(), anyString(), anyInt());
            verify(balances, never()).getAvailableBalances(any());

            JsonNode bobs = call(b, "get_fees", Map.of("assetSymbol", "BTC", "amountUsd", 100));
            assertEquals(1, bobs.get("wallets").size());
            assertFalse(bobs.get("wallets").get(0).get("linked").asBoolean());
        }
    }

    @Test
    void aLoopingAgentIsStopped() {
        try (McpSyncClient a = client(alice)) {
            for (int i = 1; i <= McpCallGuard.MAX_PER_MINUTE; i++) {
                assertFalse(call(a, "get_fees", Map.of("assetSymbol", "BTC", "amountUsd", i)).has("error"));
            }
            JsonNode refused = call(a, "get_fees", Map.of("assetSymbol", "BTC", "amountUsd", 5000));
            assertTrue(refused.get("message").asText().startsWith("Trop d'appels"));
            verify(books, never()).fetchBook(any(), argThat(id -> !id.equals("BTC-USDC")), anyInt());
        }
    }

    private static JsonNode byId(JsonNode out, Long walletId) {
        for (JsonNode wallet : out.get("wallets")) {
            if (wallet.get("walletId").asLong() == walletId) {
                return wallet;
            }
        }
        throw new AssertionError("wallet absent : " + walletId);
    }
}
