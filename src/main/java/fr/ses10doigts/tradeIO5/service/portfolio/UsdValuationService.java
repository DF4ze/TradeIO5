package fr.ses10doigts.tradeIO5.service.portfolio;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.currency.AssetGroup;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.service.currency.AssetGroupService;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.market.dataset.DailyDataset;
import fr.ses10doigts.tradeIO5.service.market.dataset.MarketDatasetEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Valorisation en dollars : stables au nominal, autres actifs à la clôture D1 du moteur de données (cache DB), jamais un
 * appel de prix par exchange. Hors transaction de l'appelant : le moteur écrit son cache de bougies en base.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UsdValuationService {

    static final int D1_LOOKBACK = 720;
    /** Cours courant seul : assez court pour ne déclencher ni complément d'historique ni recherche de trous anciens. */
    static final int LATEST_LOOKBACK = 7;
    private static final Duration PRICE_TTL = Duration.ofMinutes(10);
    private static final Duration PRICE_FAIL_TTL = Duration.ofMinutes(1);
    /** Devise fiat rencontrée dans l'historique (cotation ou frais) : cours lu sur cette paire, jamais un nœud d'exécution. */
    private static final String EUR = "EUR";
    private static final String EUR_PRICE_PAIR = "EURUSDC";

    private record PriceEntry(Instant at, NavigableMap<LocalDate, Double> closes) {
    }

    private final AssetGroupService groupService;
    private final MarketDatasetEngine datasetEngine;
    private final DomainClock clock;
    private final Map<String, PriceEntry> priceCache = new ConcurrentHashMap<>();
    private final Map<String, PriceEntry> latestCache = new ConcurrentHashMap<>();

    /** Stablecoins valorisés au nominal (1 USD) : liste fixe plus les membres du groupe USD. */
    public Set<String> stableSymbols() {
        Set<String> s = new HashSet<>(PnlLedger.STABLES);
        s.addAll(groupService.members(AssetGroup.USD));
        return s;
    }

    /** Dernière clôture D1, {@code null} sans cours. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Double latestPrice(String symbol, Set<MarketDataSource> sources) {
        var last = load(symbol, sources, LATEST_LOOKBACK, latestCache).lastEntry();
        return last == null ? null : last.getValue();
    }

    /** Clôtures D1 d'un actif (cache mémoire 10 min ; un échec n'est retenu qu'1 min). */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public NavigableMap<LocalDate, Double> closes(String symbol, Set<MarketDataSource> sources) {
        return load(symbol, sources, D1_LOOKBACK, priceCache);
    }

    private NavigableMap<LocalDate, Double> load(String symbol, Set<MarketDataSource> sources, int lookBack,
                                                 Map<String, PriceEntry> cache) {
        Instant now = clock.now();
        PriceEntry cached = cache.get(symbol);
        if (cached != null && Duration.between(cached.at(), now).compareTo(cached.closes().isEmpty() ? PRICE_FAIL_TTL : PRICE_TTL) <= 0) {
            return cached.closes();
        }
        NavigableMap<LocalDate, Double> map = new TreeMap<>();
        DailyDataset daily = null;
        try {
            daily = EUR.equals(symbol)
                    ? datasetEngine.getDailyDatasetOnPair(symbol, MarketDataSource.BINANCE, EUR_PRICE_PAIR, lookBack, now)
                    : datasetEngine.getDailyDatasetForAsset(symbol, lookBack, now, null);
        } catch (RuntimeException e) {
            log.debug("Valorisation : {} non configuré ({}), repli sur l'exchange où il est détenu", symbol, e.getMessage());
        }
        // repli : l'actif lu sur un exchange se valorise chez ce même exchange (sans créer de configuration)
        for (MarketDataSource source : daily == null && sources != null ? sources : Set.<MarketDataSource>of()) {
            try {
                daily = datasetEngine.getDailyDatasetOnSource(symbol, source, lookBack, now);
                break;
            } catch (RuntimeException e) {
                log.warn("Valorisation : cours D1 indisponibles pour {} sur {} : {}", symbol, source, e.getMessage());
            }
        }
        if (daily != null && daily.dataset() != null && daily.dataset().getMarketDatas() != null) {
            for (MarketData c : daily.dataset().getMarketDatas()) {
                BigDecimal close = c.getClose();
                if (close != null && close.signum() > 0) {
                    map.put(c.getTimestamp().atOffset(ZoneOffset.UTC).toLocalDate(), close.doubleValue());
                }
            }
        }
        if (map.isEmpty()) {
            log.warn("Valorisation : cours D1 indisponibles pour {}", symbol);
        }
        cache.put(symbol, new PriceEntry(now, map));
        return map;
    }
}
