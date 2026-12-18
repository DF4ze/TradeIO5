package fr.ses10doigts.tradeIO5.service.connector.apiclient;

import fr.ses10doigts.tradeIO5.service.connector.http.ResilientWebClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.TradeDto;
import fr.ses10doigts.tradeIO5.model.entity.exchange.ApiCredential;
import fr.ses10doigts.tradeIO5.model.enumerate.TradeSide;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.service.connector.balance.BalanceCacheManager;
import fr.ses10doigts.tradeIO5.service.connector.balance.DustFilter;
import fr.ses10doigts.tradeIO5.service.connector.balance.BalanceUnavailableException;
import fr.ses10doigts.tradeIO5.service.connector.balance.CredentialRejectedException;
import fr.ses10doigts.tradeIO5.service.connector.balance.ReadOnlyBalanceReader;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import lombok.extern.slf4j.Slf4j;


@Component
@Slf4j
public class KrakenApiClient implements ProviderApiClient, ReadOnlyBalanceReader {

    private final BalanceCacheManager balanceCacheManager;
    private final DomainClock clock;

    private static final String API_URL = "https://api.kraken.com";
    private static final String API_VERSION = "0";

    private static Map<String, WebClient> webClients = new HashMap<>();

    public KrakenApiClient(DomainClock clock, DustFilter dustFilter) {
        this.clock = clock;
        this.balanceCacheManager = new BalanceCacheManager(clock, dustFilter);
    }

    private WebClient getClient(ApiCredential credential){
        if( !webClients.containsKey(credential.getWebProvider().getApiBaseUrl()) ){
            webClients.put(
                    credential.getWebProvider().getApiBaseUrl(),
                    ResilientWebClient.builder()
                            .baseUrl(credential.getWebProvider().getApiBaseUrl())
                            .build()
            );
        }
        return webClients.get(credential.getWebProvider().getApiBaseUrl());
    }

    @Override
    public WebProviderCode getProviderCode() {
        return WebProviderCode.KRAKEN;
    }

    @Override
    public BigDecimal getBalance(String assetSymbol, ApiCredential credential) {
        Map<String, BigDecimal> all = getAllBalances(credential);
        return all.getOrDefault(assetSymbol.toUpperCase(), BigDecimal.ZERO);
    }

    @Override
    public Map<String, BigDecimal> getAllBalances(ApiCredential credential) {
        return getAvailableBalances(credential);
    }

    @Override
    public Map<String, BigDecimal> getAvailableBalances(ApiCredential credential) {
        return balanceCacheManager.getBalances(this::fetchAvailableBalances, credential);
    }

    /**
     * Soldes disponibles ({@code BalanceEx} : balance + credit - credit_used - hold_trade), symboles standard.
     * Toute panne lève {@link BalanceUnavailableException} (jamais de map vide en cas d'erreur).
     */
    @Override
    public Map<String, BigDecimal> fetchAvailableBalances(ApiCredential credential) {
        if (credential == null) {
            throw new BalanceUnavailableException("Kraken : credential absente");
        }
        JsonNode response;
        try {
            response = privatePost("BalanceEx", Collections.emptyMap(), credential);
        } catch (Exception e) {
            throw new BalanceUnavailableException("Kraken : appel BalanceEx impossible (" + e.getClass().getSimpleName() + ")", e);
        }
        Map<String, BigDecimal> balances = parseAvailableBalances(response);
        log.info("📦 [KRAKEN] {} soldes disponibles lus", balances.size());
        return balances;
    }

    /** Package-private pour les tests. */
    static Map<String, BigDecimal> parseAvailableBalances(JsonNode response) {
        if (response == null || !response.isObject()) {
            throw new BalanceUnavailableException("Kraken : réponse BalanceEx illisible");
        }
        JsonNode errors = response.path("error");
        if (errors.isArray() && !errors.isEmpty()) {
            String message = "Kraken : erreur API " + errors;
            throw errors.toString().matches(".*(Invalid key|Invalid signature|Permission denied).*")
                    ? new CredentialRejectedException(message) : new BalanceUnavailableException(message);
        }
        JsonNode result = response.get("result");
        if (result == null || !result.isObject()) {
            throw new BalanceUnavailableException("Kraken : champ result absent");
        }

        Map<String, BigDecimal> balances = new HashMap<>();
        try {
            for (Map.Entry<String, JsonNode> entry : result.properties()) {
                Optional<String> symbol = KrakenAssetNames.toSymbol(entry.getKey());
                if (symbol.isEmpty()) {
                    log.debug("[KRAKEN] solde {} ignoré (non disponible immédiatement)", entry.getKey());
                    continue;
                }
                BigDecimal available = availableOf(entry.getValue());
                if (available.signum() > 0) {
                    balances.merge(symbol.get(), available, BigDecimal::add);
                }
            }
        } catch (NumberFormatException e) {
            throw new BalanceUnavailableException("Kraken : solde illisible", e);
        }
        return balances;
    }

    private static BigDecimal availableOf(JsonNode node) {
        if (!node.hasNonNull("balance")) {
            throw new BalanceUnavailableException("Kraken : champ balance absent");
        }
        return new BigDecimal(node.get("balance").asText())
                .add(decimalOrZero(node, "credit"))
                .subtract(decimalOrZero(node, "credit_used"))
                .subtract(decimalOrZero(node, "hold_trade"));
    }

    private static BigDecimal decimalOrZero(JsonNode node, String field) {
        return node.hasNonNull(field) ? new BigDecimal(node.get(field).asText()) : BigDecimal.ZERO;
    }

