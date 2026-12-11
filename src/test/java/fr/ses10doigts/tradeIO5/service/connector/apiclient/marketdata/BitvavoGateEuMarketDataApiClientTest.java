package fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.BitvavoRequests;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.GateEuRequests;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.ProviderUnavailableException;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.SymbolNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Bougies Bitvavo / Gate EU : mapping des réponses réelles et fenêtres")
class BitvavoGateEuMarketDataApiClientTest {

    private static final Instant JAN1 = Instant.parse("2025-01-01T00:00:00Z");

    @Test
    @DisplayName("Bitvavo : [ts ms, o, h, l, c, vol base], plus récente d'abord")
    void bitvavoMapping() {
        String body = "[[1735776000000,\"194.87\",\"209.66\",\"194.87\",\"206.23\",\"528.64617405\"],"
                + "[1735689600000,\"189.86\",\"194.6\",\"187.98\",\"193.99\",\"138.42917788\"]]";

        List<MarketData> c = BitvavoMarketDataApiClient.mapCandles(new BitvavoRequests.Reply(200, body), "SOL-USDC", TimeFrame.D1);

        assertEquals(2, c.size());
        MarketData jan1 = c.get(1);
        assertEquals(JAN1, jan1.getTimestamp());
        assertEquals(0, new BigDecimal("189.86").compareTo(jan1.getOpen()));
        assertEquals(0, new BigDecimal("194.6").compareTo(jan1.getHigh()));
        assertEquals(0, new BigDecimal("187.98").compareTo(jan1.getLow()));
        assertEquals(0, new BigDecimal("193.99").compareTo(jan1.getClose()));
        assertEquals(0, new BigDecimal("138.42917788").compareTo(jan1.getVolume()));
    }

    @Test
    @DisplayName("Bitvavo : marché inconnu (400, errorCode 205) => SymbolNotFound ; 5xx => indisponible")
    void bitvavoErrors() {
        assertThrows(SymbolNotFoundException.class, () -> BitvavoMarketDataApiClient.mapCandles(
                new BitvavoRequests.Reply(400, "{\"errorCode\":205,\"error\":\"market parameter is invalid.\"}"), "XXX-USDC", TimeFrame.D1));
        assertThrows(ProviderUnavailableException.class, () -> BitvavoMarketDataApiClient.mapCandles(
                new BitvavoRequests.Reply(503, ""), "SOL-USDC", TimeFrame.D1));
    }

    @Test
    @DisplayName("Gate EU : [t s, vol cotation, close, high, low, open, vol base, fermée]")
    void gateMapping() {
        String body = "[[\"1735689600\",\"18638176.82165999\",\"194.26\",\"195.29\",\"187.96\",\"189.37\",\"95944.49100000\",\"true\"]]";

        MarketData c = GateEuMarketDataApiClient.mapCandles(new GateEuRequests.Reply(200, body), "SOL-USDC", TimeFrame.D1).getFirst();

        assertEquals(JAN1, c.getTimestamp());
        assertEquals(0, new BigDecimal("189.37").compareTo(c.getOpen()));
        assertEquals(0, new BigDecimal("195.29").compareTo(c.getHigh()));
        assertEquals(0, new BigDecimal("187.96").compareTo(c.getLow()));
        assertEquals(0, new BigDecimal("194.26").compareTo(c.getClose()));
        assertEquals(0, new BigDecimal("95944.491").compareTo(c.getVolume()));
    }

    @Test
    @DisplayName("Gate EU : paire inconnue (400 INVALID_CURRENCY_PAIR) => SymbolNotFound")
    void gateUnknownPair() {
        assertThrows(SymbolNotFoundException.class, () -> GateEuMarketDataApiClient.mapCandles(
                new GateEuRequests.Reply(400, "{\"label\":\"INVALID_CURRENCY_PAIR\",\"message\":\"Invalid currency pair XXX_USDC\"}"),
                "XXX-USDC", TimeFrame.D1));
    }

    @Test
    @DisplayName("Fenêtres : saute les fenêtres d'avant le listing, puis remplit jusqu'à pageLimit (trous comblés)")
    void pageSkipsPreListingWindows() {
        Instant listing = JAN1.plus(25, ChronoUnit.DAYS);
        Instant now = JAN1.plus(100, ChronoUnit.DAYS);
        List<Instant[]> calls = new ArrayList<>();
        List<MarketData> page = CandleWindows.page(JAN1, null, 10, TimeFrame.D1, now, 200, (from, to) -> {
            calls.add(new Instant[]{from, to});
            List<MarketData> out = new ArrayList<>();
            for (Instant t = from; t.isBefore(to); t = t.plus(1, ChronoUnit.DAYS)) {
                // listé le jour 25, aucun échange le jour 27
                if (!t.isBefore(listing) && !t.equals(listing.plus(2, ChronoUnit.DAYS))) {
                    out.add(0, candle(t)); // ordre décroissant, comme Bitvavo
                }
            }
            return out;
        });

        assertEquals(10, page.size());
        assertEquals(listing, page.getFirst().getTimestamp());
        assertEquals(0, BigDecimal.ZERO.compareTo(page.get(2).getVolume())); // trou comblé à plat
        assertEquals(4, calls.size()); // [0,10[ [10,20[ vides, [20,30[ partielle, [30,40[
        for (int i = 1; i < page.size(); i++) {
            assertTrue(page.get(i).getTimestamp().isAfter(page.get(i - 1).getTimestamp()));
        }
    }

    @Test
    @DisplayName("Fenêtres : sans start, les pageLimit dernières jusqu'à until inclus ; since non aligné arrondi au jour suivant")
    void pageWithoutStart() {
        Instant now = JAN1.plus(50, ChronoUnit.DAYS).plus(3, ChronoUnit.HOURS);
        Instant until = JAN1.plus(40, ChronoUnit.DAYS);
        List<MarketData> page = CandleWindows.page(null, until, 5, TimeFrame.D1, now, 200, (from, to) -> {
            List<MarketData> out = new ArrayList<>();
            for (Instant t = from; t.isBefore(to); t = t.plus(1, ChronoUnit.DAYS)) {
                out.add(candle(t));
            }
            return out;
        });

        assertEquals(5, page.size());
        assertEquals(until, page.getLast().getTimestamp());
        assertEquals(JAN1.plus(1, ChronoUnit.DAYS), CandleWindows.ceilToGrid(JAN1.plus(5, ChronoUnit.HOURS), TimeFrame.D1));
    }

    private static MarketData candle(Instant t) {
        BigDecimal one = BigDecimal.ONE;
        return MarketData.builder().pair("SOL-USDC").timeFrame(TimeFrame.D1).timestamp(t)
                .open(one).high(one).low(one).close(one).volume(one).build();
    }
}
