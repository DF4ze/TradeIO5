package fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata;

import com.fasterxml.jackson.databind.JsonNode;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.exchange.WebProvider;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;
import fr.ses10doigts.tradeIO5.repository.ProviderRepository;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.BitvavoRequests;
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
 * {@link MarketDataApiClient} Bitvavo : {@code GET /{market}/candles?interval=1d|1h&start=&end=&limit=} (public, URL du provider déclaré par
 * l'admin), marché {@code BASE-QUOTE} ({@code SOL-USDC}). Constats sur l'API réelle : {@code start}/{@code end} en ms alignés sur la grille,
 * {@code end} exclusif, au plus 1440 bougies, de la plus récente à la plus ancienne ; éléments {@code [ts, open, high, low, close, volume]}
 * (volume en base) ; bougie D1 ouverte à minuit UTC ; marché inconnu => HTTP 400 {@code errorCode 205}. Pagination vers l'avant
 * ({@link CandlePaginator}), trous internes comblés à plat ({@link CandleWindows}).
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class BitvavoMarketDataApiClient implements MarketDataApiClient {

    private final ProviderRepository providers;
    private final DomainClock clock;

    @Override
    public MarketDataSource getSource() {
        return MarketDataSource.BITVAVO;
    }

    @Override
    public List<MarketData> getCandles(String symbol, TimeFrame timeFrame, Instant since, Instant until, int limit) {
        String interval = interval(timeFrame);
        WebProvider provider = providers.findByCode(WebProviderCode.BITVAVO).orElse(null);
        if (!BitvavoRequests.usable(provider)) {
            throw new ProviderUnavailableException(MarketDataSource.BITVAVO, symbol, "provider non déclaré ou désactivé", null);
        }
        String market = symbol.toUpperCase(Locale.ROOT);
        int pageSize = MarketDataProviderLimits.BITVAVO_CANDLES_PAGE_SIZE;
        try {
            return CandlePaginator.paginate(since, until, limit, pageSize, timeFrame, MarketDataProviderLimits.MAX_PAGES_PER_FETCH,
                    MarketDataProviderLimits.PAGE_PAUSE_MILLIS,
                    (start, pageLimit) -> CandleWindows.page(start, until, pageLimit, timeFrame, clock.now(),
                            MarketDataProviderLimits.MAX_PAGES_PER_FETCH,
                            (from, to) -> fetch(provider, market, interval, timeFrame, from, to, pageSize)));
        } catch (MarketDataProviderException e) {
            log.warn("Failed to fetch Bitvavo candles for {} ({}) : {}", symbol, interval, e.getMessage());
            throw e;
        } catch (RuntimeException e) {
            log.warn("Failed to fetch Bitvavo candles for {} ({}) : {}", symbol, interval, e.getMessage());
            throw new ProviderUnavailableException(MarketDataSource.BITVAVO, symbol, e.getMessage(), e);
        }
    }

    private List<MarketData> fetch(WebProvider provider, String market, String interval, TimeFrame timeFrame, Instant from, Instant to,
                                   int pageSize) {
        String path = "/" + market + "/candles?interval=" + interval + "&start=" + from.toEpochMilli() + "&end=" + to.toEpochMilli()
                + "&limit=" + pageSize;
        return mapCandles(BitvavoRequests.publicGet(provider, path), market, timeFrame);
    }

    /** 400/404 => marché inconnu (permanent) ; autre statut ou corps illisible => indisponible (transitoire). Ordre de l'API conservé. */
    static List<MarketData> mapCandles(BitvavoRequests.Reply reply, String market, TimeFrame timeFrame) {
        if (reply.status() == 400 || reply.status() == 404) {
            throw new SymbolNotFoundException(MarketDataSource.BITVAVO, market,
                    "Bitvavo HTTP " + reply.status() + " : " + BitvavoRequests.errorOf(reply.body()));
        }
        if (!reply.ok()) {
            throw new ProviderUnavailableException(MarketDataSource.BITVAVO, market, "Bitvavo HTTP " + reply.status(), null);
        }
        try {
            JsonNode data = BitvavoRequests.readJson(reply.body(), "candles");
            if (!data.isArray()) {
                throw new ProviderUnavailableException(MarketDataSource.BITVAVO, market, "réponse candles inattendue", null);
            }
            List<MarketData> candles = new ArrayList<>(data.size());
            for (JsonNode c : data) {
                candles.add(MarketData.builder().pair(market).timeFrame(timeFrame).timestamp(Instant.ofEpochMilli(c.path(0).asLong()))
                        .open(decimal(c, 1)).high(decimal(c, 2)).low(decimal(c, 3)).close(decimal(c, 4)).volume(decimal(c, 5)).build());
            }
            return candles;
        } catch (ProviderUnavailableException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ProviderUnavailableException(MarketDataSource.BITVAVO, market, "réponse candles illisible", e);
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
                    "Bitvavo market data client only supports TimeFrame.H1 and TimeFrame.D1, got: " + timeFrame);
        };
    }
}