    @Override
    public BigDecimal getMarketPrice(String assetSymbol, String quoteCurrency, ApiCredential credential) {
        return getMarketPriceRecur(assetSymbol, quoteCurrency, 0, credential);
    }

    public BigDecimal getMarketPriceRecur(String assetSymbol, String quoteCurrency, int count, ApiCredential credential) {
        String pair = "undefined";
        try {
            pair = getKrakenPair(assetSymbol, quoteCurrency);

            JsonNode response = publicGet("Ticker", Map.of("pair", pair), credential);

            if (response.has("error") && !response.get("error").isEmpty()) {
                if( (""+response.get("error")).contains("Unknown asset pair") && count < 1 ){
                    count++;
                    return getMarketPriceRecur(assetSymbol, "USDX", count, credential);
                }else {
                    throw new RuntimeException("Kraken API error: " + response.get("error"));
                }
            }

            JsonNode result = response.get("result");
            JsonNode ticker = result.elements().next();

            String priceStr = ticker.get("c").get(0).asText(); // "c" = last trade closed price
            return new BigDecimal(priceStr);
        } catch (Exception e) {
            log.error("Failed to get market price for asset {}/{} (as Krk pair: {}): {}", assetSymbol, quoteCurrency, pair, e.getMessage());
            //throw new RuntimeException("Failed to get market price for asset "+assetSymbol+"/"+quoteCurrency, e);
        }
        return BigDecimal.ZERO;
    }


    @Override
    public List<TradeDto> getHistoricalTrades(Set<String> pairs, ApiCredential credential) {
        // Appeler getTradesSince avec date très ancienne
        return getTradesSince(LocalDateTime.of(2020,1,1,0,0), pairs, credential);
    }

    @Override
    public List<TradeDto> getTradesSince(LocalDateTime date, Set<String> pairs, ApiCredential credential) {
        List<TradeDto> trades = new ArrayList<>();
        try {
            long sinceEpoch = date.toEpochSecond(ZoneOffset.UTC) * 1000L; // Kraken demande en ms

            Map<String, String> params = new HashMap<>();
            params.put("start", String.valueOf(sinceEpoch));

            JsonNode response = privatePost("TradesHistory", params, credential);

            if (response.has("error") && !response.get("error").isEmpty()) {
                throw new RuntimeException("Kraken API error: " + response.get("error"));
            }

            JsonNode tradesNode = response.get("result").get("trades");
            Iterator<Map.Entry<String, JsonNode>> fields = tradesNode.fields();

            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                JsonNode tradeNode = entry.getValue();

                String pair = tradeNode.get("pair").asText();

                if (pairs == null || pairs.isEmpty() || pairs.contains(pair)) {
                    trades.add(mapKrakenTradeToTradeDto(tradeNode));
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to get trades", e);
        }
        return trades;
    }

    // ==== Utilitaires ====

    private TradeDto mapKrakenTradeToTradeDto(JsonNode tradeNode) {
        String pair = tradeNode.path("pair").asText();
        String asset = extractBaseAsset(pair);

        String tradeId = tradeNode.path("trade_id").asText();

        BigDecimal qty = new BigDecimal(tradeNode.path("vol").asText());
        BigDecimal price = new BigDecimal(tradeNode.path("price").asText());
        BigDecimal fee = new BigDecimal(tradeNode.path("fee").asText());

        long time = tradeNode.path("time").asLong();
        LocalDateTime timestamp = LocalDateTime.ofEpochSecond(time, 0, ZoneOffset.UTC);

        String type = tradeNode.path("type").asText();
        TradeSide side = "buy".equalsIgnoreCase(type) ? TradeSide.BUY : TradeSide.SELL;

        return TradeDto.builder()
                .tradeId(tradeId)
                .asset(asset)
                .quantity(qty)
                .price(price)
                .timestamp(timestamp)
                .side(side)
                .fee(fee)
                .build();
    }

    private String extractBaseAsset(String krakenPair) {
        if (krakenPair.length() < 6) return krakenPair;
        String base = krakenPair.substring(0, krakenPair.length() - 4);
        return switch (base) {
            case "XBT" -> "BTC";
            case "XXBT" -> "BTC";
            case "XETH" -> "ETH";
            case "XRP"  -> "XRP";
            case "XLTC" -> "LTC";
            default -> base.toUpperCase();
        };
    }

    private String getKrakenPair(String base, String quote) {
        return normalizeAsset(base) + normalizeAsset(quote);
    }

    private String normalizeAsset(String asset) {
        return switch (asset.toUpperCase()) {
            case "XXBT" -> "XBT";
            case "XBT.F" -> "XBT";
            case "BTC" -> "XBT";
            case "ETH" -> "ETH";
            case "EUR" -> "ZEUR";
            case "USDX" -> "USD";
            case "USD" -> "ZUSD";
            case "USDT" -> "USDT";
            default -> asset.toUpperCase();
        };
    }

    private JsonNode publicGet(String method, Map<String, String> params, ApiCredential credential) throws Exception {
        UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromPath("/" + API_VERSION + "/public/" + method);
        if (params != null && !params.isEmpty()) {
            params.forEach(uriBuilder::queryParam);
        }
        String uri = uriBuilder.toUriString();

        String body = getClient(credential).get()
                .uri(uri)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        ObjectMapper mapper = new ObjectMapper();
        return mapper.readTree(body);
    }

    public JsonNode privatePost(String method, Map<String, String> params, ApiCredential credential) throws Exception {
        return new ObjectMapper().readTree(KrakenSignedRequests.privatePost(clock, credential, method, params));
    }
}
