package fr.ses10doigts.tradeIO5.service.tree.trend;

import com.fasterxml.jackson.annotation.JsonInclude;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector.RangeMapping;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;

import java.util.List;
import java.util.function.IntFunction;

/**
 * Trend « Mix » (régression multi-fenêtres + prix vs SMA ± k × ATR), portage de la méthode
 * {@code Mix (régression + SMA/ATR)} de {@code tools/pine/rainbow_trend_dca_v1.pine} (SOURCE DE VÉRITÉ).
 * Service pur (ni Spring, ni {@code IndicatorContext}) ; la SMA et l'ATR sont fournies par l'appelant (mêmes séries
 * que le Rainbow : {@code ta.sma(close, n)} et {@code ta.atr(n)} = RMA du true range, NaN avant leur warmup).
 * <p>
 * Deux sous-régimes, chacun causal (un état par bougie) :
 * <ul>
 *   <li><b>régression</b> : score = moyenne (poids égaux) de {@code tanh(pente normalisée × échelle) × r²} sur les 3
 *   fenêtres, borné à [-1, 1] ; machine à hystérésis ENTER/EXIT (enchaînement {@code else if} : une sortie et une
 *   entrée ne se produisent jamais sur la même bougie, comme le pine) puis confirmation de {@code confirm} jours
 *   consécutifs avant d'appliquer le changement ;</li>
 *   <li><b>SMA</b> : DOWN si le bas (mèche si {@code wickDown}, sinon clôture) passe sous SMA − k × ATR, UP si le haut
 *   (mèche si {@code wickUp}, sinon clôture) passe au-dessus de SMA + k × ATR ; les deux à la fois : clôture ≥ SMA
 *   → UP, sinon DOWN ; sinon on garde le dernier état ({@link TrendRegime#RANGE} tant qu'aucune bande n'a été franchie).</li>
 * </ul>
 * Composition : la régression décisive (UP/DOWN) donne le régime ; la régression en RANGE laisse le régime de la
 * SMA. Le 1er des deux à changer de côté fait basculer : un changement de direction de la régression (par rapport à
 * sa dernière direction décisive mémorisée — RANGE n'est pas un switch) ou un changement d'état de la SMA tant que la
 * régression est décisive. Tant qu'aucune source n'a tranché, le régime est celui de la régression.
 * Types {@code SMA_ONLY} / {@code REGRESSION_ONLY} : le verdict est celui de la seule source (l'autre reste calculée).
 * Option <b>2 SMA</b> ({@code dualSma}) : un jeu de réglages SMA complet par régime. Les champs SMA de base sont le jeu
 * Bear, {@code bull} le jeu Bull ; le jeu actif d'une bougie est celui du régime Trend <b>confirmé de la veille</b> (Bear
 * tant qu'aucun régime). Sans autre option, le jeu qui
 * prend la main peut contredire aussitôt. Avec {@code agreeSma}, le jeu actif ne compte plus : l'une ou l'autre SMA fait
 * basculer tant que l'autre n'est pas franchie à l'opposé.
 */
public final class TrendMixCalculator {

    /** Source du régime Mix d'une bougie. */
    public enum Source { NONE, REGRESSION, SMA }

    /**
     * Réglages. Défauts = réglages retenus par Clem (2026-10-07) : régression 14/30/60, échelle 400, ENTER 0,3,
     * EXIT 0,1, confirmation 10 j ; SMA 100, ATR 5, k 1,25, mèche basse oui / haute non.
     */
    /**
     * Type de preset Trend. {@code MIX} (bande symétrique) n'est plus proposé : lu dans un ancien réglage, il devient
     * {@code MIX_ASYMMETRIC} avec les deux seuils égaux. Une valeur inconnue est refusée à la désérialisation.
     */
    public enum Type { MIX, SMA_ONLY, REGRESSION_ONLY, MIX_ASYMMETRIC }

    /** Réglages SMA du régime Bull quand {@code dualSma}. */
    public record SmaSet(int smaPeriod, int atrPeriod, double bearMultiplier, double bullMultiplier, boolean wickDown,
                         boolean wickUp, int confirmSmaBull, int confirmSmaBear) {
    }

