package fr.ses10doigts.tradeIO5.service.tree.trend;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;

import java.util.ArrayList;
import java.util.List;

/**
 * Supertrend causal, ATR fourni par l'appelant (NaN autorisés avant son amorçage seulement).
 * Convention d'amorçage : au 1er ATR disponible, bandes finales = bandes brutes, {@code DOWN}, bande active = haute.
 */
public final class SupertrendCalculator {

    public record Snapshot(double upperBand, double lowerBand, double activeBand,
                           TrendRegime regime) {
    }

    private SupertrendCalculator() {
    }

    /**
     * @param candles bougies chronologiques
     * @param atr     ATR aligné sur les bougies
     * @return une entrée par bougie, {@code null} tant que l'ATR est NaN
     */
    public static List<Snapshot> computeTimeline(List<MarketData> candles, double[] atr, double multiplier) {
        if (candles == null || atr == null || atr.length != candles.size()) {
            throw new IllegalArgumentException("candles and atr must be non null and aligned");
        }
        if (!Double.isFinite(multiplier) || multiplier <= 0) {
            throw new IllegalArgumentException("multiplier must be finite and > 0");
        }
        List<Snapshot> timeline = new ArrayList<>(atr.length);
        Snapshot previous = null;
        double previousClose = 0;
        int i = 0;
        for (MarketData raw : candles) {
            MarketData candle = TrendInputs.candle(raw, i);
            double high = TrendInputs.value(candle.getHigh(), "high", i);
            double low = TrendInputs.value(candle.getLow(), "low", i);
            double close = TrendInputs.value(candle.getClose(), "close", i);
            double range = atr[i];
            if (Double.isInfinite(range) || range < 0 || (Double.isNaN(range) && previous != null)) {
                throw new IllegalArgumentException("invalid atr at " + i + " : " + range);
            }

            if (Double.isNaN(range)) {
                timeline.add(null);
            } else {
                double middle = (high + low) / 2;
                double upper = middle + multiplier * range;
                double lower = middle - multiplier * range;
                TrendRegime regime = TrendRegime.DOWN;
                if (previous != null) {
                    if (upper >= previous.upperBand() && previousClose <= previous.upperBand()) {
                        upper = previous.upperBand();
                    }
                    if (lower <= previous.lowerBand() && previousClose >= previous.lowerBand()) {
                        lower = previous.lowerBand();
                    }
                    if (previous.regime() == TrendRegime.DOWN) {
                        regime = close > upper ? TrendRegime.UP : TrendRegime.DOWN;
                    } else {
                        regime = close < lower ? TrendRegime.DOWN : TrendRegime.UP;
                    }
                }
                previous = new Snapshot(upper, lower, regime == TrendRegime.UP ? lower : upper, regime);
                timeline.add(previous);
            }
            previousClose = close;
            i++;
        }
        return timeline;
    }
}
