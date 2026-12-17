package fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.OneTradingRequests;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.ProviderUnavailableException;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.SymbolNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OneTradingMarketDataApiClientTest {

    private static final String BODY = """
            {"candlesticks":[
             {"start_time":"2026-01-04T00:00:00.000Z","open":"200","high":"210","low":"190","close":"200","volume":"1000"},
             {"start_time":"2026-01-01T00:00:00.000Z","open":"90","high":"110","low":"80","close":"100","volume":"500"}]}""";

    private static List<MarketData> candles() {
        return OneTradingMarketDataApiClient.fillGaps(OneTradingMarketDataApiClient.mapCandles(
                new OneTradingRequests.Reply(200, BODY), "BTC-USDC", TimeFrame.D1), TimeFrame.D1);
    }

    @Test
    @DisplayName("bougies triées, volume ramené en base, jours sans échange comblés à plat")
    void mapsAndFills() {
        List<MarketData> candles = candles();
        assertEquals(4, candles.size());
        assertEquals(0, new BigDecimal("5").compareTo(candles.getFirst().getVolume()));
        assertEquals(Instant.parse("2026-01-02T00:00:00Z"), candles.get(1).getTimestamp());
        assertEquals(0, new BigDecimal("100").compareTo(candles.get(1).getOpen()));
        assertEquals(0, BigDecimal.ZERO.compareTo(candles.get(1).getVolume()));
        assertEquals(0, new BigDecimal("200").compareTo(candles.getLast().getClose()));
    }

    @Test
    @DisplayName("fenêtre : premières depuis since, sinon dernières avant until")
    void window() {
        Instant until = Instant.parse("2026-01-03T00:00:00Z");
        Instant since = Instant.parse("2026-01-02T00:00:00Z");
        assertEquals(since, OneTradingMarketDataApiClient.window(candles(), since, until, 1).getFirst().getTimestamp());
        assertEquals(until, OneTradingMarketDataApiClient.window(candles(), null, until, 1).getFirst().getTimestamp());
        assertEquals(2, OneTradingMarketDataApiClient.window(candles(), since, until, 10).size());
    }

    @Test
    @DisplayName("borne to au-delà de la fin de la bougie en cours (l'API filtre sur la fin de bougie)")
    void upperBoundCoversOpenCandle() {
        Instant now = Instant.parse("2026-01-04T23:55:00Z");
        Instant to = OneTradingMarketDataApiClient.upperBound(TimeFrame.D1, now, now);
        assertEquals(Instant.parse("2026-01-05T23:55:00Z"), to);
    }

    @Test
    @DisplayName("400 : paire inconnue ; 503 ou corps illisible : indisponible")
    void errors() {
        assertThrows(SymbolNotFoundException.class, () -> OneTradingMarketDataApiClient.mapCandles(
                new OneTradingRequests.Reply(400, "{\"error\":\"x\"}"), "FOO-USDC", TimeFrame.D1));
        assertThrows(ProviderUnavailableException.class, () -> OneTradingMarketDataApiClient.mapCandles(
                new OneTradingRequests.Reply(503, ""), "BTC-USDC", TimeFrame.D1));
        assertThrows(ProviderUnavailableException.class, () -> OneTradingMarketDataApiClient.mapCandles(
                new OneTradingRequests.Reply(200, "{}"), "BTC-USDC", TimeFrame.D1));
    }
}