    /**
     * Réglages d'un preset. {@code atrMultiplier} = bande commune (MIX) ; {@code bearMultiplier} / {@code bullMultiplier} =
     * seuils bas / haut (MIX_ASYMMETRIC uniquement, {@code null} sinon). {@code confirmBull} / {@code confirmBear} =
     * clôtures consécutives avant bascule du régime composé. Absents d'un ancien JSON ⇒ MIX 1 / 1.
     */
    public record Params(int shortWindow, int mediumWindow, int longWindow, double slopeScale, double enter,
                         double exit, int confirm, int smaPeriod, int atrPeriod, double atrMultiplier,
                         boolean wickDown, boolean wickUp,
                         Type type, @JsonInclude(JsonInclude.Include.NON_NULL) Double bearMultiplier,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Double bullMultiplier,
                         Integer confirmBull, Integer confirmBear,
                         Integer confirmSmaBull, Integer confirmSmaBear,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Boolean dualSma,
                         @JsonInclude(JsonInclude.Include.NON_NULL) SmaSet bull,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Boolean agreeSma) {

        public Params {
            if (type == null || type == Type.MIX) {
                type = Type.MIX_ASYMMETRIC;
                bearMultiplier = atrMultiplier;
                bullMultiplier = atrMultiplier;
            }
            confirmBull = confirmBull == null ? 1 : confirmBull;
            confirmBear = confirmBear == null ? 1 : confirmBear;
            confirmSmaBull = confirmSmaBull == null ? 1 : confirmSmaBull;
            confirmSmaBear = confirmSmaBear == null ? 1 : confirmSmaBear;
            if (!Boolean.TRUE.equals(dualSma) || type == Type.REGRESSION_ONLY) {
                dualSma = null;
                bull = null;
                agreeSma = null;
            }
            if (!Boolean.TRUE.equals(agreeSma)) {
                agreeSma = null;
            }
            if (dualSma != null && bull == null) {
                bull = new SmaSet(smaPeriod, atrPeriod, bearMultiplier != null ? bearMultiplier : atrMultiplier,
                        bullMultiplier != null ? bullMultiplier : atrMultiplier, wickDown, wickUp, confirmSmaBull,
                        confirmSmaBear);
            }
        }

        /** Une seule SMA. */
        public Params(int shortWindow, int mediumWindow, int longWindow, double slopeScale, double enter, double exit,
                      int confirm, int smaPeriod, int atrPeriod, double atrMultiplier, boolean wickDown, boolean wickUp,
                      Type type, Double bearMultiplier, Double bullMultiplier, Integer confirmBull,
                      Integer confirmBear, Integer confirmSmaBull, Integer confirmSmaBear) {
            this(shortWindow, mediumWindow, longWindow, slopeScale, enter, exit, confirm, smaPeriod, atrPeriod,
                    atrMultiplier, wickDown, wickUp, type, bearMultiplier, bullMultiplier, confirmBull, confirmBear,
                    confirmSmaBull, confirmSmaBear, null, null, null);
        }

        /** Sans confirmation du signal SMA (1 / 1). */
        public Params(int shortWindow, int mediumWindow, int longWindow, double slopeScale, double enter, double exit,
                      int confirm, int smaPeriod, int atrPeriod, double atrMultiplier, boolean wickDown, boolean wickUp,
                      Type type, Double bearMultiplier, Double bullMultiplier, Integer confirmBull,
                      Integer confirmBear) {
            this(shortWindow, mediumWindow, longWindow, slopeScale, enter, exit, confirm, smaPeriod, atrPeriod,
                    atrMultiplier, wickDown, wickUp, type, bearMultiplier, bullMultiplier, confirmBull, confirmBear,
                    1, 1);
        }

        /** Mix historique : bande symétrique, confirmation 1 / 1. */
        public Params(int shortWindow, int mediumWindow, int longWindow, double slopeScale, double enter, double exit,
                      int confirm, int smaPeriod, int atrPeriod, double atrMultiplier, boolean wickDown, boolean wickUp) {
            this(shortWindow, mediumWindow, longWindow, slopeScale, enter, exit, confirm, smaPeriod, atrPeriod,
                    atrMultiplier, wickDown, wickUp, Type.MIX, null, null, 1, 1);
        }

        /** Multiplicateur ATR de la bande basse (seuil vers Bear). */
        public double bearK() {
            return bearMultiplier != null ? bearMultiplier : atrMultiplier;
        }

        /** Multiplicateur ATR de la bande haute (seuil vers Bull). */
        public double bullK() {
            return bullMultiplier != null ? bullMultiplier : atrMultiplier;
        }

        public static Params defaults() {
            return new Params(14, 30, 60, 400.0, 0.30, 0.10, 10, 100, 5, 1.25, true, false);
        }

        /** Bougies nécessaires avant que le Mix soit défini (pine {@code ready}). */
        public int warmup() {
            int sma = bull == null ? Math.max(smaPeriod, atrPeriod)
                    : Math.max(Math.max(smaPeriod, atrPeriod), Math.max(bull.smaPeriod(), bull.atrPeriod()));
            return Math.max(Math.max(Math.max(shortWindow, mediumWindow), longWindow), sma);
        }
    }

