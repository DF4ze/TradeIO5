package fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata;

import com.fasterxml.jackson.databind.JsonNode;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.exchange.WebProvider;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;
import fr.ses10doigts.tradeIO5.repository.ProviderRepository;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.OneTradingRequests;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.ProviderUnavailableException;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.exception.SymbolNotFoundException;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * {@link MarketDataApiClient} One Trading : {@code GET /candlesticks/{BASE_QUOTE}?unit=DAYS|HOURS&period=1&from=&to=} (public, URL du
 * provider déclaré par l'admin). Constats sur l'API réelle : {@code to} est respecté mais {@code from} (obligatoire) ne borne pas la
 * réponse ; au plus 5000 bougies, les plus récentes avant {@code to} ; un intervalle sans échange n'a <b>pas</b> de bougie ;
 * {@code volume} est en monnaie de cotation. Donc : un seul appel, fenêtre découpée localement, trous <b>internes</b> comblés par une
 * bougie plate (clôture précédente, volume 0) et volume ramené en base ({@code volume / close}).
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class OneTradingMarketDataApiClient implements MarketDataApiClient {

    private static final String CANDLES_PATH = "/candlesticks/";
    /** Bougies demandées au-delà de {@code until} : un trou en fin de fenêtre ne se comble que si une bougie postérieure est connue. */
    static final int LOOK_AHEAD_CANDLES = 30;
    private static final int VOLUME_SCALE = 8;

    private final ProviderRepository providers;
    private final DomainClock clock;

    @Override
    public MarketDataSource getSource() {
        return MarketDataSource.ONE_TRADING;
    }

    @Override
    public List<MarketData> getCandles(String symbol, TimeFrame timeFrame, Instant since, Instant until, int limit) {
        String unit = unit(timeFrame);
        WebProvider provider = providers.findByCode(WebProviderCode.ONE_TRADING).orElse(null);
        if (!OneTradingRequests.usable(provider)) {
            throw new ProviderUnavailableException(MarketDataSource.ONE_TRADING, symbol, "provider non déclaré ou désactivé", null);
        }
        Instant now = clock.now();
        Instant end = until == null ? now : until;
        Instant to = timeFrame.addTo(end);
        for (int i = 1; i < LOOK_AHEAD_CANDLES && to.isBefore(now); i++) {
            to = timeFrame.addTo(to);
        }
        if (to.isAfter(now)) {
            to = now;
        }
        Instant from = since != null ? since : timeFrame.removeTo(end, Math.max(limit, 1));
        String path = CANDLES_PATH + OneTradingRequests.nativeCode(symbol) + "?unit=" + unit + "&period=1&from=" + from + "&to=" + to;
        OneTradingRequests.Reply reply;
        try {
            reply = OneTradingRequests.publicGet(provider, path);
        } catch (RuntimeException e) {
            log.warn("Failed to fetch One Trading candles for {} ({}) : {}", symbol, unit, e.getMessage());
            throw new ProviderUnavailableException(MarketDataSource.ONE_TRADING, symbol, e.getMessage(), e);
        }
        return window(fillGaps(mapCandles(reply, symbol, timeFrame), timeFrame), since, end, limit);
    }

    /** 400/404 => paire inconnue (permanent) ; autre statut ou corps illisible => indisponible (transitoire). Bougies triées. */
    static List<MarketData> mapCandles(OneTradingRequests.Reply reply, String symbol, TimeFrame timeFrame) {
        if (reply.status() == 400 || reply.status() == 404) {
            throw new SymbolNotFoundException(MarketDataSource.ONE_TRADING, symbol,
                    "One Trading HTTP " + reply.status() + " : " + OneTradingRequests.errorOf(reply.body()));
        }
        if (!reply.ok()) {
            throw new ProviderUnavailableException(MarketDataSource.ONE_TRADING, symbol, "One Trading HTTP " + reply.status(), null);
        }
        try {
            JsonNode root = OneTradingRequests.readJson(reply.body(), "candles");
            JsonNode data = root.isArray() ? root : root.path("candlesticks");
            if (!data.isArray()) {
                throw new ProviderUnavailableException(MarketDataSource.ONE_TRADING, symbol, "réponse candles inattendue", null);
            }
            NavigableMap<Instant, MarketData> candles = new TreeMap<>();
            for (JsonNode c : data) {
                Instant start = Instant.parse(c.path("start_time").asText());
                BigDecimal close = decimal(c, "close");
                BigDecimal volume = close.signum() == 0 ? BigDecimal.ZERO
                        : decimal(c, "volume").divide(close, VOLUME_SCALE, RoundingMode.HALF_UP);
                candles.put(start, MarketData.builder().pair(symbol).timeFrame(timeFrame).timestamp(start)
                        .open(decimal(c, "open")).high(decimal(c, "high")).low(decimal(c, "low")).close(close).volume(volume).build());
            }
            return List.copyOf(candles.values());
        } catch (ProviderUnavailableException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ProviderUnavailableException(MarketDataSource.ONE_TRADING, symbol, "réponse candles illisible", e);
        }
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        return new BigDecimal(node.path(field).asText());
    }

    /** Intervalles sans échange entre deux bougies triées : bougie plate à la clôture précédente, volume 0. */
    static List<MarketData> fillGaps(List<MarketData> sorted, TimeFrame timeFrame) {
        List<MarketData> result = new ArrayList<>(sorted.size());
        for (MarketData candle : sorted) {
            if (!result.isEmpty()) {
                MarketData previous = result.getLast();
                for (Instant t = timeFrame.addTo(previous.getTimestamp()); t.isBefore(candle.getTimestamp()); t = timeFrame.addTo(t)) {
                    BigDecimal flat = previous.getClose();
                    result.add(MarketData.builder().pair(previous.getPair()).timeFrame(timeFrame).timestamp(t)
                            .open(flat).high(flat).low(flat).close(flat).volume(BigDecimal.ZERO).build());
                }
            }
            result.add(candle);
        }
        return result;
    }

    /** Bougies de {@code [since, until]} : les {@code limit} premières depuis {@code since}, sinon les {@code limit} dernières. */
    static List<MarketData> window(List<MarketData> sorted, Instant since, Instant until, int limit) {
        List<MarketData> inside = sorted.stream()
                .filter(c -> (since == null || !c.getTimestamp().isBefore(since)) && !c.getTimestamp().isAfter(until))
                .toList();
        if (limit <= 0 || inside.size() <= limit) {
            return inside;
        }
        return since != null ? inside.subList(0, limit) : inside.subList(inside.size() - limit, inside.size());
    }

    static String unit(TimeFrame timeFrame) {
        return switch (timeFrame) {
            case H1 -> "HOURS";
            case D1 -> "DAYS";
            default -> throw new IllegalArgumentException(
                    "One Trading market data client only supports TimeFrame.H1 and TimeFrame.D1, got: " + timeFrame);
        };
    }
}
