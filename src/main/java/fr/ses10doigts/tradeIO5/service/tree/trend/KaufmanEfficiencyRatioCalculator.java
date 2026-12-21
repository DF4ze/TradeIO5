package fr.ses10doigts.tradeIO5.service.tree.trend;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;

import java.util.ArrayList;
import java.util.List;

/**
 * Efficiency Ratio de Kaufman (sans KAMA), version non signée et signée.
 * La somme des déplacements est recalculée sur chaque fenêtre ({@code O(n × period)}) : aucune dérive de somme
 * glissante, une fenêtre plate donne exactement 0.
 */
public final class KaufmanEfficiencyRatioCalculator {

    public record Snapshot(double efficiencyRatio, double signedEfficiencyRatio,
                           double netChange, double pathLength) {
    }

    private KaufmanEfficiencyRatioCalculator() {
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
        double[] close = new double[n];
        List<Snapshot> timeline = new ArrayList<>(n);
        int i = 0;
        for (MarketData raw : candles) {
            close[i] = TrendInputs.value(TrendInputs.candle(raw, i).getClose(), "close", i);
            if (i < period) {
                timeline.add(null);
            } else {
                double path = 0;
                for (int j = i - period + 1; j <= i; j++) {
                    path += Math.abs(close[j] - close[j - 1]);
                }
                double net = close[i] - close[i - period];
                // borne les écarts d'arrondi d'une fenêtre monotone
                double signed = path == 0 ? 0 : Math.max(-1, Math.min(1, net / path));
                timeline.add(new Snapshot(Math.abs(signed), signed, net, path));
            }
            i++;
        }
        return timeline;
    }
}
