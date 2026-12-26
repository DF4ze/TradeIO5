package fr.ses10doigts.tradeIO5.service.expert.simulation;

import fr.ses10doigts.tradeIO5.service.dca.atr.RebuyPlan;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendScore;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.service.dca.atr.AthCap;
import fr.ses10doigts.tradeIO5.service.dca.atr.AthReference;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrBand;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrDataset;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrParamSet;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrReplay;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrState;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrStrategy;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector.RangeMapping;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSignal;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSwitch;
import fr.ses10doigts.tradeIO5.service.dca.atr.ReferenceSizer;
import fr.ses10doigts.tradeIO5.service.dca.atr.Sizer;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveDemand;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendMixCalculator;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendRegime;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Signal d'UNE affectation/lien rejoué jour par jour, sans I/O : Trend Mix → jeu Bull/Bear → pas de la machine Rainbow sur la position
 * VIRTUELLE → {@link LiveDemand}. Machine d'état propre au lien (état, position virtuelle, ATH) ; le dimensionnement (cash,
 * exposition, wallet) est fait par le séquenceur ({@link MultiLinkReplayEngine}). Amorçage identique au live (rejeu de
 * {@code engineStart} à la veille de {@code startIdx}, ATH de la fenêtre D1).
 * <p>
 * Usage : {@link #prepare(int)} pour un jour, puis {@link #commit()} une fois la décision prise (avance l'état à la bougie finale).
 */
public final class LinkSignalReplay {

    private static final double EPSILON = 1e-9;

    /**
     * Paramètres du signal d'un lien ; {@code athCap} : plafond utilisateur de la mise ATH ({@code null} = aucun, comportement du live) ;
     * {@code fixedBaseAmount} : base du DCA fixe de référence ({@code null} = la base du lien, ou celle du jeu à défaut), distincte de la
     * base de la stratégie ({@code linkBaseAmount}) : elle permet de comparer des bases de stratégie différentes à un même budget de référence.
     */
    public record Config(RainbowAtrDataset ds, List<MarketData> candles, TrendMixCalculator.Params trend, RangeMapping range,
                  RainbowAtrParamSet[] sets, int engineStart, int startIdx, int endIdx, Double linkBaseAmount,
                  Map<LocalDate, Double> priceOverride, Map<LocalDate, AthReference> athBefore, Set<LocalDate> rebootstrapDays,
                  int windowMonths, AthCap athCap, Double fixedBaseAmount) {

        /** Sans base de référence propre au DCA fixe. */
        public Config(RainbowAtrDataset ds, List<MarketData> candles, TrendMixCalculator.Params trend, RangeMapping range,
                      RainbowAtrParamSet[] sets, int engineStart, int startIdx, int endIdx, Double linkBaseAmount,
                      Map<LocalDate, Double> priceOverride, Map<LocalDate, AthReference> athBefore, Set<LocalDate> rebootstrapDays,
                      int windowMonths, AthCap athCap) {
            this(ds, candles, trend, range, sets, engineStart, startIdx, endIdx, linkBaseAmount, priceOverride, athBefore,
                    rebootstrapDays, windowMonths, athCap, null);
        }

        /** Sans plafond ATH. */
        public Config(RainbowAtrDataset ds, List<MarketData> candles, TrendMixCalculator.Params trend, RangeMapping range,
                      RainbowAtrParamSet[] sets, int engineStart, int startIdx, int endIdx, Double linkBaseAmount,
                      Map<LocalDate, Double> priceOverride, Map<LocalDate, AthReference> athBefore, Set<LocalDate> rebootstrapDays,
                      int windowMonths) {
            this(ds, candles, trend, range, sets, engineStart, startIdx, endIdx, linkBaseAmount, priceOverride, athBefore,
                    rebootstrapDays, windowMonths, null);
        }

        /** Même configuration avec d'autres jeux Bear / Bull (optimiseur de presets L1) ; tout le reste est inchangé. */
        public Config withSets(RainbowAtrParamSet[] newSets) {
            return new Config(ds, candles, trend, range, newSets, engineStart, startIdx, endIdx, linkBaseAmount, priceOverride,
                    athBefore, rebootstrapDays, windowMonths, athCap, fixedBaseAmount);
        }

        /** Même configuration avec le plafond donné. */
        public Config withAthCap(AthCap cap) {
            return new Config(ds, candles, trend, range, sets, engineStart, startIdx, endIdx, linkBaseAmount, priceOverride,
                    athBefore, rebootstrapDays, windowMonths, cap, fixedBaseAmount);
        }
    }

    /**
     * Le jour préparé : demande du signal et éléments d'audit. {@code stakeMultiple} = achat du signal / base AVANT modulation (après
     * plafond ATH éventuel, 0 sans achat), {@code buyCapped} = le plafond d'achat a réduit la mise du jour.
     */
    public record Prepared(LocalDate day, int index, double price, double dayClose, String setName, String regime, double virtualPosition,
                    LiveDemand demand, RainbowLiveAction wantedAction, double wantedAmountUsdc, boolean active,
                    double fixedBase, int zone, Audit audit, double stakeMultiple, boolean buyCapped) {
    }

    /**
     * Ce que le graphique doit afficher du jour (sans effet sur la décision) : bornes ATR de la décision ({@code null} si SMA / ATR
     * pas encore définis), ATH incluant le plus haut du jour (NaN si aucun), quantité de la réserve To the moon après la bougie
     * finale, signal complet (moon, armements, facteurs ATH).
     */
    public record Audit(RainbowAtrBand band, double ath, double reserveQty, RainbowSignal signal) {
    }

    private final Config cfg;
    private final TrendRegime[] regime;
    private final int[] setOfBar;
    private RainbowAtrState state;
    private double virtual;
    private AthReference ath;
    // pas en attente de commit
    private RainbowAtrStrategy.StepResult pendingStep;
    private double pendingNextVirtual;
    private int pendingIdx = -1;

    LinkSignalReplay(Config cfg) {
        this.cfg = cfg;
        RainbowAtrDataset ds = cfg.ds();
        this.regime = regimes(cfg);
        this.setOfBar = setOfBar(cfg, regime);
        RainbowAtrReplay.Result boot = RainbowAtrReplay.runFull(ds, cfg.sets(), setOfBar, cfg.engineStart(), cfg.startIdx() - 1, cfg.athCap());
        this.state = boot.finalState();
        this.virtual = boot.finalPosition();
        AthReference a = cfg.engineStart() > 0
                ? new AthReference(ds.ath(cfg.engineStart() - 1), ds.time(cfg.engineStart() - 1)) : AthReference.NONE;
        for (int j = cfg.engineStart(); j < cfg.startIdx(); j++) {
            a = a.observe(ds.high(j), ds.time(j));
        }
        this.ath = a;
    }

    /** Régime de Trend (Mix, confirmation et retard inclus) de chaque bougie du lien : source unique du rejeu et des diagnostics. */
    public static TrendRegime[] regimes(Config cfg) {
        TrendMixCalculator.Params tp = cfg.trend();
        return TrendMixCalculator.compute(cfg.candles(), cfg.ds()::sma, cfg.ds()::atr, tp).regime();
    }

    /** Jeu actif (Bear / Bull) de chaque bougie, à partir des régimes de {@link #regimes(Config)}. */
    public static int[] setOfBar(Config cfg, TrendRegime[] regimeOfBar) {
        return RainbowSetSelector.select(regimeOfBar, cfg.range());
    }

    /** Jour calendaire de la bougie {@code i}. */
    LocalDate dayAt(int i) {
        return Instant.ofEpochMilli(cfg.ds().time(i)).atOffset(ZoneOffset.UTC).toLocalDate();
    }

    Prepared prepare(int i) {
        RainbowAtrDataset ds = cfg.ds();
        RainbowAtrParamSet[] sets = cfg.sets();
        TrendMixCalculator.Params tp = cfg.trend();
        boolean active = !RainbowAtrReplay.isInactive(setOfBar[i]);
        RainbowAtrParamSet set = sets[RainbowAtrReplay.setIndex(setOfBar[i])];
        LocalDate day = dayAt(i);
        double dayClose = ds.close(i);
        double high = ds.high(i);
        Double override = cfg.priceOverride().get(day);
        double price = override != null && override > 0 ? override : dayClose;
        if (i > cfg.startIdx() && cfg.rebootstrapDays().contains(day)) {
            int es = Math.min(ReplayDays.firstIndexOnOrAfter(ds, day.minusMonths(cfg.windowMonths())), i);
            RainbowAtrReplay.Result reboot = RainbowAtrReplay.runFull(ds, sets, setOfBar, es, i - 1, cfg.athCap());
            state = reboot.finalState();
            virtual = reboot.finalPosition();
        }
        AthReference stepAth = cfg.athBefore().getOrDefault(day, ath);

        // ÉTAT : avance sur la bougie FINALE (le live rejoue la veille sur la bougie clôturée : état, position virtuelle)
        RainbowAtrStrategy.StepResult step = stepOn(ds, i, set, dayClose, high, state, stepAth, virtual, active, cfg.athCap(),
                RainbowSwitch.at(setOfBar, i));
        Sizer.Order finalOrder = new ReferenceSizer(BigDecimal.valueOf(set.globals().baseAmount()), cfg.athCap())
                .size(step.signal(), BigDecimal.valueOf(dayClose), BigDecimal.valueOf(virtual), state.remainingCash(virtual, dayClose));
        double nextVirtual = Math.max(0.0, virtual - finalOrder.sellQuantity().doubleValue()
                + finalOrder.buyAmount().doubleValue() / dayClose);

        // DÉCISION : le live décide à 23:55 sur la bougie encore ouverte (cours enregistré) ; sans cours enregistré = bougie finale
        RainbowAtrParamSet decSet = set;
        RainbowAtrDataset decData = ds;
        double decClose = dayClose;
        RainbowAtrStrategy.StepResult decStep = step;
        TrendRegime decRegime = regime[i];
        if (override != null && override > 0 && Math.abs(override - dayClose) > EPSILON) {
            List<MarketData> partial = new ArrayList<>(cfg.candles().subList(0, i + 1));
            partial.set(i, withPrice(partial.get(i), override));
            RainbowAtrDataset pds = RainbowAtrDataset.fromMarketData(partial);
            TrendRegime[] preg = TrendMixCalculator.compute(partial, pds::sma, pds::atr, tp)
                    .regime();
            int[] pset = RainbowSetSelector.select(preg, cfg.range());
            decSet = sets[RainbowAtrReplay.setIndex(pset[i])];
            decRegime = preg[i];
            decData = pds;
            decClose = override;
            decStep = stepOn(pds, i, decSet, override, pds.high(i), state, stepAth, virtual, active, cfg.athCap(),
                    RainbowSwitch.at(pset, i));
        }
        RainbowSignal signal = decStep.signal();
        double base = decSet.globals().baseAmount();
        RebuyPlan rebuy = signal.switchRebuyPct() > 0
                ? RebuyPlan.of(signal.switchRebuyPct(), decSet.tuning(), trendScore(i, decData != ds ? override : null))
                : null;
        ReferenceSizer sizer = new ReferenceSizer(BigDecimal.valueOf(base), cfg.athCap());
        Sizer.Order order = sizer.size(signal, BigDecimal.valueOf(price), BigDecimal.valueOf(virtual), state.remainingCash(virtual, price));
        LiveDemand demand = new LiveDemand(order.buyAmount().doubleValue(),
                tradable -> sizer.size(signal, BigDecimal.valueOf(price), BigDecimal.valueOf(tradable)).sellQuantity().doubleValue(),
                price, base).withLinkBaseAmount(cfg.linkBaseAmount()).withRebuy(signal.switchSell(), rebuy);
        double wantedSell = order.sellQuantity().doubleValue();
        RainbowLiveAction wanted = wantedSell > EPSILON || signal.switchSell() ? RainbowLiveAction.SELL
                : rebuy != null ? (rebuy.demandedPct() > 0 ? RainbowLiveAction.BUY : RainbowLiveAction.NONE)
                : order.buyAmount().doubleValue() > EPSILON ? RainbowLiveAction.BUY
                : RainbowLiveAction.NONE;
        // achat : montant remis à l'échelle du lien (demand), pas celui du preset (order) ; rachat au switch : demand à 0
        double wantedAmount = wanted == RainbowLiveAction.SELL ? wantedSell * price
                : rebuy == null ? demand.buyAmount() : order.buyAmount().doubleValue();
        Double fixedOverride = cfg.fixedBaseAmount();
        double fixedBase = fixedOverride != null && fixedOverride > 0 ? fixedOverride
                : cfg.linkBaseAmount() != null && cfg.linkBaseAmount() > 0 ? cfg.linkBaseAmount() : base;

        boolean buyCapped = order.buyAmount().signum() > 0
                && AthCap.buyCapped(cfg.athCap(), signal.buyAthFactor() * signal.multZone());
        double stakeMultiple = base > 0 ? order.buyAmount().doubleValue() / base : 0.0;
        Audit audit = new Audit(bandOf(decData, i, decSet, decClose), stepAth.includingToday(decData.high(i)),
                step.state().reserveQty(), signal);
        pendingStep = new RainbowAtrStrategy.StepResult(step.state()
                .settle(virtual, dayClose, finalOrder.sellQuantity().doubleValue() * dayClose, finalOrder.buyAmount().doubleValue()), step.signal());
        pendingNextVirtual = nextVirtual;
        pendingIdx = i;
        return new Prepared(day, i, price, dayClose, decSet.name(), decRegime == null ? null : decRegime.name(), virtual, demand,
                wanted, wantedAmount, active, fixedBase, signal.zone(), audit, stakeMultiple, buyCapped);
    }

    /** Avance l'état du lien à la bougie finale du jour préparé. */
    /** Score Trend de la bougie {@code i} ; {@code override} = cours de décision substitué à la clôture. */
    private double trendScore(int i, Double override) {
        List<MarketData> upTo = new ArrayList<>(cfg.candles().subList(0, i + 1));
        if (override != null) {
            upTo.set(i, withPrice(upTo.get(i), override));
        }
        return TrendScore.compute(cfg.candles().get(i).getPair(), upTo)[i];
    }

    void commit() {
        if (pendingIdx < 0) {
            throw new IllegalStateException("commit() sans prepare()");
        }
        state = pendingStep.state();
        virtual = pendingNextVirtual;
        ath = ath.observe(cfg.ds().high(pendingIdx), cfg.ds().time(pendingIdx));
        pendingIdx = -1;
    }

    /** Bornes ATR de la bougie {@code i} au cours {@code close} avec le jeu {@code set} ; {@code null} si SMA / ATR non définis. */
    private static MarketData withPrice(MarketData last, double price) {
        return MarketData.builder().timeFrame(last.getTimeFrame()).timestamp(last.getTimestamp())
                .pair(last.getPair()).open(last.getOpen()).high(last.getHigh().max(BigDecimal.valueOf(price)))
                .low(last.getLow().min(BigDecimal.valueOf(price))).close(BigDecimal.valueOf(price))
                .volume(last.getVolume()).build();
    }

    private static RainbowAtrBand bandOf(RainbowAtrDataset data, int i, RainbowAtrParamSet set, double close) {
        double sma = data.sma(set.tuning().smaPeriod())[i];
        double atr = data.atr(set.tuning().atrPeriod())[i];
        return Double.isNaN(sma) || Double.isNaN(atr) ? null : RainbowAtrBand.of(close, sma, atr, set.tuning());
    }

    /** Un pas de la machine Rainbow sur la bougie {@code i} de {@code data} avec le jeu {@code set} (bornes non calculables : pas invalide). */
    private static RainbowAtrStrategy.StepResult stepOn(RainbowAtrDataset data, int i, RainbowAtrParamSet set, double close,
                                                        double high, RainbowAtrState state, AthReference ath, double position,
                                                        boolean active, AthCap athCap, RainbowSwitch sw) {
        double sma = data.sma(set.tuning().smaPeriod())[i];
        double atr = data.atr(set.tuning().atrPeriod())[i];
        if (Double.isNaN(sma) || Double.isNaN(atr)) {
            return RainbowAtrStrategy.stepInvalid(state, close, high, ath, set.globals(), active);
        }
        return RainbowAtrStrategy.step(state, RainbowAtrBand.of(close, sma, atr, set.tuning()), high, ath, position, set.tuning(),
                set.globals(), active, athCap, sw);
    }
}
