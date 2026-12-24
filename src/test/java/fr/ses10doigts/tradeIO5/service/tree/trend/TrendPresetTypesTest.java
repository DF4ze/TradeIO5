package fr.ses10doigts.tradeIO5.service.tree.trend;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.MarketDataProviderLimits;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrDataset;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector.RangeMapping;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveTrendConfigs;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static fr.ses10doigts.tradeIO5.service.tree.trend.TrendRegime.DOWN;
import static fr.ses10doigts.tradeIO5.service.tree.trend.TrendRegime.RANGE;
import static fr.ses10doigts.tradeIO5.service.tree.trend.TrendRegime.UP;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Types de preset, confirmation Bull / Bear et parité (score, bascules) avec le rejeu figé ETH de la recherche. */
class TrendPresetTypesTest {

    private static TrendMixCalculator.Params params(TrendMixCalculator.Type type, Double bear, Double bull) {
        TrendMixCalculator.Params d = TrendMixCalculator.Params.defaults();
        return new TrendMixCalculator.Params(d.shortWindow(), d.mediumWindow(), d.longWindow(), d.slopeScale(), d.enter(),
                d.exit(), d.confirm(), d.smaPeriod(), d.atrPeriod(), d.atrMultiplier(), d.wickDown(), d.wickUp(),
                type, bear, bull, 1, 1);
    }

    private static TrendMixCalculator.Result run(List<MarketData> c, TrendMixCalculator.Params p) {
        RainbowAtrDataset ds = RainbowAtrDataset.fromMarketData(c);
        return TrendMixCalculator.compute(c, ds.sma(p.smaPeriod()), ds.atr(p.atrPeriod()), p);
    }

    private static List<String> lines(String name) throws IOException {
        try (var in = new BufferedReader(new InputStreamReader(
                TrendPresetTypesTest.class.getResourceAsStream("/trend-parity/" + name), StandardCharsets.UTF_8))) {
            return in.lines().toList();
        }
    }

    private static List<MarketData> eth() throws IOException {
        List<MarketData> out = new ArrayList<>();
        for (String line : lines("eth_d1.csv")) {
            String[] f = line.split(",");
            out.add(MarketData.builder().timeFrame(TimeFrame.D1).timestamp(Instant.ofEpochMilli(Long.parseLong(f[0])))
                    .pair("ETHUSDC").open(new BigDecimal(f[1])).high(new BigDecimal(f[2])).low(new BigDecimal(f[3]))
                    .close(new BigDecimal(f[4])).volume(BigDecimal.ZERO).build());
        }
        return out;
    }

    private static int dir(TrendRegime r) {
        return r == UP ? 1 : r == DOWN ? -1 : 0;
    }

