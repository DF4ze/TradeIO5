package fr.ses10doigts.tradeIO5.service.tree.trend;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Canal de Donchian causal : bornes sur les {@code period} bougies précédentes, bougie courante exclue.
 * Cassure sur clôture strictement hors canal ; {@code regime} mémorise la dernière cassure.
 */
public final class DonchianCalculator {

    public record Snapshot(double upper, double lower, double middle,
                           TrendRegime breakout, TrendRegime regime) {
    }

    private DonchianCalculator() {
    }

    /**
     * @param candles bougies chronologiques
     * @return une entrée par bougie, {@code null} avant l'indice {@code period}
     */
    public static List<Snapshot> computeTimeline(List<MarketData> candles, int period) {
        if (candles == null || period <= 0) {
            throw new IllegalArgumentException("candles must not be null and period must be > 0");
        }
        int n = candles.size();
        double[] high = new double[n];
        double[] low = new double[n];
        // files monotones d'indices : tête = max (resp. min) de la fenêtre
        ArrayDeque<Integer> maxQueue = new ArrayDeque<>();
        ArrayDeque<Integer> minQueue = new ArrayDeque<>();
        List<Snapshot> timeline = new ArrayList<>(n);
        TrendRegime regime = TrendRegime.RANGE;
        int i = 0;
        for (MarketData raw : candles) {
            MarketData candle = TrendInputs.candle(raw, i);
            high[i] = TrendInputs.value(candle.getHigh(), "high", i);
            low[i] = TrendInputs.value(candle.getLow(), "low", i);
            double close = TrendInputs.value(candle.getClose(), "close", i);

            if (i < period) {
                timeline.add(null);
            } else {
                while (maxQueue.getFirst() < i - period) {
                    maxQueue.removeFirst();
                }
                while (minQueue.getFirst() < i - period) {
                    minQueue.removeFirst();
                }
                double upper = high[maxQueue.getFirst()];
                double lower = low[minQueue.getFirst()];
                TrendRegime breakout = close > upper ? TrendRegime.UP
                        : close < lower ? TrendRegime.DOWN : TrendRegime.RANGE;
                if (breakout != TrendRegime.RANGE) {
                    regime = breakout;
                }
                timeline.add(new Snapshot(upper, lower, (upper + lower) / 2, breakout, regime));
            }

            while (!maxQueue.isEmpty() && high[maxQueue.getLast()] <= high[i]) {
                maxQueue.removeLast();
            }
            maxQueue.addLast(i);
            while (!minQueue.isEmpty() && low[minQueue.getLast()] >= low[i]) {
                minQueue.removeLast();
            }
            minQueue.addLast(i);
            i++;
        }
        return timeline;
    }
}
