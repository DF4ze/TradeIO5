package fr.ses10doigts.tradeIO5.service.market.dataset;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketDataset;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Série D1 native d'un actif et provenance réelle des bougies.
 *
 * @param source          exchange réellement interrogé
 * @param providerSymbol  paire chez cet exchange (ex : {@code PAXGUSD})
 * @param substituted     {@code true} si une source était demandée mais que la série vient d'une AUTRE (fallback)
 * @param completedBefore horodatage de la première bougie du provider quand les bougies ANTÉRIEURES ont été complétées chez Binance
 *                        (historique trop court) ; nul sinon
 */
public record DailyDataset(MarketDataset dataset, MarketDataSource source, String providerSymbol, boolean substituted,
                           Instant completedBefore) {

    /** Série sans complément Binance. */
    public DailyDataset(MarketDataset dataset, MarketDataSource source, String providerSymbol, boolean substituted) {
        this(dataset, source, providerSymbol, substituted, null);
    }

    /**
     * Dernier jour (UTC) dont les bougies ne viennent pas du provider demandé : toute la série si elle est substituée, sinon la zone
     * complétée chez Binance (jours antérieurs à la première bougie du provider) ; nul si toutes les bougies sont d'origine.
     */
    public LocalDate foreignUntil() {
        List<MarketData> candles = dataset == null ? null : dataset.getMarketDatas();
        if (candles == null || candles.isEmpty()) {
            return null;
        }
        if (substituted) {
            return candles.getLast().getTimestamp().atOffset(ZoneOffset.UTC).toLocalDate();
        }
        return completedBefore == null ? null : completedBefore.atOffset(ZoneOffset.UTC).toLocalDate().minusDays(1);
    }
}