    @Test
    void ethScoreAndRegimesMatchFrozenResearchReplay() throws IOException {
        List<MarketData> candles = eth();
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < candles.size(); i++) {
            index.put(candles.get(i).getTimestamp().atOffset(ZoneOffset.UTC).toLocalDate().toString(), i);
        }
        TrendMixCalculator.Result mix = run(candles, params(TrendMixCalculator.Type.MIX, null, null));
        TrendMixCalculator.Result asym = run(candles, params(TrendMixCalculator.Type.MIX_ASYMMETRIC, 1.25, 1.75));
        double[] score = TrendScore.compute("ETH", candles);
        int checked = 0;
        for (String line : lines("eth_expected.csv").stream().skip(1).toList()) {
            String[] f = line.split(",");
            int i = index.get(f[0]);
            assertEquals(Integer.parseInt(f[2]), dir(mix.regime()[i]), "mix " + f[0]);
            assertEquals(Integer.parseInt(f[3]), dir(asym.regime()[i]), "asym " + f[0]);
            // Le 1er jour de l'étude n'a pas de veille dans son jeu de données : non comparable.
            if (checked++ > 0) {
                assertEquals(Double.parseDouble(f[1]), score[i], 1e-6, "score " + f[0]);
            }
        }
        assertTrue(checked > 2000);
    }

    @Test
    void equalBandsReproduceTheMixAndPrefixIsStable() throws IOException {
        List<MarketData> candles = eth();
        TrendMixCalculator.Result mix = run(candles, params(TrendMixCalculator.Type.MIX, null, null));
        assertArrayEquals(mix.regime(), run(candles, params(TrendMixCalculator.Type.MIX_ASYMMETRIC, 1.25, 1.25)).regime());
        assertArrayEquals(mix.composed(), mix.regime());

        List<MarketData> prefix = candles.subList(0, candles.size() - 365);
        double[] full = TrendScore.compute("ETH", candles);
        double[] cut = TrendScore.compute("ETH", prefix);
        for (int i = 0; i < prefix.size(); i++) {
            assertEquals(full[i], cut[i], "score jour " + i);
            assertTrue(Double.isNaN(full[i]) || Math.abs(full[i]) <= 1);
        }
        assertTrue(Double.isNaN(TrendScore.compute("ETH", candles.subList(0, 50))[49]));
    }

    /** Le live ne charge que {@code D1_SIGNAL_WINDOW_CANDLES} bougies : le score doit y valoir celui de l'historique complet. */
    @Test
    void scoreOnTheLiveWindowMatchesFullHistory() throws IOException {
        List<MarketData> candles = eth();
        double[] full = TrendScore.compute("ETH", candles);
        int window = MarketDataProviderLimits.D1_SIGNAL_WINDOW_CANDLES;
        for (int end = candles.size(); end > candles.size() - 730; end--) {
            double[] live = TrendScore.compute("ETH", candles.subList(end - window, end));
            assertEquals(full[end - 1], live[window - 1], 1e-6, "score jour " + (end - 1));
        }
    }

    private static TrendMixCalculator.Params twoSma(int bearPeriod, TrendMixCalculator.SmaSet bull) {
        TrendMixCalculator.Params d = TrendMixCalculator.Params.defaults();
        return new TrendMixCalculator.Params(d.shortWindow(), d.mediumWindow(), d.longWindow(), d.slopeScale(), d.enter(),
                d.exit(), d.confirm(), bearPeriod, d.atrPeriod(), d.atrMultiplier(), d.wickDown(), d.wickUp(),
                TrendMixCalculator.Type.SMA_ONLY, 1.25, 1.25, 1, 1, 1, 1, true, bull, null);
    }

    private static TrendMixCalculator.SmaSet set(int period) {
        TrendMixCalculator.Params d = TrendMixCalculator.Params.defaults();
        return new TrendMixCalculator.SmaSet(period, d.atrPeriod(), 1.25, 1.25, d.wickDown(), d.wickUp(), 1, 1);
    }

    private static TrendMixCalculator.Result runTwo(List<MarketData> c, TrendMixCalculator.Params p) {
        RainbowAtrDataset ds = RainbowAtrDataset.fromMarketData(c);
        return TrendMixCalculator.compute(c, ds::sma, ds::atr, p);
    }

    @Test
    void twoIdenticalSetsReproduceOneSma() throws IOException {
        List<MarketData> candles = eth();
        TrendMixCalculator.Params one = params(TrendMixCalculator.Type.SMA_ONLY, 1.25, 1.25);
        assertArrayEquals(run(candles, one).regime(), runTwo(candles, twoSma(one.smaPeriod(), set(one.smaPeriod()))).regime());
    }

    @Test
    void theSetOfTheDayBeforeRegimeDrivesTheSignal() throws IOException {
        List<MarketData> candles = eth();
        TrendMixCalculator.Params p = twoSma(150, set(50));
        RainbowAtrDataset ds = RainbowAtrDataset.fromMarketData(candles);
        TrendMixCalculator.Result r = runTwo(candles, p);
        double[] atr = ds.atr(p.atrPeriod());

        for (int i = p.warmup(); i < candles.size(); i++) {
            boolean bull = r.regime()[i - 1] == UP;
            assertEquals(bull, r.bullActive()[i], "jeu actif jour " + i);
            if (r.regime()[i] != r.regime()[i - 1] && r.regime()[i - 1] != RANGE) {
                double mean = ds.sma(bull ? 50 : 150)[i];
                if (bull) {
                    assertTrue(candles.get(i).getLow().doubleValue() < mean - 1.25 * atr[i], "sortie Bull jour " + i);
                } else {
                    assertTrue(candles.get(i).getClose().doubleValue() > mean + 1.25 * atr[i], "sortie Bear jour " + i);
                }
            }
        }
    }

    @Test
    void agreeingSmaNeverSwitchesAgainstTheOtherOne() throws IOException {
        List<MarketData> candles = eth();
        TrendMixCalculator.Params p = twoSma(100, set(50));
        TrendMixCalculator.Params agree = new TrendMixCalculator.Params(p.shortWindow(), p.mediumWindow(), p.longWindow(),
                p.slopeScale(), p.enter(), p.exit(), p.confirm(), p.smaPeriod(), p.atrPeriod(), p.atrMultiplier(),
                p.wickDown(), p.wickUp(), p.type(), 1.25, 1.25, 1, 1, 1, 1, true, p.bull(), true);
        RainbowAtrDataset ds = RainbowAtrDataset.fromMarketData(candles);
        TrendMixCalculator.Result r = runTwo(candles, agree);
        double[] atr = ds.atr(p.atrPeriod());

        for (int i = p.warmup(); i < candles.size(); i++) {
            if (r.regime()[i] == r.regime()[i - 1] || r.regime()[i - 1] == RANGE) {
                continue;
            }
            double close = candles.get(i).getClose().doubleValue();
            double low = candles.get(i).getLow().doubleValue();
            double slow = ds.sma(100)[i];
            double fast = ds.sma(50)[i];
            double high = candles.get(i).getHigh().doubleValue();
            double k = 1.25 * atr[i];
            if (r.regime()[i] == UP) {
                assertTrue(close > slow + k, "le jeu Bear actif décide, jour " + i);
                assertTrue(low >= fast - k || high > fast + k, "veto de l'autre SMA, jour " + i);
            } else {
                assertTrue(low < fast - k, "le jeu Bull actif décide, jour " + i);
                assertTrue(close <= slow + k || low < slow - k, "veto de l'autre SMA, jour " + i);
            }
        }
    }

    @Test
    void agreeingIdenticalSetsReproduceOneSma() throws IOException {
        List<MarketData> candles = eth();
        TrendMixCalculator.Params one = params(TrendMixCalculator.Type.SMA_ONLY, 1.25, 1.25);
        TrendMixCalculator.Params p = twoSma(one.smaPeriod(), set(one.smaPeriod()));
        TrendMixCalculator.Params agree = new TrendMixCalculator.Params(p.shortWindow(), p.mediumWindow(), p.longWindow(),
                p.slopeScale(), p.enter(), p.exit(), p.confirm(), p.smaPeriod(), p.atrPeriod(), p.atrMultiplier(),
                p.wickDown(), p.wickUp(), p.type(), 1.25, 1.25, 1, 1, 1, 1, true, p.bull(), true);
        assertArrayEquals(run(candles, one).regime(), runTwo(candles, agree).regime());
    }

    @Test
    void twoSmaDefaultsToACopyAndValidatesTheBullSet() {
        TrendMixCalculator.SmaSet copy = set(150);
        assertEquals(new TrendMixCalculator.SmaSet(150, copy.atrPeriod(), 1.25, 1.25, copy.wickDown(), copy.wickDown(), 1, 1),
                twoSma(150, null).bull());
        // Borne opposée = miroir de la borne de sortie, dans chaque jeu (la saisie masquée est ignorée).
        TrendMixCalculator.Params mirrored = twoSma(150,
                new TrendMixCalculator.SmaSet(50, copy.atrPeriod(), 2.0, 9.0, true, false, 1, 1));
        assertEquals(new TrendMixCalculator.SmaSet(50, copy.atrPeriod(), 2.0, 2.0, true, true, 1, 1), mirrored.bull());
        assertEquals(mirrored.bullK(), mirrored.bearK());
        assertEquals(mirrored.wickUp(), mirrored.wickDown());
        assertEquals(150, twoSma(150, set(50)).warmup());
        assertTrue(RainbowLiveTrendConfigs.trendErrors(twoSma(150, set(50))).isEmpty());
        assertTrue(RainbowLiveTrendConfigs.trendErrors(twoSma(150, set(1))).containsKey("bull.smaPeriod"));
    }

    @Test
    void bullNeedsTwoClosesAndBearIsImmediate() {
        TrendRegime[] composed = {RANGE, DOWN, UP, DOWN, UP, UP, DOWN};
        TrendConfirmation.Result r = TrendConfirmation.apply(composed, 2, 1, RangeMapping.KEEP_PREVIOUS);

        assertArrayEquals(new TrendRegime[]{RANGE, DOWN, DOWN, DOWN, DOWN, UP, DOWN}, r.confirmed());
        assertEquals(UP, r.pending()[2]);
        assertEquals(1, r.count()[2]);
        assertEquals(2, r.required()[2]);
        assertFalse(r.confirmedAt()[2]);
        assertTrue(r.confirmedAt()[5]);
        assertTrue(r.confirmedAt()[6]);
    }

    @Test
    void bearNeedsTwoCloses() {
        TrendRegime[] composed = {UP, DOWN, UP, DOWN, DOWN};
        assertArrayEquals(new TrendRegime[]{UP, UP, UP, UP, DOWN},
                TrendConfirmation.apply(composed, 1, 2, RangeMapping.KEEP_PREVIOUS).confirmed());
    }

    @Test
    void rangeBreaksTheStreakUnlessMappedToTheDirection() {
        TrendRegime[] composed = {DOWN, UP, RANGE, UP};
        assertArrayEquals(new TrendRegime[]{DOWN, DOWN, DOWN, DOWN},
                TrendConfirmation.apply(composed, 2, 1, RangeMapping.KEEP_PREVIOUS).confirmed());
        assertArrayEquals(new TrendRegime[]{DOWN, DOWN, UP, UP},
                TrendConfirmation.apply(composed, 2, 1, RangeMapping.TO_BULL).confirmed());
    }

    @Test
    void oldJsonIsMixOneOneAndInvalidValuesAreRejected() throws IOException {
        TrendMixCalculator.Params old = new ObjectMapper().readValue("{\"shortWindow\":14,\"mediumWindow\":30,"
                + "\"longWindow\":60,\"slopeScale\":400.0,\"enter\":0.3,\"exit\":0.1,\"confirm\":10,\"smaPeriod\":100,"
                + "\"atrPeriod\":5,\"atrMultiplier\":1.25,\"wickDown\":true,\"wickUp\":false}",
                TrendMixCalculator.Params.class);
        assertEquals(TrendMixCalculator.Params.defaults(), old);
        assertTrue(RainbowLiveTrendConfigs.trendErrors(old).isEmpty());

        var missingBands = RainbowLiveTrendConfigs.trendErrors(params(TrendMixCalculator.Type.MIX_ASYMMETRIC, null, Double.NaN));
        assertTrue(missingBands.containsKey("bearMultiplier"));
        assertTrue(missingBands.containsKey("bullMultiplier"));
    }
}
