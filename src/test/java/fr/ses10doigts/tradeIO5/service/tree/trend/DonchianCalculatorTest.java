package fr.ses10doigts.tradeIO5.service.tree.trend;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DonchianCalculatorTest {

    private static MarketData bar(double high, double low, double close) {
        return MarketData.builder().high(BigDecimal.valueOf(high)).low(BigDecimal.valueOf(low))
                .close(BigDecimal.valueOf(close)).build();
    }

    private final List<MarketData> candles = List.of(
            bar(10, 8, 9), bar(12, 9, 11), bar(15, 10, 13), bar(16, 12, 14),
            bar(16, 13, 16), bar(14, 11, 12), bar(13, 9, 10));

    @Test
    void channelExcludesCurrentBarAndKeepsState() {
        List<DonchianCalculator.Snapshot> t = DonchianCalculator.computeTimeline(candles, 2);
        assertEquals(candles.size(), t.size());
        assertNull(t.get(0));
        assertNull(t.get(1));
        assertEquals(new DonchianCalculator.Snapshot(12, 8, 10, TrendRegime.UP, TrendRegime.UP), t.get(2));
        // mèche sans cassure
        assertEquals(new DonchianCalculator.Snapshot(15, 9, 12, TrendRegime.RANGE, TrendRegime.UP), t.get(3));
        // égalités borne haute puis basse
        assertEquals(new DonchianCalculator.Snapshot(16, 10, 13, TrendRegime.RANGE, TrendRegime.UP), t.get(4));
        assertEquals(new DonchianCalculator.Snapshot(16, 12, 14, TrendRegime.RANGE, TrendRegime.UP), t.get(5));
        assertEquals(new DonchianCalculator.Snapshot(16, 11, 13.5, TrendRegime.DOWN, TrendRegime.DOWN), t.get(6));
    }

    @Test
    void consecutiveBreakouts() {
        List<DonchianCalculator.Snapshot> t = DonchianCalculator.computeTimeline(
                List.of(bar(10, 8, 9), bar(12, 9, 11), bar(15, 10, 13), bar(18, 12, 17)), 2);
        assertEquals(TrendRegime.UP, t.get(2).breakout());
        assertEquals(TrendRegime.UP, t.get(3).breakout());
    }

    @Test
    void shortAndFlatSeries() {
        assertTrue(DonchianCalculator.computeTimeline(List.of(), 2).isEmpty());
        assertEquals(Arrays.asList(null, null), DonchianCalculator.computeTimeline(candles.subList(0, 2), 2));
        List<MarketData> flat = List.of(bar(5, 5, 5), bar(5, 5, 5), bar(5, 5, 5));
        assertEquals(new DonchianCalculator.Snapshot(5, 5, 5, TrendRegime.RANGE, TrendRegime.RANGE),
                DonchianCalculator.computeTimeline(flat, 2).getLast());
    }

    @Test
    void futureBarsDoNotChangeThePast() {
        List<MarketData> extended = new ArrayList<>(candles);
        extended.add(bar(1000, 1, 900));
        extended.add(bar(2, 1, 1));
        assertEquals(DonchianCalculator.computeTimeline(candles, 2),
                DonchianCalculator.computeTimeline(extended, 2).subList(0, candles.size()));
    }

    @Test
    void invalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> DonchianCalculator.computeTimeline(null, 2));
        assertThrows(IllegalArgumentException.class, () -> DonchianCalculator.computeTimeline(candles, 0));
        assertThrows(IllegalArgumentException.class,
                () -> DonchianCalculator.computeTimeline(Arrays.asList((MarketData) null), 2));
        assertThrows(IllegalArgumentException.class,
                () -> DonchianCalculator.computeTimeline(List.of(MarketData.builder().build()), 2));
    }
}