    /**
     * Séries alignées sur les bougies ; {@code regime[i] == null} tant que {@code i < warmup - 1}.
     * {@code score} : score composite de la régression ([-1, 1], NaN avant la fenêtre longue) ; {@code windowScores[k]} :
     * contribution de la fenêtre k (courte, moyenne, longue) = tanh(pente normalisée × échelle) × r², dont le score est la
     * moyenne ; {@code rawRegression} : régime de l'hystérésis avant confirmation (RANGE / UP / DOWN), {@code regression}
     * étant le régime après confirmation.
     */
    /**
     * {@code regime} = régime <b>confirmé</b> (celui que pilotent les jeux et les switchs) ; {@code composed} = verdict
     * SMA + régression avant confirmation ; {@code confirmation} = compteur d'attente par bougie. {@code sma} = signal
     * SMA <b>confirmé</b> (celui qui entre dans la composition) ; {@code rawSma} avant sa confirmation, avec son compteur
     * dans {@code smaConfirmation}. {@code bullActive} : la bougie est jugée par le jeu Bull (2 SMA).
     */
    public record Result(TrendRegime[] regime, TrendRegime[] regression, TrendRegime[] sma, Source[] source,
                         double[] score, double[][] windowScores, TrendRegime[] rawRegression,
                         TrendRegime[] composed, TrendConfirmation.Result confirmation,
                         TrendRegime[] rawSma, TrendConfirmation.Result smaConfirmation, boolean[] bullActive) {
    }

    private TrendMixCalculator() {
    }

    /**
     * @param candles bougies D1 chronologiques
     * @param sma     SMA({@code params.smaPeriod}) de la clôture, NaN avant son warmup
     * @param atr     ATR({@code params.atrPeriod}), NaN avant son warmup
     */
    public static Result compute(List<MarketData> candles, double[] sma, double[] atr, Params p) {
        if (p.bull() != null) {
            throw new IllegalArgumentException("2 SMA : SMA et ATR à demander par période");
        }
        return compute(candles, new Bands(sma, atr), null, p);
    }

    /** Même calcul, les SMA et ATR étant demandés par période (obligatoire avec 2 SMA). */
    public static Result compute(List<MarketData> candles, IntFunction<double[]> smaOf, IntFunction<double[]> atrOf,
                                 Params p) {
        Bands bull = p.bull() == null ? null
                : new Bands(smaOf.apply(p.bull().smaPeriod()), atrOf.apply(p.bull().atrPeriod()));
        return compute(candles, new Bands(smaOf.apply(p.smaPeriod()), atrOf.apply(p.atrPeriod())), bull, p);
    }

    private record Bands(double[] sma, double[] atr) {
    }

