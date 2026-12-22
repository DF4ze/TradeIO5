package fr.ses10doigts.tradeIO5.service.dca.atr;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.service.tree.strategy.impl.RegressiveTrendStrategy;
import fr.ses10doigts.tradeIO5.service.tree.trend.DonchianCalculator;
import fr.ses10doigts.tradeIO5.service.tree.trend.KaufmanEfficiencyRatioCalculator;
import fr.ses10doigts.tradeIO5.service.tree.trend.SupertrendCalculator;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendAnalyzer;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendMixCalculator;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendRegime;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendState;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Export D1 hors ligne pour tools/research/trend_timing.py. Les repères externes et
 * rétrospectifs ne sont jamais accessibles aux candidats. Aucun appel au moteur live.
 */
class TrendTimingExportTest {
    private static final Path INPUT = Path.of("tools/rainbow-replay/data");
    private static final Path OUTPUT = Path.of("target/trend-timing");
    private static final LocalDate START = LocalDate.of(2021, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 9, 23);
    private static final double ER_MIN = 0.25;
    private static final int ST_PERIOD = 10;
    private static final List<Integer> BAND_PERIODS = List.of(30, 50, 75, 100);

    // Deux déclencheurs indépendants. Des bascules contradictoires simultanées
    // laissent la direction précédente inchangée.
    private static final class Asymmetric {
        private int current;
        private int previousBull;
        private int previousBear;

        int advance(int bull, int bear, int initial) {
            boolean up = bull == 1 && previousBull == -1;
            boolean down = bear == -1 && previousBear == 1;
            previousBull = bull;
            previousBear = bear;
            if (up != down) {
                current = up ? 1 : -1;
            } else if (current == 0) {
                current = initial;
            }
            return current;
        }
    }

    private static LocalDate day(MarketData bar) {
        return bar.getTimestamp().atZone(ZoneOffset.UTC).toLocalDate();
    }

    private static int direction(TrendRegime regime) {
        return switch (regime) {
            case UP -> 1;
            case DOWN -> -1;
            case RANGE -> 0;
        };
    }

    // Export séparé pour le test de la confirmation variable. Les références
    // Java à durée fixe contrôlent la reproduction du Mix sur chaque bougie.
    private static void exportMixInputs(String asset, List<MarketData> data) throws IOException {
        var ds = RainbowAtrDataset.fromMarketData(data);
        var p = TrendMixCalculator.Params.defaults();
        var sma = ds.sma(p.smaPeriod());
        var atr = ds.atr(p.atrPeriod());
        var mix = TrendMixCalculator.compute(data, sma, atr, p);
        var fixed = new ArrayList<TrendRegime[]>();
        var header = new StringBuilder("date,score,priceInAtr,er10Signed,fastScore,breakout,SMA,enter,exit,"
                + "lowInAtr,k,confirm");
        assertTrue(p.wickDown() && !p.wickUp(), "Le test SMA attend mèche basse et clôture haute");
        var periods = List.of(50, 75);
        var shorter = new ArrayList<TrendRegime[]>();
        for (int period : periods) {
            var param = new TrendMixCalculator.Params(p.shortWindow(), p.mediumWindow(), p.longWindow(),
                    p.slopeScale(), p.enter(), p.exit(), p.confirm(), period, p.atrPeriod(),
                    p.atrMultiplier(), p.wickDown(), p.wickUp());
            shorter.add(TrendMixCalculator.compute(data, ds.sma(period), atr, param).regime());
            header.append(",close").append(period).append(",low").append(period).append(",mix").append(period);
        }
        for (int days : List.of(1, 3, 5, p.confirm())) {
            var param = new TrendMixCalculator.Params(p.shortWindow(), p.mediumWindow(), p.longWindow(),
                    p.slopeScale(), p.enter(), p.exit(), days, p.smaPeriod(), p.atrPeriod(),
                    p.atrMultiplier(), p.wickDown(), p.wickUp());
            fixed.add(TrendMixCalculator.compute(data, sma, atr, param).regime());
            header.append(",ref").append(days);
        }
        var er = KaufmanEfficiencyRatioCalculator.computeTimeline(data, 10);
        var don = DonchianCalculator.computeTimeline(data, 20);
        var fast = fastTimeline(data);
        int offset = data.size() - fast.size();
        var rows = new ArrayList<String>();
        rows.add(header.toString());
        for (int i = BAND_PERIODS.getFirst() - 1; i < data.size(); i++) {
            double delta = Double.isNaN(sma[i]) || atr[i] == 0 ? 0 : (ds.close(i) - sma[i]) / atr[i];
            var row = new StringBuilder(day(data.get(i)).toString())
                    .append(',').append(i < p.longWindow() - 1 ? 0 : mix.score()[i]).append(',').append(delta)
                    .append(',').append(er.get(i).signedEfficiencyRatio())
                    .append(',').append(fast.get(i - offset).score())
                    .append(',').append(direction(don.get(i).breakout()))
                    .append(',').append(mix.sma()[i] == null ? 0 : direction(mix.sma()[i]))
                    .append(',').append(p.enter()).append(',').append(p.exit())
                    .append(',').append(Double.isNaN(sma[i]) ? "" : (ds.low(i) - sma[i]) / atr[i])
                    .append(',').append(p.atrMultiplier()).append(',').append(p.confirm());
            for (int j = 0; j < periods.size(); j++) {
                double mean = ds.sma(periods.get(j))[i];
                var reference = shorter.get(j)[i];
                row.append(',').append(Double.isNaN(mean) ? "" : (ds.close(i) - mean) / atr[i])
                        .append(',').append(Double.isNaN(mean) ? "" : (ds.low(i) - mean) / atr[i])
                        .append(',').append(reference == null ? "" : direction(reference));
            }
            for (var regime : fixed) {
                row.append(',').append(regime[i] == null ? "" : direction(regime[i]));
            }
            rows.add(row.toString());
        }
        Files.write(OUTPUT.resolve("mix-inputs-" + asset + ".csv"), rows);
    }

