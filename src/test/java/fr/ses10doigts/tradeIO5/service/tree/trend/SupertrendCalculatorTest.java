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

class SupertrendCalculatorTest {

    /** Bougies sans amplitude : milieu = clôture. */
    private static List<MarketData> bars(double... closes) {
        List<MarketData> out = new ArrayList<>();
        for (double c : closes) {
            BigDecimal v = BigDecimal.valueOf(c);
            out.add(MarketData.builder().high(v).low(v).close(v).build());
        }
        return out;
    }

    private static SupertrendCalculator.Snapshot snap(double up, double low, double active, TrendRegime regime) {
        return new SupertrendCalculator.Snapshot(up, low, active, regime);
    }

    private static double[] constant(int n, double value) {
        double[] atr = new double[n];
        Arrays.fill(atr, value);
        return atr;
    }

    @Test
    void seedAndBothReversals() {
        List<SupertrendCalculator.Snapshot> t =
                SupertrendCalculator.computeTimeline(bars(10, 12, 12, 10), constant(4, 1), 1);
        assertEquals(List.of(
                snap(11, 9, 11, TrendRegime.DOWN),
                snap(11, 11, 11, TrendRegime.UP),
                snap(13, 11, 11, TrendRegime.UP),
                snap(11, 11, 11, TrendRegime.DOWN)), t);
    }

    @Test
    void movingBandsAndCloseEqualToBand() {
        List<SupertrendCalculator.Snapshot> t =
                SupertrendCalculator.computeTimeline(bars(20, 18, 19, 25, 24, 23), constant(6, 1), 1);
        assertEquals(List.of(
                snap(21, 19, 21, TrendRegime.DOWN),
                snap(19, 19, 19, TrendRegime.DOWN),
                snap(19, 18, 19, TrendRegime.DOWN),
                snap(19, 24, 24, TrendRegime.UP),
                snap(25, 24, 24, TrendRegime.UP),
                snap(24, 24, 24, TrendRegime.DOWN)), t);
    }

    @Test
    void zeroAtrAndNanPrefix() {
        double[] atr = {Double.NaN, 0, 0, 0};
        List<SupertrendCalculator.Snapshot> t = SupertrendCalculator.computeTimeline(bars(1, 10, 11, 9), atr, 3);
        assertNull(t.getFirst());
        assertEquals(List.of(
                snap(10, 10, 10, TrendRegime.DOWN),
                snap(10, 11, 11, TrendRegime.UP),
                snap(9, 11, 9, TrendRegime.DOWN)), t.subList(1, 4));
    }

    @Test
    void shortAndFlatSeries() {
        assertTrue(SupertrendCalculator.computeTimeline(List.of(), new double[0], 3).isEmpty());
        assertEquals(Arrays.asList(null, null),
                SupertrendCalculator.computeTimeline(bars(1, 2), constant(2, Double.NaN), 3));
        assertEquals(snap(5, 5, 5, TrendRegime.DOWN),
                SupertrendCalculator.computeTimeline(bars(5, 5, 5), constant(3, 0), 3).getLast());
    }

    @Test
    void futureBarsDoNotChangeThePast() {
        double[] atr = constant(6, 1);
        assertEquals(SupertrendCalculator.computeTimeline(bars(10, 12, 12, 10), Arrays.copyOf(atr, 4), 1),
                SupertrendCalculator.computeTimeline(bars(10, 12, 12, 10, 500, 1), atr, 1).subList(0, 4));
    }

    @Test
    void invalidArguments() {
        List<MarketData> c = bars(1, 2);
        double[] ok = constant(2, 1);
        assertInvalid(null, ok, 1);
        assertInvalid(c, null, 1);
        assertInvalid(c, constant(1, 1), 1);
        assertInvalid(c, ok, 0);
        assertInvalid(c, ok, Double.NaN);
        assertInvalid(c, ok, Double.POSITIVE_INFINITY);
        assertInvalid(c, new double[]{1, Double.NaN}, 1);
        assertInvalid(c, new double[]{-1, 1}, 1);
        assertInvalid(c, new double[]{Double.POSITIVE_INFINITY, 1}, 1);
        assertInvalid(List.of(MarketData.builder().build()), constant(1, 1), 1);
    }

    private static void assertInvalid(List<MarketData> candles, double[] atr, double multiplier) {
        assertThrows(IllegalArgumentException.class,
                () -> SupertrendCalculator.computeTimeline(candles, atr, multiplier));
    }
}
