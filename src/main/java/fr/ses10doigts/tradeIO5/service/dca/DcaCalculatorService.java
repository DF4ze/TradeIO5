package fr.ses10doigts.tradeIO5.service.dca;

import fr.ses10doigts.tradeIO5.exceptions.DcaException;
import fr.ses10doigts.tradeIO5.model.dto.dca.DcaOccurrence;
import fr.ses10doigts.tradeIO5.model.dto.dca.DcaResult;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.currency.AssetProvider;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;
import fr.ses10doigts.tradeIO5.repository.AssetProviderRepository;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.MarketDataApiClient;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Calcule une simulation DCA (Dollar-Cost Averaging) : prix moyen pondéré, total investi, PnL,
 * pour un calendrier d'achats généré à fréquence fixe. Cf. docs/etudes/etude-dca-tool-mcp.md.
 * <p>
 * Bypass volontaire de {@code MarketDatasetEngine}/{@code Bucket} (cache glissant ancré sur
 * "maintenant", inadapté à des points historiques épars sur plusieurs mois/années — cf. étude
 * section 1) : ce service appelle directement un {@link MarketDataApiClient} (par défaut la
 * version {@code cachingBinanceMarketDataApiClient}, qui persiste déjà les bougies H1 en base —
 * cf. {@code CachingMarketDataApiClient} / etude-cache-db-candles-h1.md), avec sa propre
 * pagination par blocs de {@value #CHUNK_HOURS} bougies H1 (limite Binance par appel).
  * <p>
 * Valorisation du PnL (2026-09-13, cf. étude §14) : par défaut, {@code currentPrice} est TOUJOURS
 * le prix H1 le plus récent au moment de l'appel ({@code clock.now()}), quel que soit
 * {@code endDate} — comportement voulu pour le tool MCP {@code calculate_dca} ("si j'avais fait ce
 * DCA depuis telle date, quel est mon PnL aujourd'hui ?"). L'overload avec {@code valuationInstant}
 * permet de valoriser à un instant explicite (typiquement {@code endDate}) plutôt qu'à
 * {@code clock.now()} — nécessaire pour tout appelant qui compare ce résultat à un autre calcul lui
 * aussi borné à {@code endDate} (ex: {@link RainbowDcaBacktestService}) : sans ça, on compare un
 * PnL borné dans le temps à un PnL valorisé au prix live, ce qui n'a pas de sens (cf. étude §14 pour
 * l'incident concret qui a révélé le problème).
 */
@Service
public class DcaCalculatorService {

    private static final int SCALE = 10;
    private static final int CHUNK_HOURS = 1000;
    /**
     * Kraken/OKX ne renvoient en pratique que les ~30 derniers jours de bougies H1 quel que soit
     * le {@code since} demandé (cf. étude section 4) : au-delà, le calcul serait silencieusement
     * tronqué. On préfère un échec explicite (cf. étude section 2 : "comportement si la période
     * précède l'historique disponible").
     */
    private static final long NON_BINANCE_MAX_HORIZON_DAYS = 25;

    private final Map<MarketDataSource, MarketDataApiClient> clientsBySource;
    private final DomainClock clock;
    private final AssetProviderRepository assetProviderRepository;

    public DcaCalculatorService(
            @Qualifier("cachingBinanceMarketDataApiClient") MarketDataApiClient binanceClient,
            @Qualifier("cachingKrakenMarketDataApiClient") MarketDataApiClient krakenClient,
            @Qualifier("cachingOkxMarketDataApiClient") MarketDataApiClient okxClient,
            @Qualifier("cachingRevolutXMarketDataApiClient") MarketDataApiClient revolutXClient,
            @Qualifier("cachingOneTradingMarketDataApiClient") MarketDataApiClient oneTradingClient,
            @Qualifier("cachingBitvavoMarketDataApiClient") MarketDataApiClient bitvavoClient,
            @Qualifier("cachingGateEuMarketDataApiClient") MarketDataApiClient gateEuClient,
            DomainClock clock,
            AssetProviderRepository assetProviderRepository
    ) {
        this.clientsBySource = new EnumMap<>(MarketDataSource.class);
        this.clientsBySource.put(MarketDataSource.BINANCE, binanceClient);
        this.clientsBySource.put(MarketDataSource.KRAKEN, krakenClient);
        this.clientsBySource.put(MarketDataSource.OKX, okxClient);
        this.clientsBySource.put(MarketDataSource.REVOLUT_X, revolutXClient);
        this.clientsBySource.put(MarketDataSource.ONE_TRADING, oneTradingClient);
        this.clientsBySource.put(MarketDataSource.BITVAVO, bitvavoClient);
        this.clientsBySource.put(MarketDataSource.GATE_EU, gateEuClient);
        this.clock = clock;
        this.assetProviderRepository = assetProviderRepository;
    }

    /** Valorise au prix live (clock.now()) — comportement historique, cf. javadoc de la classe. */
    public DcaResult calculate(
            String symbol,
            LocalDate startDate,
            LocalDate endDate,
            TimeFrame frequency,
            int purchaseHourUtc,
            BigDecimal amount,
            BigDecimal feePercent,
            MarketDataSource source
    ) {
        return calculate(symbol, startDate, endDate, frequency, purchaseHourUtc, amount, feePercent, source, null);
    }

    /**
     * @param valuationInstant instant explicite auquel valoriser {@code currentPrice}/{@code pnl} ;
     *                         {@code null} pour reproduire le comportement historique (valorisation
     *                         à {@code clock.now()}, cf. javadoc de la classe). Ne change QUE la
     *                         valorisation : le calendrier d'achats reste borné par
     *                         {@code startDate}/{@code endDate}/{@code clock.now()} comme avant
     *                         (on ne simule jamais un achat dans le futur, y compris quand on
     *                         valorise dans le passé).
     */
    public DcaResult calculate(
            String symbol,
            LocalDate startDate,
            LocalDate endDate,
            TimeFrame frequency,
            int purchaseHourUtc,
            BigDecimal amount,
            BigDecimal feePercent,
            MarketDataSource source,
            Instant valuationInstant
    ) {
        validate(symbol, startDate, endDate, frequency, purchaseHourUtc, amount, feePercent);
        MarketDataSource effectiveSource = resolveEffectiveSource(source, symbol);
        MarketDataApiClient client = resolveClient(effectiveSource);
        // Une seule ligne asset_provider (symbol, effectiveSource) sert à la fois à traduire le
        // symbole nu en paire native de l'exchange et à connaître son max_horizon_days — un seul
        // appel repository, réutilisé pour les deux (cf. resolveProviderSymbol/resolveMaxHorizonDays).
        Optional<AssetProvider> assetProvider = assetProviderRepository.findByAsset_SymbolAndSource(symbol, effectiveSource);
        // Le client exchange ne comprend pas le symbole nu de l'Asset (ex: "BTC") : il attend sa
        // paire native (ex: "BTCUSDT" chez Binance, "XXBTZUSD" chez Kraken, "BTC-USDT" chez OKX).
        // Repli sur le symbole tel quel si l'asset n'est pas encore migré dans asset_provider —
        // comportement historique pour ne pas casser un DCA qui fonctionnait hier (même logique
        // de repli que resolveEffectiveSource/resolveMaxHorizonDays, cf. étape 8b).
        String providerSymbol = resolveProviderSymbol(symbol, assetProvider);
        BigDecimal effectiveFeePercent = feePercent != null ? feePercent : BigDecimal.ZERO;

        Instant firstOccurrence = startDate.atTime(purchaseHourUtc, 0).atZone(TimeFrame.DEFAULT_ZONE).toInstant();
        Instant endInstant = endDate.atTime(purchaseHourUtc, 0).atZone(TimeFrame.DEFAULT_ZONE).toInstant();
        Instant now = clock.now();
        Instant effectiveEnd = endInstant.isAfter(now) ? now : endInstant;

        List<Instant> schedule = buildSchedule(firstOccurrence, effectiveEnd, frequency);
        if (schedule.isEmpty()) {
            throw new DcaException("Aucune échéance DCA dans la période demandée : la date de "
                    + "début (" + startDate + " " + purchaseHourUtc + "h UTC) est postérieure à "
                    + "la date de fin effective (" + effectiveEnd + ").");
        }

        Instant firstHour = floorToHour(schedule.getFirst());
        Instant lastHour = floorToHour(schedule.getLast());

        long horizonDays = Duration.between(firstHour, lastHour).toDays();
        if (effectiveSource != MarketDataSource.BINANCE) {
            long maxHorizonDays = resolveMaxHorizonDays(assetProvider);
            if (horizonDays > maxHorizonDays) {
                throw new DcaException("La source " + effectiveSource + " ne fournit fiablement que "
                        + "les ~" + maxHorizonDays + " derniers jours de bougies H1 : "
                        + "cette simulation couvre " + horizonDays + " jour(s). Utilisez BINANCE "
                        + "(recommandé par défaut) pour un DCA de cet horizon.");
            }
        }

        TreeMap<Instant, MarketData> candlesByHour = fetchCandleRange(client, providerSymbol, firstHour, lastHour);
        if (candlesByHour.isEmpty()) {
            throw new DcaException("Aucune bougie H1 disponible pour " + symbol + " (" + providerSymbol
                    + " chez " + effectiveSource + ") entre " + firstHour + " et " + lastHour + ".");
        }

        Instant valuationAt = valuationInstant != null ? valuationInstant : now;
        BigDecimal currentPrice = fetchCurrentPrice(client, providerSymbol, valuationAt);
        if (currentPrice == null) {
            throw new DcaException("Impossible de résoudre le prix courant de " + symbol + " (" + providerSymbol
                    + " chez " + effectiveSource + ") pour calculer le PnL.");
        }

        List<DcaOccurrence> occurrences = new ArrayList<>(schedule.size());
        BigDecimal totalInvested = BigDecimal.ZERO;
        BigDecimal totalFees = BigDecimal.ZERO;
        BigDecimal totalQuantity = BigDecimal.ZERO;
        int missingCount = 0;

        for (Instant occurrence : schedule) {
            MarketData candle = candlesByHour.get(floorToHour(occurrence));
            if (candle == null) {
                occurrences.add(DcaOccurrence.builder()
                        .timestamp(occurrence)
                        .plannedAmount(amount)
                        .missing(true)
                        .build());
                missingCount++;
                continue;
            }

            BigDecimal price = candle.getOpen();
            BigDecimal fee = amount.multiply(effectiveFeePercent)
                    .divide(BigDecimal.valueOf(100), SCALE, RoundingMode.HALF_UP);
            BigDecimal netAmount = amount.subtract(fee);
            BigDecimal quantity = netAmount.divide(price, SCALE, RoundingMode.HALF_UP);

            occurrences.add(DcaOccurrence.builder()
                    .timestamp(occurrence)
                    .plannedAmount(amount)
                    .missing(false)
                    .price(price)
                    .fee(fee)
                    .quantity(quantity)
                    .build());

            totalInvested = totalInvested.add(amount);
            totalFees = totalFees.add(fee);
            totalQuantity = totalQuantity.add(quantity);
        }

        BigDecimal avgPrice = totalQuantity.signum() > 0
                ? totalInvested.divide(totalQuantity, SCALE, RoundingMode.HALF_UP)
                : null;
        BigDecimal currentValue = totalQuantity.multiply(currentPrice);
        BigDecimal pnl = totalInvested.signum() > 0 ? currentValue.subtract(totalInvested) : null;
        BigDecimal pnlPercent = (pnl != null && totalInvested.signum() > 0)
                ? pnl.divide(totalInvested, SCALE, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100))
                : null;

        return DcaResult.builder()
                .symbol(symbol)
                .source(effectiveSource)
                .frequency(frequency)
                .purchaseHourUtc(purchaseHourUtc)
                .firstOccurrence(schedule.getFirst())
                .lastOccurrence(schedule.getLast())
                .occurrenceCount(schedule.size())
                .missingCount(missingCount)
                .totalInvested(totalInvested)
                .totalFees(totalFees)
                .totalQuantity(totalQuantity)
                .avgPrice(avgPrice)
                .currentPrice(currentPrice)
                .currentValue(currentValue)
                .pnl(pnl)
                .pnlPercent(pnlPercent)
                .occurrences(occurrences)
                .build();
    }

    private void validate(
            String symbol, LocalDate startDate, LocalDate endDate, TimeFrame frequency,
            int purchaseHourUtc, BigDecimal amount, BigDecimal feePercent
    ) {
        if (symbol == null || symbol.isBlank()) {
            throw new DcaException("symbol est requis");
        }
        if (startDate == null || endDate == null) {
            throw new DcaException("startDate et endDate sont requis");
        }
        if (startDate.isAfter(endDate)) {
            throw new DcaException("startDate (" + startDate + ") doit être avant ou égal à endDate (" + endDate + ")");
        }
        if (frequency == null || !(frequency.isCalendar() || frequency == TimeFrame.D1)) {
            throw new DcaException("frequency invalide (" + frequency + ") : seules les fréquences calendaires "
                    + "(D1, W1, W2, M1, M2, M3, M6, Y1, Y3) ont un sens comme cadence DCA.");
        }
        if (purchaseHourUtc < 0 || purchaseHourUtc > 23) {
            throw new DcaException("purchaseHourUtc doit être compris entre 0 et 23 (heure UTC), reçu : " + purchaseHourUtc);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new DcaException("amount doit être strictement positif");
        }
        if (feePercent != null && (feePercent.signum() < 0 || feePercent.compareTo(BigDecimal.valueOf(100)) >= 0)) {
            throw new DcaException("feePercent doit être compris entre 0 (inclus) et 100 (exclu), reçu : " + feePercent);
        }
    }

    /**
     * Résout la source effective quand {@code source} n'est pas fourni explicitement : premier
     * candidat {@code enabled} de {@code asset_provider} par priorité pour cet asset. Si aucune
     * ligne n'existe pour ce symbole (asset pas encore migré côté {@code AssetInitializer}, cf.
     * docs/archive/etudes/etude-fallback-multi-provider-marketdata.md §3 étape 6), on conserve {@code BINANCE}
     * comme repli plutôt que de faire échouer un DCA qui fonctionnait hier. Cf. étape 8b.
     */
    private MarketDataSource resolveEffectiveSource(MarketDataSource source, String symbol) {
        if (source != null) {
            return source;
        }
        return assetProviderRepository.findByAsset_SymbolOrderByPriorityAsc(symbol).stream()
                .filter(AssetProvider::isEnabled)
                .findFirst()
                .map(AssetProvider::getSource)
                .orElse(MarketDataSource.BINANCE);
    }

    /**
     * Traduit le symbole nu de l'Asset (ex: {@code "BTC"}) en paire native de
     * {@code effectiveSource} (ex: {@code "BTCUSDT"} chez Binance) via la ligne
     * {@code asset_provider} déjà résolue par l'appelant. Repli sur {@code symbol} tel quel si
     * l'asset n'est pas encore migré dans {@code asset_provider} — comportement historique
     * (le client recevait jusqu'ici directement le symbole passé par l'appelant), pour ne pas
     * faire échouer un DCA qui fonctionnait hier. Cf. étape 8b.
     */
    private static String resolveProviderSymbol(String symbol, Optional<AssetProvider> assetProvider) {
        return assetProvider.map(AssetProvider::getProviderSymbol).orElse(symbol);
    }

    /**
     * Résout la limite d'historique (jours) depuis la même ligne {@code asset_provider} si son
     * {@code maxHorizonDays} est non nul ; sinon conserve l'ancien comportement — repli sur
     * {@link #NON_BINANCE_MAX_HORIZON_DAYS} — plutôt que de désactiver silencieusement le
     * garde-fou tant qu'{@code asset_provider} n'est pas exhaustif. N'est appelée que pour
     * {@code effectiveSource != BINANCE}.
     */
    private static long resolveMaxHorizonDays(Optional<AssetProvider> assetProvider) {
        return assetProvider.map(AssetProvider::getMaxHorizonDays)
                .filter(Objects::nonNull)
                .map(Integer::longValue)
                .orElse(NON_BINANCE_MAX_HORIZON_DAYS);
    }

    private MarketDataApiClient resolveClient(MarketDataSource source) {
        MarketDataApiClient client = clientsBySource.get(source);
        if (client == null) {
            throw new DcaException("Source de marché non supportée pour le DCA : " + source
                    + " (supportées : " + clientsBySource.keySet() + ")");
        }
        return client;
    }

    /** Cf. étude section 3 : {@code TimeFrame.addTo} préserve l'heure d'achat à chaque pas (arithmétique UTC). */
    private static List<Instant> buildSchedule(Instant first, Instant end, TimeFrame frequency) {
        List<Instant> schedule = new ArrayList<>();
        Instant current = first;
        while (!current.isAfter(end)) {
            schedule.add(current);
            current = frequency.addTo(current, 1);
        }
        return schedule;
    }

    /**
     * Récupère toute la série H1 sur [firstHour, lastHour] par blocs de {@value #CHUNK_HOURS}
     * bougies (limite par appel Binance), plutôt qu'un appel réseau par échéance (cf. étude
     * section 4). Le client injecté est déjà {@code CachingMarketDataApiClient} : les blocs déjà
     * en base ne redéclenchent aucun appel réseau.
     */
    private static TreeMap<Instant, MarketData> fetchCandleRange(
            MarketDataApiClient client, String symbol, Instant firstHour, Instant lastHour
    ) {
        TreeMap<Instant, MarketData> byHour = new TreeMap<>();
        Instant cursor = firstHour;
        Duration chunkSpan = Duration.ofHours(CHUNK_HOURS - 1L);

        while (!cursor.isAfter(lastHour)) {
            Instant chunkEnd = cursor.plus(chunkSpan);
            if (chunkEnd.isAfter(lastHour)) {
                chunkEnd = lastHour;
            }
            List<MarketData> candles = client.getCandles(symbol, TimeFrame.H1, cursor, chunkEnd, CHUNK_HOURS);
            for (MarketData candle : candles) {
                byHour.put(floorToHour(candle.getTimestamp()), candle);
            }
            cursor = chunkEnd.plusSeconds(3600);
        }
        return byHour;
    }

    /** Même mécanique que {@code TreeAnalysisFacade.extractLastPrice} : dernière bougie H1 disponible au plus tard à {@code at}. */
    private static BigDecimal fetchCurrentPrice(MarketDataApiClient client, String symbol, Instant at) {
        List<MarketData> candles = client.getCandles(symbol, TimeFrame.H1, null, at, 1);
        if (candles.isEmpty()) {
            return null;
        }
        return candles.getLast().getClose();
    }

    /** Aligne un instant sur la grille H1 (multiples de 3600s depuis epoch), cf. CachingMarketDataApiClient#floorToGrid. */
    private static Instant floorToHour(Instant instant) {
        long epochSeconds = instant.getEpochSecond();
        long flooredEpochSeconds = Math.floorDiv(epochSeconds, 3600L) * 3600L;
        return Instant.ofEpochSecond(flooredEpochSeconds);
    }
}
