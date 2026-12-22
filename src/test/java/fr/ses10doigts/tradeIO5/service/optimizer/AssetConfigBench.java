package fr.ses10doigts.tradeIO5.service.optimizer;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.AssetAffectation;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrDataset;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrGlobals;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrParamSet;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector.RangeMapping;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.AffectationConfigResolver;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveTrendConfigs;
import fr.ses10doigts.tradeIO5.service.expert.simulation.LinkSignalReplay;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveSlot;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendMixCalculator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.ToDoubleFunction;

/**
 * Bench de MESURE (aucune recherche, rien appliqué) : pour chaque actif, toutes les Trend candidates x tous les jeux Rainbow
 * présents en base (relus à chaque lancement), mesurés contre un DCA fixe à exposition égale ({@link ExposureParity}), ATH coupé.
 * Lancement et lecture : docs/etudes/etude-bench-configuration-actifs.md.
 */
final class AssetConfigBench {

    static final Path DATA = Path.of("tools/rainbow-replay/data-asset-config");
    static final List<String> ASSETS = List.of("BTC", "ETH", "PAXG", "TAO", "SOL", "XRP");
    private static final double CASH = 1000.0;

    /** Au-delà de cet écart (points) sur le pire drawdown de l'historique, un candidat est écarté. Fixé avant lecture. */
    private static final double DD_MARGIN = 1.0;

    record Trend(String name, TrendMixCalculator.Params params, RangeMapping range) {
    }

    record Game(String name, RainbowAtrParamSet[] sets, int windowMonths) {
    }

    record Current(Trend trend, Game game) {
    }

    /**
     * {@code select} : Δ médian des blocs anciens (choix) ; {@code check} : Δ du bloc le plus récent (contrôle). Δ = gain - DCA égal, points
     * de capital. {@code provisional} : moins de 2 blocs, les deux valent le Δ de l'historique complet.
     */
    record Row(String asset, Trend trend, Game game, double select, double check, double gain, double dd, double exposure,
               int blocks, boolean provisional, boolean current) {
    }

    private AssetConfigBench() {
    }