    private static List<TrendState> fastTimeline(List<MarketData> data) {
        return new TrendAnalyzer().analyzeTimeline(data,
                RegressiveTrendStrategy.DEFAULT_SLOPE_SCALE_FACTOR,
                RegressiveTrendStrategy.DEFAULT_WEIGHT_SHORT, RegressiveTrendStrategy.DEFAULT_WEIGHT_MEDIUM,
                RegressiveTrendStrategy.DEFAULT_WEIGHT_LONG, RegressiveTrendStrategy.DEFAULT_ALIGNMENT_ENABLED);
    }

    // Références de parité : mêmes fenêtres en Bull et Bear, quatre choix de mèches.
    private static void exportBands(String asset, List<MarketData> data) throws IOException {
        var ds = RainbowAtrDataset.fromMarketData(data);
        var p = TrendMixCalculator.Params.defaults();
        double[] atr = ds.atr(p.atrPeriod());
        var header = new StringBuilder("date,close,high,low,atr,regression");
        var controlNames = new StringBuilder();
        var means = new ArrayList<double[]>();
        var controls = new ArrayList<TrendRegime[]>();
        TrendRegime[] reg = null;
        for (int period : BAND_PERIODS) {
            double[] mean = ds.sma(period);
            means.add(mean);
            header.append(",sma").append(period);
            for (String mode : List.of("CC", "CL", "HC", "HL")) {
                var param = new TrendMixCalculator.Params(p.shortWindow(), p.mediumWindow(), p.longWindow(),
                        p.slopeScale(), p.enter(), p.exit(), p.confirm(), period, p.atrPeriod(),
                        p.atrMultiplier(), mode.endsWith("L"), mode.startsWith("H"));
                var result = TrendMixCalculator.compute(data, mean, atr, param);
                if (reg == null) {
                    reg = result.regression();
                }
                controls.add(result.regime());
                controlNames.append(",ref").append(period).append(mode);
            }
        }
        var rows = new ArrayList<String>();
        rows.add(header.append(controlNames).toString());
        for (int i = BAND_PERIODS.getFirst() - 1; i < data.size(); i++) {
            var row = new StringBuilder(day(data.get(i)).toString())
                    .append(',').append(ds.close(i)).append(',').append(ds.high(i))
                    .append(',').append(ds.low(i)).append(',').append(atr[i])
                    .append(',').append(reg[i] == null ? 0 : direction(reg[i]));
            for (double[] mean : means) {
                row.append(',').append(Double.isNaN(mean[i]) ? "" : mean[i]);
            }
            for (var control : controls) {
                row.append(',').append(control[i] == null ? "" : direction(control[i]));
            }
            rows.add(row.toString());
        }
        Files.write(OUTPUT.resolve("bands-" + asset + ".csv"), rows);
    }

