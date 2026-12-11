package fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata;

import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;

/**
 * Plafonds d'API par exchange pour les bougies, en un seul endroit (ne pas les recopier dans les
 * clients). Un client dont le plafond est inférieur à la plage demandée doit paginer
 * (cf. {@link CandlePaginator}).
 */
public final class MarketDataProviderLimits {

    /** Binance {@code GET /api/v3/klines} : 1000 bougies max par appel (poids 2). */
    public static final int BINANCE_KLINES_PAGE_SIZE = 1000;

    /** Kraken {@code /public/OHLC} : seules les 720 dernières bougies sont servies, non paginable. */
    public static final int KRAKEN_OHLC_MAX = 720;

    /** Horizon (jours) des bougies H1 d'une ligne {@code asset_provider} Kraken : 720 H1 = 30 j, 25 j de marge. */
    public static final Integer KRAKEN_H1_MAX_HORIZON_DAYS = 25;

    /** OKX {@code /market/candles} (fenêtre récente) : ~300 bougies max. */
    public static final int OKX_RECENT_CANDLES_MAX = 300;

    /** OKX {@code /market/history-candles} : 100 bougies max par page. */
    public static final int OKX_HISTORY_PAGE_SIZE = 100;

    /** Revolut X {@code GET /1.0/public/candles/{symbol}} : 1000 bougies max par appel. */
    public static final int REVOLUT_X_CANDLES_PAGE_SIZE = 1000;

    /** Revolut X candles publiques : 1 requête/seconde (1 jeton/s, 1 jeton par requête) ; marge incluse. */
    public static final long REVOLUT_X_PAGE_PAUSE_MILLIS = 1100;

    /** Bitvavo {@code GET /{market}/candles} : 1440 bougies max par appel (poids 1, 1000 de poids par minute). */
    public static final int BITVAVO_CANDLES_PAGE_SIZE = 1440;

    /** Gate EU {@code GET /spot/candlesticks} : 1000 points max par fenêtre {@code from}/{@code to}. */
    public static final int GATE_EU_CANDLES_PAGE_SIZE = 1000;

    /** Garde-fou : nombre max d'appels réseau d'une même pagination (200 x 1000 H1 > capacité du Bucket). */
    public static final int MAX_PAGES_PER_FETCH = 200;

    /** Espacement entre deux pages d'une même pagination, pour ménager le rate limit. */
    public static final long PAGE_PAUSE_MILLIS = 150;

    /**
     * Profondeur D1 demandée par la simulation de l'Espace Expert : le maximum que les providers savent servir (Binance par
     * pagination complète, cache DB), l'ATH et l'automate To the moon exigeant tout l'historique. Constante unique.
     */
    public static final int MAX_D1_HISTORY_CANDLES = 5000;

    /** Profondeur D1 maximale réellement servie par une source (Kraken plafonné à {@link #KRAKEN_OHLC_MAX}, les autres paginent). */
    public static int maxD1Candles(MarketDataSource source) {
        return source == MarketDataSource.KRAKEN ? KRAKEN_OHLC_MAX : MAX_D1_HISTORY_CANDLES;
    }

    /**
     * Fenêtre D1 (jours) du signal live (limite native Kraken).
     */
    public static final int D1_SIGNAL_WINDOW_CANDLES = KRAKEN_OHLC_MAX;

    private MarketDataProviderLimits() {
    }
}