    private static Result compute(List<MarketData> candles, Bands base, Bands bull, Params p) {
        int n = candles.size();
        if (base.sma().length != n || base.atr().length != n) {
            throw new IllegalArgumentException("sma/atr doivent avoir la longueur des bougies");
        }
        SmaSet bearSet = new SmaSet(p.smaPeriod(), p.atrPeriod(), p.bearK(), p.bullK(), p.wickDown(), p.wickUp(),
                p.confirmSmaBull(), p.confirmSmaBear());
        double[][] scores = regressionScores(candles, p);
        double[] score = scores[0];

        TrendRegime[] composed = new TrendRegime[n];
        TrendRegime[] regOut = new TrendRegime[n];
        TrendRegime[] smaOut = new TrendRegime[n];
        TrendRegime[] rawOut = new TrendRegime[n];
        TrendRegime[] rawSmaOut = new TrendRegime[n];
        Source[] source = new Source[n];

        TrendConfirmation.Tracker rawSmaTracker = new TrendConfirmation.Tracker(n);
        TrendConfirmation.Tracker smaTracker = new TrendConfirmation.Tracker(n);
        TrendConfirmation.Tracker finalTracker = new TrendConfirmation.Tracker(n);
        boolean[] bullActive = new boolean[n];
        boolean useBull = false;                  // jeu Bull actif (régime confirmé de la veille)
        SmaRun bearRun = new SmaRun(), bullRun = new SmaRun();   // option « d'accord »

        int raw = 0, applied = 0, diff = 0;       // machine régression (pine f_regime)
        int prevSma = 0;                          // signal SMA confirmé à la bougie précédente
        int regDir = 0, prevRegDir = 0;           // dernière direction décisive de la régression
        int outMix = 0, mixSrc = 0;
        int ready = p.warmup() - 1;

        for (int i = 0; i < n; i++) {
            double s = score[i];
            if (!Double.isNaN(s)) {
                if (raw == 1 && s < p.exit()) {
                    raw = 0;
                } else if (raw == -1 && s > -p.exit()) {
                    raw = 0;
                } else if (raw == 0) {
                    if (s > p.enter()) {
                        raw = 1;
                    } else if (s < -p.enter()) {
                        raw = -1;
                    }
                }
            }
            if (raw == applied) {
                diff = 0;
            } else if (++diff >= p.confirm()) {
                applied = raw;
                diff = 0;
            }
            int fastReg = applied;

            SmaSet set = useBull ? p.bull() : bearSet;
            Bands bands = useBull ? bull : base;
            bullActive[i] = useBull;
            TrendRegime hit;
            int needBull = set.confirmSmaBull(), needBear = set.confirmSmaBear();
            if (p.agreeSma() == null) {
                hit = smaHit(candles.get(i), bands.sma()[i], bands.atr()[i], set);
            } else {
                bearRun.add(smaHit(candles.get(i), base.sma()[i], base.atr()[i], bearSet));
                bullRun.add(smaHit(candles.get(i), bull.sma()[i], bull.atr()[i], p.bull()));
                hit = agreed(bearRun, bearSet, bullRun, p.bull());
                needBull = 1;                     // les jours sont déjà comptés SMA par SMA
                needBear = 1;
            }
            TrendRegime smaRaw = rawSmaTracker.step(i, hit, 1, 1, RangeMapping.KEEP_PREVIOUS);
            int maReg = dir(smaTracker.step(i, hit, needBull, needBear, RangeMapping.KEEP_PREVIOUS));

            if (fastReg != 0) {
                regDir = fastReg;
            }
            boolean regEvent = fastReg != 0 && regDir != prevRegDir;
            boolean smaEvent = maReg != 0 && maReg != prevSma;
            boolean rngSma = fastReg == 0 && maReg != 0;
            boolean regSw = fastReg != 0 && regEvent;
            boolean smaSw = fastReg != 0 && !regEvent && smaEvent;
            if (rngSma) {
                outMix = maReg;
                mixSrc = 2;
            }
            if (regSw) {
                outMix = regDir;
                mixSrc = 1;
            }
            if (smaSw) {
                outMix = maReg;
                mixSrc = 2;
            }
            if (outMix == 0 && fastReg != 0) {
                outMix = fastReg;
                mixSrc = 1;
            }
            prevRegDir = regDir;
            prevSma = maReg;
            if (p.type() == Type.SMA_ONLY) {
                outMix = maReg;
                mixSrc = 2;
            } else if (p.type() == Type.REGRESSION_ONLY) {
                outMix = fastReg;
                mixSrc = 1;
            }

            if (i >= ready) {
                composed[i] = of(outMix);
                regOut[i] = of(fastReg);
                rawOut[i] = of(raw);
                smaOut[i] = of(maReg);
                rawSmaOut[i] = smaRaw;
                source[i] = mixSrc == 1 ? Source.REGRESSION : mixSrc == 2 ? Source.SMA : Source.NONE;
            }
            TrendRegime confirmed = finalTracker.step(i, composed[i], p.confirmBull(), p.confirmBear(),
                    RangeMapping.KEEP_PREVIOUS);
            boolean nextBull = bull != null && confirmed == TrendRegime.UP;
            if (nextBull != useBull) {
                if (p.agreeSma() == null) {
                    smaTracker.resetStreak();    // la série en attente venait de l'autre jeu
                }
                useBull = nextBull;
            }
        }
        TrendConfirmation.Result confirmation = finalTracker.result();
        return new Result(confirmation.confirmed(), regOut, smaOut, source, score,
                new double[][]{scores[1], scores[2], scores[3]}, rawOut, composed, confirmation,
                rawSmaOut, smaTracker.result(), bullActive);
    }

