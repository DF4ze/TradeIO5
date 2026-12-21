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

class KaufmanEfficiencyRatioCalculatorTest {

    private static List<MarketData> bars(double... closes) {
        List<MarketData> out = new ArrayList<>();
        for (double c : closes) {
            out.add(MarketData.builder().close(BigDecimal.valueOf(c)).build());
        }
        return out;
    }

    private static KaufmanEfficiencyRatioCalculator.Snapshot last(int period, double... closes) {
        return KaufmanEfficiencyRatioCalculator.computeTimeline(bars(closes), period).getLast();
    }

    @Test
    void monotonicSeries() {
        assertEquals(new KaufmanEfficiencyRatioCalculator.Snapshot(1, 1, 3, 3), last(3, 1, 2, 3, 4));
        assertEquals(new KaufmanEfficiencyRatioCalculator.Snapshot(1, -1, -3, 3), last(3, 4, 3, 2, 1));
    }

    @Test
    void noisySeriesAndFirstIndex() {
        List<KaufmanEfficiencyRatioCalculator.Snapshot> t =
                KaufmanEfficiencyRatioCalculator.computeTimeline(bars(100, 108, 97, 112, 102, 110), 5);
        assertEquals(6, t.size());
        assertNull(t.get(4));
        assertEquals(10, t.getLast().netChange(), 1e-12);
        assertEquals(52, t.getLast().pathLength(), 1e-12);
        assertEquals(10.0 / 52, t.getLast().efficiencyRatio(), 1e-12);
        assertEquals(10.0 / 52, t.getLast().signedEfficiencyRatio(), 1e-12);
    }

    @Test
    void roundTripAndWindowBecomingFlat() {
        assertEquals(new KaufmanEfficiencyRatioCalculator.Snapshot(0, 0, 0, 10), last(2, 10, 15, 10));
        assertEquals(new KaufmanEfficiencyRatioCalculator.Snapshot(0, 0, 0, 0),
                last(3, 0.1, 1e9, 0.3, 0.7, 0.7, 0.7, 0.7));
    }

    @Test
    void shortSeries() {
        assertTrue(KaufmanEfficiencyRatioCalculator.computeTimeline(List.of(), 2).isEmpty());
        assertEquals(Arrays.asList(null, null),
                KaufmanEfficiencyRatioCalculator.computeTimeline(bars(1, 2), 2));
    }

    @Test
    void futureBarsDoNotChangeThePast() {
        assertEquals(KaufmanEfficiencyRatioCalculator.computeTimeline(bars(1, 3, 2, 5), 2),
                KaufmanEfficiencyRatioCalculator.computeTimeline(bars(1, 3, 2, 5, 900, 1), 2).subList(0, 4));
    }

    @Test
    void invalidArguments() {
        assertThrows(IllegalArgumentException.class,
                () -> KaufmanEfficiencyRatioCalculator.computeTimeline(null, 2));
        assertThrows(IllegalArgumentException.class,
                () -> KaufmanEfficiencyRatioCalculator.computeTimeline(bars(1), 0));
        assertThrows(IllegalArgumentException.class,
                () -> KaufmanEfficiencyRatioCalculator.computeTimeline(Arrays.asList((MarketData) null), 2));
        assertThrows(IllegalArgumentException.class,
                () -> KaufmanEfficiencyRatioCalculator.computeTimeline(List.of(MarketData.builder().build()), 2));
    }
}
