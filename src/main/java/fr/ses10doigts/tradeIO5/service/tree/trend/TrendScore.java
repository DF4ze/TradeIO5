package fr.ses10doigts.tradeIO5.service.tree.trend;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrDataset;
import fr.ses10doigts.tradeIO5.service.tree.strategy.impl.RegressiveTrendStrategy;

import java.util.Arrays;
import java.util.List;

/**
 * Score directionnel causal de la Trend, signé dans [-1, +1] (&gt; 0 favorise le Bull), portage de la recherche
 * ({@code tools/research/rainbow_economic_setup.py}, {@code trend_decay.py}). Indicateur, pas une probabilité ; il
 * n'intervient pas dans la confirmation. Le régime de référence est toujours le Mix <b>standard</b> de la veille
 * ({@link TrendMixCalculator.Params#defaults()}), quels que soient les réglages du preset. {@code NaN} = indisponible.
 */
public final class TrendScore {

    private static final int HORIZON = 10;
    private static final int SMOOTH = 5;

    private TrendScore() {
    }

    public static double[] compute(String asset, List<MarketData> candles) {
        int n = candles.size();
        double[] out = new double[n];
        Arrays.fill(out, Double.NaN);
        TrendMixCalculator.Params p = TrendMixCalculator.Params.defaults();
        if (n < p.warmup() || n < TrendAnalyzer.LONG_PERIOD * 2) {
            return out;
        }
        RainbowAtrDataset ds = RainbowAtrDataset.fromMarketData(candles);
        double[] atr = ds.atr(p.atrPeriod());
        TrendMixCalculator.Result mix = TrendMixCalculator.compute(candles, ds.sma(p.smaPeriod()), atr, p);
        var er = KaufmanEfficiencyRatioCalculator.computeTimeline(candles, 10);
        var don = DonchianCalculator.computeTimeline(candles, 20);
        var fast = new TrendAnalyzer().analyzeTimeline(candles, RegressiveTrendStrategy.DEFAULT_SLOPE_SCALE_FACTOR,
                RegressiveTrendStrategy.DEFAULT_WEIGHT_SHORT, RegressiveTrendStrategy.DEFAULT_WEIGHT_MEDIUM,
                RegressiveTrendStrategy.DEFAULT_WEIGHT_LONG, RegressiveTrendStrategy.DEFAULT_ALIGNMENT_ENABLED);
        int offset = n - fast.size();

        // Période de la SMA de soutien selon le sens de l'attaque : [0] = vers Bull, [1] = vers Bear.
        int[] periods = asset != null && asset.toUpperCase(java.util.Locale.ROOT).startsWith("PAXG") ? new int[]{30, 30} : new int[]{50, 30};
        double[][] means = {ds.sma(periods[0]), ds.sma(periods[1])};
        // Soutien journalier et lissé du régime opposé à l'attaque, par sens d'attaque.
        double[][] daily = new double[2][n];
        double[][] smooth = new double[2][n];
        for (int k = 0; k < 2; k++) {
            int old = k == 0 ? -1 : 1;
            int first = -1;
            for (int i = 0; i < n; i++) {
                if (Double.isNaN(means[k][i]) || Double.isNaN(atr[i])) {
                    daily[k][i] = smooth[k][i] = Double.NaN;
                    continue;
                }
                if (first < 0) {
                    first = i;
                }
                double reg = i < p.longWindow() - 1 ? 0 : mix.score()[i];
                double distance = atr[i] == 0 ? 0 : (ds.close(i) - means[k][i]) / atr[i];
                daily[k][i] = (clip(old * reg / 0.6) + clip(old * distance / 2.5)) / 2;
                int from = Math.max(first, i - SMOOTH + 1);
                double sum = 0;
                for (int j = from; j <= i; j++) {
                    sum += daily[k][j];
                }
                smooth[k][i] = sum / (i - from + 1);
            }
        }

        int start = -1; // 1re bougie du régime de référence de la veille
        for (int i = 1; i < n; i++) {
            int old = direction(mix.regime()[i - 1]);
            if (old == 0) {
                start = -1;
                continue;
            }
            if (start < 0 || direction(mix.regime()[Math.max(0, i - 2)]) != old) {
                start = i - 1;
            }
            int side = -old;
            int k = side == 1 ? 0 : 1;
            if (i < offset || Double.isNaN(smooth[k][i]) || atr[i] == 0) {
                continue;
            }
            double strength = smooth[k][i];
            double distance = side * (ds.close(i) - means[k][i]) / atr[i];
            if (distance <= 0) {
                out[i] = bounded(old * strength);
                continue;
            }
            double breakout = direction(don.get(i).breakout()) == -old ? 1 : 0;
            double pressure = 0.40 * clip(-old * fast.get(i - offset).score() / 0.5)
                    + 0.35 * clip(-old * er.get(i).signedEfficiencyRatio() / 0.5)
                    + 0.25 * breakout;
            // Clôtures adverses consécutives précédant le jour : elles font partie de l'attaque.
            int first = i;
            while (first > start && !Double.isNaN(means[k][first - 1])
                    && side * (ds.close(first - 1) - means[k][first - 1]) > 0) {
                first--;
            }
            int begin = Math.max(start, first - HORIZON);
            double prior = 0;
            int length = 0;
            for (int j = begin; j < first; j++) {
                if (!Double.isNaN(daily[k][j])) {
                    prior += daily[k][j];
                    length++;
                }
            }
            double support = strength;
            double decay = 0;
            if (length > 0) {
                prior /= length;
                decay = clip(5 * (prior - strength) / (i - first + (length + 1) / 2.0));
                support = (prior + strength) / 2;
            }
            double level = (0.5 + 0.5 * support) * (1 - decay) * (1 - pressure);
            out[i] = bounded(side * (1 - level) * Math.min(1.0, distance / 1.25));
        }
        return out;
    }

    private static double bounded(double v) {
        return Math.max(-1.0, Math.min(1.0, v));
    }

    private static double clip(double v) {
        return Math.min(1.0, Math.max(0.0, v));
    }

    private static int direction(TrendRegime r) {
        return r == TrendRegime.UP ? 1 : r == TrendRegime.DOWN ? -1 : 0;
    }
}
