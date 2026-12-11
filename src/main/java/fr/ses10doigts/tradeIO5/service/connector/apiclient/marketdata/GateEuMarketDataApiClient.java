package fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata;

import com.fasterxml.jackson.databind.JsonNode;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.exchange.WebProvider;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;
import fr.ses10doigts.tradeIO5.repository.ProviderRepository;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.GateEuRequests;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.MarketDataProviderException;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.ProviderUnavailableException;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.SymbolNotFoundException;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@link MarketDataApiClient} Gate EU : {@code GET /spot/candlesticks?currency_pair=SOL_USDC&interval=1d|1h&from=&to=} (public, URL du provider
 * déclaré par l'admin ; symbole stocké {@code SOL-USDC}, converti par {@link GateEuRequests#nativePair}). Constats sur l'API réelle :
 * {@code from}/{@code to} en secondes, {@code to} inclusif, au plus 1000 points ({@code limit} interdit avec {@code from}/{@code to}), de la plus
 * ancienne à la plus récente ; éléments {@code [t, volume_cotation, close, high, low, open, volume_base, fermée]} ; bougie D1 à minuit UTC ;
 * paire inconnue => HTTP 400 {@code INVALID_CURRENCY_PAIR}. Pagination vers l'avant ({@link CandlePaginator}), trous comblés à plat.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class GateEuMarketDataApiClient implements MarketDataApiClient {

    private final ProviderRepository providers;
    private final DomainClock clock;

    @Override
    public MarketDataSource getSource() {
        return MarketDataSource.GATE_EU;
    }

    @Override
    public List<MarketData> getCandles(String symbol, TimeFrame timeFrame, Instant since, Instant until, int limit) {
        String interval = interval(timeFrame);
        WebProvider provider = providers.findByCode(WebProviderCode.GATE_EU).orElse(null);
        if (!GateEuRequests.usable(provider)) {
            throw new ProviderUnavailableException(MarketDataSource.GATE_EU, symbol, "provider non déclaré ou désactivé", null);
        }
        String pair = symbol.toUpperCase(Locale.ROOT);
        try {
            return CandlePaginator.paginate(since, until, limit, MarketDataProviderLimits.GATE_EU_CANDLES_PAGE_SIZE, timeFrame,
                    MarketDataProviderLimits.MAX_PAGES_PER_FETCH, MarketDataProviderLimits.PAGE_PAUSE_MILLIS,
                    (start, pageLimit) -> CandleWindows.page(start, until, pageLimit, timeFrame, clock.now(),
                            MarketDataProviderLimits.MAX_PAGES_PER_FETCH,
                            (from, to) -> fetch(provider, pair, interval, timeFrame, from, to)));
        } catch (MarketDataProviderException e) {
            log.warn("Failed to fetch Gate EU candles for {} ({}) : {}", symbol, interval, e.getMessage());
            throw e;
        } catch (RuntimeException e) {
            log.warn("Failed to fetch Gate EU candles for {} ({}) : {}", symbol, interval, e.getMessage());
            throw new ProviderUnavailableException(MarketDataSource.GATE_EU, symbol, e.getMessage(), e);
        }
    }

    /** Fenêtre {@code [from, to[} : {@code to} étant inclusif chez Gate, on demande jusqu'à {@code to - 1 s}. */
    private List<MarketData> fetch(WebProvider provider, String pair, String interval, TimeFrame timeFrame, Instant from, Instant to) {
        String path = "/spot/candlesticks?currency_pair=" + GateEuRequests.nativePair(pair) + "&interval=" + interval
                + "&from=" + from.getEpochSecond() + "&to=" + (to.getEpochSecond() - 1);
        return mapCandles(GateEuRequests.publicGet(provider, path), pair, timeFrame);
    }

    /** 400/404 => paire inconnue (permanent) ; autre statut ou corps illisible => indisponible (transitoire). Ordre de l'API conservé. */
    static List<MarketData> mapCandles(GateEuRequests.Reply reply, String pair, TimeFrame timeFrame) {
        if (reply.status() == 400 || reply.status() == 404) {
            throw new SymbolNotFoundException(MarketDataSource.GATE_EU, pair,
                    "Gate EU HTTP " + reply.status() + " : " + GateEuRequests.errorOf(reply.body()));
        }
        if (!reply.ok()) {
            throw new ProviderUnavailableException(MarketDataSource.GATE_EU, pair, "Gate EU HTTP " + reply.status(), null);
        }
        try {
            JsonNode data = GateEuRequests.readJson(reply.body(), "candles");
            if (!data.isArray()) {
                throw new ProviderUnavailableException(MarketDataSource.GATE_EU, pair, "réponse candles inattendue", null);
            }
            List<MarketData> candles = new ArrayList<>(data.size());
            for (JsonNode c : data) {
                candles.add(MarketData.builder().pair(pair).timeFrame(timeFrame).timestamp(Instant.ofEpochSecond(c.path(0).asLong()))
                        .open(decimal(c, 5)).high(decimal(c, 3)).low(decimal(c, 4)).close(decimal(c, 2)).volume(decimal(c, 6)).build());
            }
            return candles;
        } catch (ProviderUnavailableException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ProviderUnavailableException(MarketDataSource.GATE_EU, pair, "réponse candles illisible", e);
        }
    }

    private static BigDecimal decimal(JsonNode candle, int index) {
        return new BigDecimal(candle.path(index).asText());
    }

    static String interval(TimeFrame timeFrame) {
        return switch (timeFrame) {
            case H1 -> "1h";
            case D1 -> "1d";
            default -> throw new IllegalArgumentException(
                    "Gate EU market data client only supports TimeFrame.H1 and TimeFrame.D1, got: " + timeFrame);
        };
    }
}