    /**
     * Franchissement de bande d'une bougie (pine f_priceAtr) : UP / DOWN quand le prix est hors de la bande ce jour-là,
     * RANGE à l'intérieur. La confirmation exige donc N bougies consécutives hors bande.
     */
    /** Jours consécutifs d'un même franchissement pour une SMA. */
    private static final class SmaRun {
        private TrendRegime hit = TrendRegime.RANGE;
        private int days;

        void add(TrendRegime today) {
            days = today == hit ? days + 1 : 1;
            hit = today;
        }

        boolean says(TrendRegime side, SmaSet set) {
            return hit == side && days >= (side == TrendRegime.UP ? set.confirmSmaBull() : set.confirmSmaBear());
        }
    }

    /**
     * Option « d'accord » : une des SMA suffit à donner un sens (après ses jours de confirmation), sauf si l'autre est
     * franchie dans l'autre sens ce jour-là. Sinon RANGE (le régime SMA est conservé).
     */
    private static TrendRegime agreed(SmaRun a, SmaSet setA, SmaRun b, SmaSet setB) {
        for (TrendRegime side : new TrendRegime[]{TrendRegime.UP, TrendRegime.DOWN}) {
            TrendRegime opposite = side == TrendRegime.UP ? TrendRegime.DOWN : TrendRegime.UP;
            if ((a.says(side, setA) || b.says(side, setB)) && a.hit != opposite && b.hit != opposite) {
                return side;
            }
        }
        return TrendRegime.RANGE;
    }

    private static TrendRegime smaHit(MarketData candle, double sma, double atr, SmaSet set) {
        int hit = 0;
        if (!Double.isNaN(sma) && !Double.isNaN(atr)) {
            double cl = candle.getClose().doubleValue();
            double dnPx = set.wickDown() ? candle.getLow().doubleValue() : cl;
            double upPx = set.wickUp() ? candle.getHigh().doubleValue() : cl;
            boolean dnHit = dnPx < sma - set.bearMultiplier() * atr;
            boolean upHit = upPx > sma + set.bullMultiplier() * atr;
            if (dnHit && upHit) {
                hit = cl >= sma ? 1 : -1;
            } else if (upHit) {
                hit = 1;
            } else if (dnHit) {
                hit = -1;
            }
        }
        return of(hit);
    }

    private static int dir(TrendRegime r) {
        return r == TrendRegime.UP ? 1 : r == TrendRegime.DOWN ? -1 : 0;
    }

    /**
     * Par bougie (NaN avant la fenêtre longue) : [0] score composite (poids égaux, borné à [-1, 1]), [1..3] contribution de
     * chaque fenêtre (tanh(pente normalisée × échelle) × r²).
     */
    private static double[][] regressionScores(List<MarketData> candles, Params p) {
        LinearRegressionCalculator calc = new LinearRegressionCalculator();
        List<LinearRegressionSnapshot> a = calc.computeTimeline(candles, p.shortWindow());
        List<LinearRegressionSnapshot> b = calc.computeTimeline(candles, p.mediumWindow());
        List<LinearRegressionSnapshot> c = calc.computeTimeline(candles, p.longWindow());
        double[][] out = new double[4][candles.size()];
        for (int i = 0; i < candles.size(); i++) {
            if (a.get(i) == null || b.get(i) == null || c.get(i) == null) {
                for (double[] o : out) {
                    o[i] = Double.NaN;
                }
                continue;
            }
            LinearRegressionSnapshot[] w = {a.get(i), b.get(i), c.get(i)};
            for (int k = 0; k < 3; k++) {
                out[k + 1][i] = Math.tanh(w[k].normalizedSlope() * p.slopeScale()) * w[k].r2();
            }
            out[0][i] = RegressiveTrendScoreCalculator.computeScore(
                    new RegressiveTrendScoreCalculator.WindowInput(a.get(i).normalizedSlope(), a.get(i).r2()),
                    new RegressiveTrendScoreCalculator.WindowInput(b.get(i).normalizedSlope(), b.get(i).r2()),
                    new RegressiveTrendScoreCalculator.WindowInput(c.get(i).normalizedSlope(), c.get(i).r2()),
                    p.slopeScale(), 1.0, 1.0, 1.0, false);
        }
        return out;
    }

    private static TrendRegime of(int v) {
        return v > 0 ? TrendRegime.UP : v < 0 ? TrendRegime.DOWN : TrendRegime.RANGE;
    }
}