    /** Trend et jeux candidats tirés des Affectations (celles de l'utilisateur), plus une grille SMA x bande ATR sur la régression par défaut. */
    static void run(List<AssetAffectation> affectations, AffectationConfigResolver resolver, ToDoubleFunction<String> baseRate,
                    RainbowModulationControl limits, int threads) throws Exception {
        Map<TrendMixCalculator.Params, Trend> trends = new LinkedHashMap<>();
        List<Game> games = new ArrayList<>();
        Map<String, Current> current = new LinkedHashMap<>();
        for (AssetAffectation a : affectations.stream().sorted(Comparator.comparing(AssetAffectation::isSystem).reversed()
                .thenComparing(AssetAffectation::getId)).toList()) {
            if (!ASSETS.contains(a.getAssetSymbol())) {
                continue;
            }
            RainbowLiveTrendConfigs.Resolved r = resolver.trendConfig(a);
            Trend trend = trends.computeIfAbsent(r.trend(), p -> new Trend(label(p), p, r.range()));
            Game found = games.stream().filter(g -> Arrays.equals(g.sets(), r.sets())).findFirst().orElse(null);
            if (found == null) {
                found = new Game(a.getAssetSymbol() + "(" + a.getRainbowDown().getId() + "/" + a.getRainbowUp().getId() + ")",
                        r.sets(), resolver.analysisWindowMonths(a));
                games.add(found);
            }
            current.putIfAbsent(a.getAssetSymbol(), new Current(trend, found));
        }
        for (int sma : new int[]{50, 75, 100}) {
            for (double k : new double[]{1.25, 1.75}) {
                TrendMixCalculator.Params p = new TrendMixCalculator.Params(14, 30, 60, 400.0, 0.30, 0.10, 10, sma, 5, k, true, false);
                trends.putIfAbsent(p, new Trend(label(p), p, RangeMapping.KEEP_PREVIOUS));
            }
        }
        long t0 = System.nanoTime();
        List<Row> rows = new ArrayList<>();
        List<String> data = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (String asset : ASSETS) {
                Current cur = current.get(asset);
                if (cur == null) {
                    throw new IllegalStateException("Aucune Affectation pour " + asset);
                }
                BenchCandleStore.Bench bench = BenchCandleStore.load(DATA, asset);
                TransferStudy.Target target = new TransferStudy.Target(asset, bench.entry().source(), bench.candles());
                data.add(asset + " : " + bench.entry().firstDay() + " -> " + bench.entry().lastDay() + " (" + bench.entry().rows() + " j)");
                double base = baseRate.applyAsDouble(asset) * CASH;
                var futures = new ArrayList<java.util.concurrent.Future<Row>>();
                for (Trend t : trends.values()) {
                    for (Game g : games) {
                        boolean isCurrent = t.equals(cur.trend()) && g.equals(cur.game());
                        futures.add(pool.submit(() -> measure(target, t, g, base, limits, isCurrent)));
                    }
                }
                for (var f : futures) {
                    rows.add(f.get());
                }
            }
        } finally {
            pool.shutdownNow();
        }
        write(rows, data, current, (System.nanoTime() - t0) / 1_000_000_000);
    }

    private static Row measure(TransferStudy.Target target, Trend t, Game g, double base, RainbowModulationControl limits, boolean current) {
        RainbowAtrParamSet[] sets = SwitchCutStudy.withoutAth(g.sets());
        RainbowAtrGlobals globals = sets[0].globals();
        double mean = (globals.multX2() + globals.multX1() + globals.multX0_5()) / 3.0;
        LinkSignalReplay.Config c = new LinkSignalReplay.Config(RainbowAtrDataset.fromMarketData(target.candles()), target.candles(),
                t.params(), t.range(), sets, 0, 0, target.candles().size() - 1, base, Map.of(), Map.of(), Set.of(), g.windowMonths());
        ScorerInputs in = ScorerInputs.of(List.of(new ScorerInputs.AssetInput(new LiveSlot(1L, 1L, target.asset(), 1L, 1, 100.0, null), c,
                target.sourceLabel(), mean, base)), CASH, target.lastDay(), StartingProfile.BALANCED, limits);
        ParityReport.AssetReport r = ExposureParity.run(in, TransferConfig.defaults().parity(target.lastDay()), null);
        List<ParityReport.BlockResult> valid = r.blocks().stream().filter(ParityReport.BlockResult::valid).toList();
        ParityReport.BlockResult full = r.full();
        boolean provisional = valid.size() < 2 || valid.getFirst().index() != 0;
        double select = provisional ? full.deltaGain()
                : TransferStudy.median(valid.stream().skip(1).map(ParityReport.BlockResult::deltaGain).toList());
        double check = provisional ? full.deltaGain() : valid.getFirst().deltaGain();
        return new Row(target.asset(), t, g, select, check, full.preset().gainPct(), Math.abs(full.preset().maxDrawdownPct()),
                full.preset().exposurePct(), valid.size(), provisional, current);
    }

    private static String label(TrendMixCalculator.Params p) {
        TrendMixCalculator.Params d = TrendMixCalculator.Params.defaults();
        String s = String.format(Locale.ROOT, "SMA%d/%.2f", p.smaPeriod(), p.atrMultiplier());
        boolean sameRegression = p.shortWindow() == d.shortWindow() && p.mediumWindow() == d.mediumWindow()
                && p.longWindow() == d.longWindow() && p.confirm() == d.confirm();
        return sameRegression ? s : s + String.format(Locale.ROOT, " reg%d-%d-%d c%d", p.shortWindow(), p.mediumWindow(),
                p.longWindow(), p.confirm());
    }

    private static String line(String tag, Row r) {
        return String.format(Locale.ROOT, "| %s | %s | %s | %s | %+.2f | %+.2f | %+.2f | %.2f | %.1f | %d%s |", r.asset(), tag, r.trend().name(),
                r.game().name(), r.select(), r.check(), r.gain(), r.dd(), r.exposure(), r.blocks(), r.provisional() ? " provisoire" : "");
    }

    private static void write(List<Row> rows, List<String> data, Map<String, Current> current, long seconds) throws IOException {
        List<String> csv = new ArrayList<>();
        csv.add("asset,trend,game,select,check,gain,maxDd,exposure,blocks,provisional,current");
        for (Row r : rows) {
            csv.add(String.join(",", r.asset(), r.trend().name(), r.game().name(), "" + r.select(), "" + r.check(), "" + r.gain(),
                    "" + r.dd(), "" + r.exposure(), "" + r.blocks(), "" + r.provisional(), "" + r.current()));
        }
        List<String> md = new ArrayList<>();
        md.add("# Bench configuration par actif");
        md.add("");
        md.add(rows.size() + " configurations, " + seconds + " s. Données : " + String.join(" ; ", data) + ".");
        md.add("");
        md.add("| Actif | Ligne | Trend | Jeux | Δ choix | Δ récent | Gain % | DD max % | Expo % | Blocs |");
        md.add("|---|---|---|---|---:|---:|---:|---:|---:|---:|");
        List<String> verdicts = new ArrayList<>();
        for (String asset : ASSETS) {
            List<Row> mine = rows.stream().filter(r -> r.asset().equals(asset)).toList();
            Row cur = mine.stream().filter(Row::current).findFirst().orElseThrow();
            Row best = mine.stream()
                    .filter(r -> r.dd() <= cur.dd() + DD_MARGIN && r.exposure() >= cur.exposure() / 2)
                    .max(Comparator.comparingDouble(Row::select)).orElse(cur);
            boolean wins = best.select() > cur.select() && best.check() >= cur.check();
            md.add(line("actuel", cur));
            md.add(line("meilleur", best));
            verdicts.add("- " + asset + " : " + (!wins ? "GARDER_ACTUEL" : best.provisional() ? "CANDIDAT_PROVISOIRE" : "CANDIDAT"));
        }
        md.add("");
        md.addAll(verdicts);
        Files.writeString(Path.of("target/asset-config-bench.md"), String.join("\n", md) + "\n");
        Files.write(Path.of("target/asset-config-bench.csv"), csv);
        md.forEach(System.out::println);
    }
}