    private static List<String> export(List<MarketData> data) {
        var ds = RainbowAtrDataset.fromMarketData(data);
        var p = TrendMixCalculator.Params.defaults();
        double[] sma = ds.sma(p.smaPeriod());
        double[] atr = ds.atr(p.atrPeriod());
        var mix = TrendMixCalculator.compute(data, sma, atr, p);
        var noWick = new TrendMixCalculator.Params(p.shortWindow(), p.mediumWindow(), p.longWindow(),
                p.slopeScale(), p.enter(), p.exit(), p.confirm(), p.smaPeriod(), p.atrPeriod(),
                p.atrMultiplier(), false, false);
        var mixClose = TrendMixCalculator.compute(data, sma, atr, noWick);
        var st = SupertrendCalculator.computeTimeline(data, ds.atr(ST_PERIOD), 3);
        var st2 = SupertrendCalculator.computeTimeline(data, ds.atr(ST_PERIOD), 2);
        var st4 = SupertrendCalculator.computeTimeline(data, ds.atr(ST_PERIOD), 4);
        var erSt = new Asymmetric();
        var stEr = new Asymmetric();
        var erMix = new Asymmetric();
        var mixEr = new Asymmetric();
        var don = DonchianCalculator.computeTimeline(data, 20);
        var er = KaufmanEfficiencyRatioCalculator.computeTimeline(data, 10);
        var fast = fastTimeline(data);
        int offset = data.size() - fast.size();
        assertEquals(TrendAnalyzer.LONG_PERIOD - 1, offset);
        int[] base = TrendMixKpi.directions(mix.regime(), data.size() - 1);
        var rows = new ArrayList<String>();
        rows.add("date,close,score,priceInAtr,er10Signed,stDistance,donUpper,donLower,"
                + "fastScore,Mix,SMA,Supertrend,Donchian20,Majority,Impulse,Veto,Fast,FastER,FastST,"
                + "ST2,ST4,MixClose,ERupSTdown,STupERdown,ERupMixDown,MixUpERdown");
        int fastDir = 0;
        int fastER = 0;
        int fastST = 0;
        int impulse = 0;
        int veto = 0;
        boolean smaTriggered = false;
        for (int i = p.warmup() - 1; i < data.size(); i++) {
            int trend = base[i];
            int s = direction(st.get(i).regime());
            int d = direction(don.get(i).regime());
            double efficiency = er.get(i).signedEfficiencyRatio();
            var state = fast.get(i - offset);
            int raw = direction(state.regime());
            if (raw != 0) {
                fastDir = raw;
                if (raw * efficiency >= ER_MIN) {
                    fastER = raw;
                }
                if (raw == s) {
                    fastST = raw;
                }
            }
            int erStDir = erSt.advance(fastER, s, trend);
            int stErDir = stEr.advance(s, fastER, trend);
            int erMixDir = erMix.advance(fastER, trend, trend);
            int mixErDir = mixEr.advance(trend, fastER, trend);
            double delta = (ds.close(i) - sma[i]) / atr[i];
            int majority = s == d && d != 0 ? s : trend;

            // Une accélération confirmée par les trois lectures prime sur le Mix.
            // Sinon conserver l'état jusqu'à une nouvelle impulsion ou bascule Mix.
            if (s == d && d * efficiency >= ER_MIN) {
                impulse = d;
            } else if (impulse == 0 || trend != base[i - 1]) {
                impulse = trend;
            }

            // Reproduire le pilote à la même date de départ, source figée au début du conflit.
            LocalDate date = day(data.get(i));
            if (date.isBefore(START)) {
                veto = trend;
                continue;
            }
            if (base[i - 1] != trend) {
                smaTriggered = mix.source()[i] == TrendMixCalculator.Source.SMA;
            }
            double support = veto * (smaTriggered ? mix.score()[i] / p.enter() : delta / p.atrMultiplier());
            if (veto != trend && support < 1) {
                veto = trend;
            }
            int ma = direction(mix.sma()[i]);
            assertTrue(trend * s * d * ma * impulse * veto * fastDir * fastER * fastST != 0,
                    "Warmup incomplet " + date);
            rows.add(date + "," + ds.close(i) + "," + mix.score()[i] + "," + delta + "," + efficiency
                    + "," + (ds.close(i) - st.get(i).activeBand()) + "," + don.get(i).upper()
                    + "," + don.get(i).lower() + "," + state.score() + "," + trend + "," + ma + "," + s
                    + "," + d + "," + majority + "," + impulse + "," + veto + "," + fastDir
                    + "," + fastER + "," + fastST + "," + direction(st2.get(i).regime())
                    + "," + direction(st4.get(i).regime()) + "," + direction(mixClose.regime()[i])
                    + "," + erStDir + "," + stErDir + "," + erMixDir + "," + mixErDir);
        }
        return rows;
    }

    @Test
    void exportAndVerifyPastSignals() throws IOException {
        Files.createDirectories(OUTPUT);
        for (String asset : List.of("BTC", "ETH", "PAXG")) {
            var data = RainbowAtrTrendBenchMain.load(INPUT.resolve("d1_" + asset + ".csv"), asset)
                    .stream().filter(c -> !day(c).isAfter(END)).toList();
            assertEquals(END, day(data.getLast()));
            for (int i = 1; i < data.size(); i++) {
                assertEquals(day(data.get(i - 1)).plusDays(1), day(data.get(i)));
            }
            var full = export(data);
            assertEquals(END.toEpochDay() - START.toEpochDay() + 2, full.size());
            for (int cut : List.of(60, 365, 1095)) {
                var prefix = export(data.subList(0, data.size() - cut));
                assertEquals(full.subList(0, full.size() - cut), prefix);
            }
            Files.write(OUTPUT.resolve(asset + ".csv"), full);
            exportMixInputs(asset, data);
            exportBands(asset, data);
        }
    }
}
