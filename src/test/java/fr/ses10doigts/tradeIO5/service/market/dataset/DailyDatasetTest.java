package fr.ses10doigts.tradeIO5.service.market.dataset;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketDataset;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("DailyDataset - zone de bougies d'un autre provider")
class DailyDatasetTest {

    private static MarketDataset series(String... days) {
        return MarketDataset.builder().marketDatas(java.util.Arrays.stream(days)
                .map(d -> MarketData.builder().timestamp(Instant.parse(d + "T00:00:00Z")).build()).toList()).build();
    }

    @Test
    @DisplayName("Série d'origine : rien à griser")
    void original() {
        assertNull(new DailyDataset(series("2026-10-11", "2026-10-12"), MarketDataSource.KRAKEN, "X", false).foreignUntil());
    }

    @Test
    @DisplayName("Substitution totale : tout est étranger jusqu'à la dernière bougie")
    void substituted() {
        assertEquals(LocalDate.parse("2026-10-12"),
                new DailyDataset(series("2026-10-11", "2026-10-12"), MarketDataSource.BINANCE, "X", true).foreignUntil());
    }

    @Test
    @DisplayName("Tête complétée chez Binance : étranger jusqu'à la veille de la 1re bougie du provider")
    void completedHead() {
        assertEquals(LocalDate.parse("2026-10-11"), new DailyDataset(series("2026-10-10", "2026-10-12"), MarketDataSource.KRAKEN, "X", false,
                Instant.parse("2026-10-12T00:00:00Z")).foreignUntil());
    }

    @Test
    @DisplayName("Série vide : rien")
    void empty() {
        assertNull(new DailyDataset(series(), MarketDataSource.BINANCE, "X", true).foreignUntil());
    }
}
