package fr.ses10doigts.tradeIO5.service.optimizer;

import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullRequest;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.LinkOverride;
import fr.ses10doigts.tradeIO5.repository.dca.bench.AssetAffectationRepository;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.AffectationConfigResolver;
import fr.ses10doigts.tradeIO5.service.modulation.AssetBaseRateService;
import fr.ses10doigts.tradeIO5.service.modulation.RainbowModulationControlService;
import org.springframework.transaction.annotation.Transactional;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.expert.ExpertContext;
import fr.ses10doigts.tradeIO5.service.expert.simulation.FullSimulationService;
import fr.ses10doigts.tradeIO5.service.optimizer.ScoreReport.WindowReport;
import fr.ses10doigts.tradeIO5.service.optimizer.PolicyCalibrationReport.FoldResult;
import fr.ses10doigts.tradeIO5.service.optimizer.PolicyCalibrationReport.ProfileReport;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runner manuel (DB dev = copie de prod ; jamais dans la suite normale) : diagnostic de reproductibilité (mode {@code repro}) et
 * démo L2 réelle (mode {@code l2}) de l'optimiseur, calibrage walk-forward de la politique L2 (mode {@code policy}).
 * <p>
 * Lancement : {@code mvn test -Dtest=OptimizerManualRunnerTest -Doptimizer.manual=repro|l2|policy|preset|preset-cadences|sensitivity|tune|recent-tune|exposure-parity|exposure-frontier|exposure-policy|exposure-calibration|switch-diagnostic|switch-cut|switch-robustness|transfer} (ignoré sans la
 * propriété). {@code preset} = optimiseur de presets L1, walk-forward simple + estimation du coût des cadences ; {@code preset-cadences} =
 * comparaison des cadences 30 / 90 / 180 j (coûteuse : seulement après accord).
 * Sorties : {@code target/optimizer-repro.md}, {@code target/optimizer-l2.md}, {@code target/optimizer-<ACTIF>.json},
 * {@code target/policy-calibration.md|json}, {@code target/preset-optimization.md|json}, {@code target/preset-cadences.md|json}.
 */
@SpringBootTest(properties = {
        "logging.level.fr.ses10doigts.tradeIO5=INFO",
        "tradeio.optimizer.enabled=true",
        "spring.datasource.url=jdbc:mysql://${MYSQL_HOST:localhost}:3306/tradeio5?rewriteBatchedStatements=true",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.datasource.username=klm",
        "spring.datasource.password=klm31",
        "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.flyway.enabled=false"
})
@EnabledIfSystemProperty(named = "optimizer.manual", matches = "repro|l2|policy|policy-variants|preset|preset-cadences|sensitivity|tune|recent-tune|exposure-parity|exposure-frontier|exposure-policy|exposure-calibration|exposure-production|base-rate-replay|switch-diagnostic|switch-cut|switch-robustness|transfer|asset-config")
class OptimizerManualRunnerTest {

    private static final String USER = "OKlm";
    private static final String PROFILE = "BALANCED";
    private static final LocalDate TEST_END = LocalDate.parse("2026-11-15");
    private static final int POOL = Integer.getInteger("optimizer.pool", 4);
    /** Paramètres gelés à leur valeur de départ ({@code -Doptimizer.freeze=baseMultiplier,buyCap}) ; suffixe des fichiers de sortie. */
    private static final List<String> FROZEN = java.util.Arrays.stream(System.getProperty("optimizer.freeze", "").split(",")).filter(x -> !x.isBlank()).toList();
    private static final String SUFFIX = FROZEN.isEmpty() ? "" : "-gel-" + String.join("-", FROZEN);

    /** Actif, wallet, lien, capital ; fin d'entraînement = début de la fenêtre hors échantillon ; fenêtres d'entraînement. */
    private record Case(String asset, long walletId, long bindingId, double cash0, LocalDate trainEnd, List<WindowSpec> windows) {
    }

    private static final List<Case> CASES = List.of(
            new Case("BTC", 1L, 1L, 2484.0, LocalDate.parse("2025-11-15"), WindowSpec.defaults()),
            new Case("ETH", 1L, 3L, 2425.0, LocalDate.parse("2025-11-15"), WindowSpec.defaults()),
            new Case("PAXG", 3L, 5L, 1062.0, LocalDate.parse("2025-11-15"), WindowSpec.defaults()));

    @Autowired
    private ReplayInputsLoader loader;
    @Autowired
    private FullSimulationService full;
    @Autowired
    private UserTradingSettingsService settingsService;
    @Autowired
    private UserRepository users;
    @Autowired
    private RainbowModulationControlService controlService;

    private static boolean mode(String m) {
        return m.equals(System.getProperty("optimizer.manual"));
    }

    // ---------------------------------------------------------------- configuration par actif

    @Autowired
    private AssetAffectationRepository affectations;
    @Autowired
    private AffectationConfigResolver affectationConfigs;
    @Autowired
    private AssetBaseRateService assetRates;

    @Test
    @Transactional(readOnly = true)
    @DisplayName("Bench de mesure : Trend x jeux Rainbow par actif (BTC, ETH, PAXG, TAO, SOL, XRP), presets relus en base")
    void assetConfig() throws Exception {
        Assumptions.assumeTrue(mode("asset-config"));
        User user = users.findByUsername(USER).orElseThrow();
        AssetConfigBench.run(affectations.findByUser(user), affectationConfigs,
                asset -> assetRates.rates(asset).rates().rate(fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile.BALANCED).doubleValue(),
                controlService.current(), POOL);
    }

    // ---------------------------------------------------------------- repro

    @Test
    @DisplayName("Diagnostic : d'où viennent les écarts de reproductibilité entre deux mesures « identiques »")
    void reproducibilityGap() throws IOException {
        Assumptions.assumeTrue(mode("repro"));
        User user = users.findByUsername(USER).orElseThrow();
        List<String> out = new ArrayList<>();
        out.add("## Défauts du simulateur complet (BTC, wallet 1, aucun paramètre fourni)");
        FullSimulationService.Plan defaults = full.resolve(new ExpertContext(user, true), new FullRequest(1L, null, null, null, null, null,
                null, null, null, false, List.of(new LinkOverride(1L, true, null, null)), null, null));
        FullSimulationService.Loaded real = full.load(user, defaults, new FullSimulationService.Hooks(() -> {
        }, () -> {
        }, () -> false));
        out.add("- plage par défaut : " + defaults.from() + " → " + defaults.to() + " (glisse avec l'horloge)");
        out.add("- capital : plan=" + defaults.cash0() + " ; chargé=" + String.format(Locale.ROOT, "%.2f", real.cash0())
                + " (valeur du wallet réel du jour)");
        out.add("- réglages de modulation utilisateur effectifs : " + settingsService.effectiveSettings(user));
        out.add("");
        out.add("## Scorer, entrées explicites (BTC, fenêtres 12m / 24m / full)");
        out.add("| Cas | Capital | Fin | Final 24m | DCA fixe 24m | Gain 24m % | Empreinte |");
        out.add("|---|---|---|---|---|---|---|");
        ResolvedCandidate constant = L2Params.adapter(fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile.BALANCED)
                .resolve(L2Params.space(fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile.BALANCED).startCandidate());
        double[] capitals = {2484.0, Math.round(real.cash0() * 100) / 100.0};
        LocalDate[] ends = {TEST_END, TEST_END.minusDays(1), TEST_END.minusDays(30)};
        for (double cash : capitals) {
            for (LocalDate end : ends) {
                ScorerInputs in = loader.load(user, new OptimizerRunRequest("BTC", 1L, cash, end, PROFILE, null, null, null));
                ScoreReport a = ReplayScorer.score(in, constant, CostMode.SIMPLIFIED, false);
                ScoreReport b = ReplayScorer.score(in, constant, CostMode.SIMPLIFIED, false);
                WindowReport w = a.windows().stream().filter(x -> "24m".equals(x.name())).findFirst().orElseThrow();
                out.add(String.format(Locale.ROOT, "| %s | %.2f | %s | %.0f | %.0f | %+.2f | %s |", a.equals(b) ? "2 runs identiques" : "2 runs DIFFÉRENTS",
                        cash, end, w.finalValue(), w.fixedFinalValue(), w.gainPct(), a.fingerprint().getFirst()));
            }
        }
        Files.writeString(Path.of("target/optimizer-repro.md"), String.join("\n", out) + "\n");
        out.forEach(System.out::println);
    }

    // ---------------------------------------------------------------- démo L2

    @Test
    @DisplayName("Démo L2 : bandes par régime, plafond ATH, montant de base ; BTC / ETH / PAXG, profil Équilibré")
    void l2Demo() throws IOException {
        Assumptions.assumeTrue(mode("l2"));
        User user = users.findByUsername(USER).orElseThrow();
        List<String> md = new ArrayList<>();
        md.add("Gelés : " + FROZEN + ". Pool d'évaluation : " + POOL + " threads ; profil " + PROFILE + " ; graine " + OptimizerDefaults.SEED + ".");
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            for (Case c : CASES) {
                md.addAll(demo(user, c, pool));
            }
        } finally {
            pool.shutdownNow();
        }
        Files.writeString(Path.of("target/optimizer-l2" + SUFFIX + ".md"), String.join("\n", md) + "\n");
        md.forEach(System.out::println);
    }

    private List<String> demo(User user, Case c, ExecutorService pool) throws IOException {
        List<String> md = new ArrayList<>();
        md.add("");
        md.add("## " + c.asset());
        ScorerInputs train;
        try {
            train = loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), c.trainEnd(), PROFILE, null, null, null))
                    .withWindows(c.windows());
        } catch (RuntimeException e) {
            md.add("ERREUR de chargement : " + e.getMessage());
            return md;
        }
        var profile = train.profile();
        ParamSpace space = L2Params.space(profile).freezing(FROZEN);
        SearchConfig config = SearchConfig.defaults();
        ReplayObjective objective = new ReplayObjective(train, L2Params.adapter(profile), L2Params.validator(train.limits()), OptimizerDefaults.BUMP_DAYS, java.util.Map.of());
        SearchResult result = new SearchEngine(pool).run(space, objective, config, SearchControl.none());
        OptimizationReport report = OptimizationReport.of(c.asset() + " " + PROFILE, result, config, train);
        Files.writeString(Path.of("target/optimizer-" + c.asset() + SUFFIX + ".json"), report.toJson());

        md.add("Entraînement : fenêtres finissant le " + c.trainEnd() + " ; capital " + c.cash0() + " USDC ; " + result.trials() + " essais ; "
                + result.timings().totalMs() + " ms au total ; " + String.format(Locale.ROOT, "%.1f", result.timings().msPerRun()) + " ms/run.");
        md.add("Sensibilités (effet en points de score) : " + result.sensitivities().stream()
                .map(s -> s.name() + "=" + String.format(Locale.ROOT, "%.2f", s.effect()) + (s.frozen() ? " (gelé)" : "")).toList());
        md.add("Retenu : " + result.chosen().values() + " ; score " + String.format(Locale.ROOT, "%.2f", result.chosenEvaluation().score())
                + " ; plateau " + String.format(Locale.ROOT, "%.2f", result.plateau().plateauScore()) + " (" + result.plateau().size() + "/"
                + result.plateau().neighbors() + " voisins) ; robuste=" + result.robustness().robust() + " (pire écart "
                + String.format(Locale.ROOT, "%.0f", result.robustness().worstRelativeGap() * 100) + " %).");
        ScoreReport chosen = (ScoreReport) result.chosenEvaluation().detail();
        md.addAll(windowTable("Entraînement, candidat retenu", chosen));
        md.add("Timing pur (hors score) : " + (chosen.pureTiming() == null ? "n/a" : String.format(Locale.ROOT, "%+.2f %%", chosen.pureTiming().weightedMedianPct())));
        md.add("Bousculades : " + result.bumps().stream().map(b -> b.label() + " " + String.format(Locale.ROOT, "%.2f", b.score())
                + (b.vetoed() ? " VETO" : "") + (b.tolerated() ? "" : " HORS TOLÉRANCE")).toList());
        md.add("Vetos rencontrés : " + result.vetoCounts());

        // hors échantillon : les 12 mois qui suivent la fin d'entraînement, même candidat, mêmes entrées (bougies déjà chargées)
        ScorerInputs test = train.withEndDate(TEST_END).withWindows(List.of(new WindowSpec("hors-échantillon 12m", 12, 1)));
        ResolvedCandidate retained = L2Params.adapter(profile).resolve(result.chosen());
        ResolvedCandidate start = L2Params.adapter(profile).resolve(space.startCandidate());
        md.addAll(windowTable("Hors échantillon (" + c.trainEnd() + " → " + TEST_END + "), candidat retenu",
                ReplayScorer.score(test, retained, CostMode.COMPLETE, false)));
        md.addAll(windowTable("Hors échantillon, point de départ (bande 20–90 / 0–30, plafond du profil)",
                ReplayScorer.score(test, start, CostMode.COMPLETE, false)));

        // budget de calcul : durée d'un run par fidélité, mono-thread
        md.add("Durée d'un run (mono-thread, 5 essais) : " + budgetLine(objective, result.chosen()));
        return md;
    }

    private static String budgetLine(SearchObjective objective, Candidate candidate) {
        StringBuilder sb = new StringBuilder();
        for (Fidelity f : Fidelity.values()) {
            objective.evaluate(candidate, f, Scenario.BASE);
            long t0 = System.nanoTime();
            for (int i = 0; i < 5; i++) {
                objective.evaluate(candidate, f, Scenario.BASE);
            }
            double ms = (System.nanoTime() - t0) / 5e6;
            sb.append(String.format(Locale.ROOT, "%s %.1f ms (%.0f runs/h/thread) ; ", f, ms, 3.6e6 / ms));
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- carte de sensibilité (étape A)

    @Test
    @DisplayName("Carte de sensibilité Rainbow BTC : Bull seul / Bear seul, un réglage à la fois, PnL réel sur 24 mois glissants à J-1")
    void sensitivityMap() throws IOException {
        Assumptions.assumeTrue(mode("sensitivity"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1).toString()));
        Case c = CASES.getFirst();
        ScorerInputs in = loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null));
        SensitivityReport report = SensitivityMap.run(in, SensitivityMap.VIEW_MONTHS);
        Files.writeString(Path.of("target/sensitivity-rainbow.json"), report.toJson());
        Files.writeString(Path.of("target/sensitivity-rainbow.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
    }


    // ---------------------------------------------------------------- réglage récent persistant ? (étape D0)

    @Test
    @DisplayName("Étape D0 : réglage sur les 24 mois avant T, joué sur les 3 et 6 mois suivants (BTC), un seul run, une seule configuration")
    void recentTune() throws IOException {
        Assumptions.assumeTrue(mode("recent-tune"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        Case c = CASES.getFirst();
        ScorerInputs in = loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null));
        RecentTuneConfig cfg = RecentTuneConfig.defaults(end).withTrials(Integer.getInteger("optimizer.recent.trials", 1000));
        List<LocalDate> dates = cfg.dates();
        double measured = RecentTuneStudy.measureEvalMs(in, dates.getLast(), cfg);
        RecentTuneReport.Estimate est = RecentTuneStudy.estimate(cfg, dates.size(), measured, POOL);
        String plan = String.format(Locale.ROOT, "Estimation : %d T (%s -> %s), %d recherches x ~%d essais = %d rejeux au pire (parallele, pool de %d) + %d rejeux en serie "
                        + "(tirages de perturbation, tests) ; mesure %.1f ms par candidat (cycle + gel) => %.1f min ; a %.0f ms par rejeu (ordre de grandeur du prompt) => %.1f min.",
                est.dates(), dates.getFirst(), dates.getLast(), est.searches(), cfg.trialsPerSearch(), est.worstSearchReplays(), POOL,
                est.serialReplays(), est.measuredMs(), est.minutes(), est.configuredMs(), est.minutesAtConfiguredMs());
        Files.writeString(Path.of("target/recent-tune-plan.txt"), plan + "\n");
        System.out.println(plan);
        if (est.minutes() > cfg.budgetMinutes() && !Boolean.getBoolean("optimizer.recent.confirm")) {
            System.out.println("ARRET : estimation > " + cfg.budgetMinutes() + " min, confirmation requise (-Doptimizer.recent.confirm=true).");
            return;
        }
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            java.util.Map<String, String> stepA = stepADirections(SensitivityMap.run(in, SensitivityMap.VIEW_MONTHS));
            RecentTuneReport report = RecentTuneStudy.run(in, cfg, pool, stepA, measured, POOL);
            Files.writeString(Path.of("target/recent-tune.json"), report.toJson());
            Files.writeString(Path.of("target/recent-tune.md"), report.toMarkdown());
            if (report.latest() != null) {
                Files.writeString(Path.of("target/recent-tune-latest-bull.json"), TuneReport.exportJson(report.latest().bullExport()));
                Files.writeString(Path.of("target/recent-tune-latest-bear.json"), TuneReport.exportJson(report.latest().bearExport()));
            }
            System.out.println(report.toMarkdown());
        } finally {
            pool.shutdown();
        }
    }

    /** Directions « gel » de l'étape A au dernier bloc : les 12 réglages les plus influents (gel) de chaque jeu. */
    private static java.util.Map<String, String> stepADirections(SensitivityReport a) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        for (SensitivityReport.SetReport s : a.sets()) {
            s.params().stream().sorted(java.util.Comparator.comparingDouble(SensitivityReport.ParamReport::frozenSpread).reversed()).limit(12)
                    .filter(p -> p.frozenSpread() > 0).forEach(p -> out.put(s.role() + "." + p.key(), direction(p.inPlace(), p.frozenBest())));
        }
        return out;
    }

    private static String direction(String inPlace, String best) {
        try {
            double a = Double.parseDouble(inPlace);
            double b = Double.parseDouble(best);
            return Math.abs(a - b) < 1e-9 * Math.max(1.0, Math.abs(a)) ? "=" : b > a ? "↑" : "↓";
        } catch (NumberFormatException e) {
            return inPlace.equals(best) ? "=" : "≠";
        }
    }


    // ---------------------------------------------------------------- optimisation par blocs (étape B)

    @Test
    @DisplayName("Étape B : optimisation façon main validée par blocs (4 blocs de 24 mois, 4 rotations, challenger exporté), un seul run")
    void tuneByBlocks() throws IOException {
        Assumptions.assumeTrue(mode("tune"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        Case c = CASES.getFirst();
        ScorerInputs in = loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null));
        TuneConfig cfg = TuneConfig.defaults(end).withMinGainPoints(Double.parseDouble(System.getProperty("optimizer.tune.mingain", "0.25")));
        long t0 = System.nanoTime();
        BlockTuning.Plan plan = BlockTuning.plan(in, cfg);
        long planMs = (System.nanoTime() - t0) / 1_000_000;
        List<String> head = new ArrayList<>();
        head.add("Blocs : " + plan.blocks());
        head.add(String.format(Locale.ROOT, "Estimation : %d rejeux au pire x %.0f ms = %.1f min en série (mesure : %d ms pour %d blocs, Trend compris).",
                plan.estimate().worstCaseReplays(), plan.estimate().replayMs(), plan.estimate().sequentialMinutes(), planMs, plan.blocks().size()));
        Files.writeString(Path.of("target/tune-plan.txt"), String.join("\n", head) + "\n");
        head.forEach(System.out::println);
        if (plan.estimate().sequentialMinutes() > cfg.budgetMinutes() && !Boolean.getBoolean("optimizer.tune.confirm")) {
            System.out.println("ARRET : estimation > " + cfg.budgetMinutes() + " min, confirmation requise (-Doptimizer.tune.confirm=true).");
            return;
        }
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            TuneReport report = BlockTuning.run(in, cfg, pool);
            Files.writeString(Path.of("target/tune-blocks.json"), report.toJson());
            Files.writeString(Path.of("target/tune-blocks.md"), report.toMarkdown());
            Files.writeString(Path.of("target/tune-challenger-bull.json"), TuneReport.exportJson(report.challenger().bullExport()));
            Files.writeString(Path.of("target/tune-challenger-bear.json"), TuneReport.exportJson(report.challenger().bearExport()));
            System.out.println(report.toMarkdown());
        } finally {
            pool.shutdown();
        }
    }

    @Test
    @DisplayName("Étape B' : preset en place contre DCA fixe calé sur la même exposition moyenne (BTC, ETH), un seul run")
    void exposureParity() throws IOException {
        Assumptions.assumeTrue(mode("exposure-parity"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        ParityConfig cfg = ParityConfig.defaults(end);
        Map<String, ScorerInputs> inputs = new java.util.LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        for (Case c : CASES.subList(0, 2)) {
            try {
                inputs.put(c.asset(), loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null)));
            } catch (RuntimeException e) {
                notes.add(c.asset() + " non rejouable sans code nouveau : " + e.getMessage());
            }
        }
        long worst = 0;
        double minutes = 0;
        for (var e : inputs.entrySet()) {
            ParityReport.Estimate est = ExposureParity.estimate(cfg, cfg.blockCount());
            worst += est.worstCaseReplays();
            minutes += est.sequentialMinutes();
        }
        String plan = String.format(Locale.ROOT, "Estimation : %d rejeux au pire x %.0f ms = %.2f min en série (%d actif(s)).", worst, cfg.replayMs(), minutes,
                inputs.size());
        Files.writeString(Path.of("target/exposure-parity-plan.txt"), plan + "\n");
        System.out.println(plan);
        if (minutes > cfg.budgetMinutes() && !Boolean.getBoolean("optimizer.parity.confirm")) {
            System.out.println("ARRET : estimation > " + cfg.budgetMinutes() + " min, confirmation requise (-Doptimizer.parity.confirm=true).");
            return;
        }
        List<ParityReport.AssetReport> assets = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            for (var e : inputs.entrySet()) {
                fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrParamSet[] challenger = null;
                if ("BTC".equals(e.getKey())) {
                    TuneConfig tcfg = TuneConfig.defaults(end);
                    BlockTuning.Plan tplan = BlockTuning.plan(e.getValue(), tcfg);
                    List<SensitivityEvaluator> all = tplan.validIndexes().stream().map(i -> tplan.evaluators().get(i)).toList();
                    challenger = new BlockTuner(tcfg, pool).tune(all, all.getFirst().template().sets(), BlockTuner.BULL_KEYS, BlockTuner.BEAR_KEYS)
                            .asArray();
                } else {
                    notes.add(e.getKey() + " : pas de challenger de l'étape B (réglé sur BTC seulement) : colonne n/d.");
                }
                assets.add(ExposureParity.run(e.getValue(), cfg, challenger));
            }
        } finally {
            pool.shutdown();
        }
        ParityReport report = new ParityReport(ParityReport.EXPOSURE_DEFINITION, cfg, assets, notes);
        Files.writeString(Path.of("target/exposure-parity.json"), report.toJson());
        Files.writeString(Path.of("target/exposure-parity.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
        ParityReport.AssetReport btc = assets.stream().filter(a -> "BTC".equals(a.asset())).findFirst().orElse(null);
        if (btc != null && end.equals(LocalDate.parse("2026-11-17"))) {
            ParityReport.BlockResult recent = btc.blocks().getFirst();
            org.junit.jupiter.api.Assertions.assertEquals(2.41, recent.preset().gainPct(), 0.006, "preset bloc récent (étape A)");
            org.junit.jupiter.api.Assertions.assertEquals(-7.28, recent.usualDca().gainPct(), 0.006, "DCA fixe bloc récent (étape A)");
        }
    }

    @Test
    @DisplayName("Étape C1 : frontière exposition → gain / drawdown (multiplicateur du montant de base), BTC et ETH, un seul run, une seule grille")
    void exposureFrontier() throws IOException {
        Assumptions.assumeTrue(mode("exposure-frontier"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        FrontierConfig cfg = FrontierConfig.defaults(end);
        Map<String, ScorerInputs> inputs = new java.util.LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        for (Case c : CASES.subList(0, 2)) {
            try {
                inputs.put(c.asset(), loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null)));
            } catch (RuntimeException e) {
                notes.add(c.asset() + " non rejouable sans code nouveau : " + e.getMessage());
            }
        }
        int maxLevels = cfg.multipliers().size() + cfg.extendUp().size() + cfg.extendDown().size();
        FrontierReport.Estimate base = ExposureFrontier.estimate(cfg, cfg.multipliers().size());
        FrontierReport.Estimate worst = ExposureFrontier.estimate(cfg, maxLevels);
        double minutes = worst.sequentialMinutes() * inputs.size();
        String plan = String.format(Locale.ROOT, "Estimation : grille %d niveaux = %d rejeux au pire par actif ; avec élargissement possible (%d niveaux) %d rejeux "
                        + "x %.0f ms = %.2f min en série pour %d actif(s) (pool de %d : plus court).", cfg.multipliers().size(), base.worstCaseReplays(),
                maxLevels, worst.worstCaseReplays() * inputs.size(), cfg.parity().replayMs(), minutes, inputs.size(), POOL);
        Files.writeString(Path.of("target/exposure-frontier-plan.txt"), plan + "\n");
        System.out.println(plan);
        if (minutes > 10.0 && !Boolean.getBoolean("optimizer.frontier.confirm")) {
            System.out.println("ARRET : estimation > 10 min, confirmation requise (-Doptimizer.frontier.confirm=true).");
            return;
        }
        List<FrontierReport.AssetFrontier> assets = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            for (var e : inputs.entrySet()) {
                assets.add(ExposureFrontier.run(e.getValue(), cfg, pool));
            }
        } finally {
            pool.shutdown();
        }
        notes.add("Limite : un seul levier (montant de base) ; ni bande d'exposition ni biais n'ont été balayés.");
        FrontierReport report = new FrontierReport(FrontierReport.DEFINITION, cfg, assets, notes);
        Files.writeString(Path.of("target/exposure-frontier.json"), report.toJson());
        Files.writeString(Path.of("target/exposure-frontier.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
        FrontierReport.AssetFrontier btc = assets.stream().filter(a -> "BTC".equals(a.asset())).findFirst().orElse(null);
        if (btc != null && end.equals(LocalDate.parse("2026-11-17"))) {
            FrontierReport.Level one = btc.blocks().getFirst().levels().stream().filter(l -> l.multiplier() == 1.0).findFirst().orElseThrow();
            org.junit.jupiter.api.Assertions.assertEquals(2.41, one.preset().gainPct(), 0.006, "×1 = preset bloc récent (étape B')");
        }
    }

    @Test
    @DisplayName("Étape C2 : politique d'exposition par régime contre exposition constante, à plafond de drawdown égal (BTC, ETH), un seul run, une seule grille")
    void exposurePolicy() throws IOException {
        Assumptions.assumeTrue(mode("exposure-policy"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        ExposurePolicyConfig cfg = ExposurePolicyConfig.defaults(end);
        Map<String, ScorerInputs> inputs = new java.util.LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        for (Case c : CASES.subList(0, 2)) {
            try {
                inputs.put(c.asset(), loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null)));
            } catch (RuntimeException e) {
                notes.add(c.asset() + " non rejouable sans code nouveau : " + e.getMessage());
            }
        }
        ExposurePolicyReport.Estimate est = ExposurePolicyStudy.estimate(cfg);
        double minutes = est.sequentialMinutes() * inputs.size();
        String plan = String.format(Locale.ROOT, "Estimation : %d combinaisons de politique + %d multiplicateurs de constante x %d plages + tests = %d rejeux au pire par actif ; "
                        + "%d rejeux x %.0f ms = %.2f min en série pour %d actif(s) (pool de %d : plus court).", cfg.combos(), cfg.constantGrid().size(),
                cfg.parity().blockCount() + 1, est.worstCaseReplays(), est.worstCaseReplays() * inputs.size(), cfg.parity().replayMs(), minutes,
                inputs.size(), POOL);
        Files.writeString(Path.of("target/exposure-policy-plan.txt"), plan + "\n");
        System.out.println(plan);
        if (minutes > 10.0 && !Boolean.getBoolean("optimizer.policy.confirm")) {
            System.out.println("ARRET : estimation > 10 min, confirmation requise (-Doptimizer.policy.confirm=true).");
            return;
        }
        List<ExposurePolicyReport.AssetPolicy> assets = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            for (var e : inputs.entrySet()) {
                assets.add(ExposurePolicyStudy.run(e.getValue(), cfg, pool));
            }
        } finally {
            pool.shutdown();
        }
        notes.add("Limite : politique à 3 paramètres (bornes hautes Bull / Bear, multiplicateur) ; bornes basses et réglages de base = ceux de C1 (bande neutre 0-100).");
        ExposurePolicyReport report = new ExposurePolicyReport(ExposurePolicyReport.DEFINITION, cfg, assets, notes);
        Files.writeString(Path.of("target/exposure-policy.json"), report.toJson());
        Files.writeString(Path.of("target/exposure-policy.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
        ExposurePolicyReport.AssetPolicy btc = assets.stream().filter(a -> "BTC".equals(a.asset())).findFirst().orElse(null);
        if (btc != null && end.equals(LocalDate.parse("2026-11-17"))) {
            // contrôle : la constante ×1 sur le bloc récent redonne +2,41 % (C1, B')
            TuneBlocks.Block recent = TuneBlocks.build(end, 24, 4).getFirst();
            SensitivityEvaluator ev = new SensitivityEvaluator(inputs.get("BTC").withEndDate(recent.to()), 24, recent.from());
            double g = ExposurePolicyStudy.constantLine(ev, ev.template().sets(), false, 1.0, ev.referenceBase(ev.template().sets())).pnlPct();
            org.junit.jupiter.api.Assertions.assertEquals(2.41, g, 0.006, "×1 = preset bloc récent (C1)");
        }
    }

    @Test
    @DisplayName("Étape C4 : calage exploitable (invariance au capital, bandes du live, wallet BTC + ETH), un seul run, une seule configuration")
    void exposureProduction() throws IOException {
        Assumptions.assumeTrue(mode("exposure-production"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        ExposureProductionConfig cfg = ExposureProductionConfig.defaults(end);
        Map<String, ScorerInputs> inputs = new java.util.LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        for (Case c : CASES.subList(0, 2)) {
            inputs.put(c.asset(), loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null)));
        }
        int windows = ExposureCalibrationStudy.windowsFor(inputs.get("BTC"), cfg.calibration()).size();
        ExposureCalibrationReport.Estimate est = ExposureProductionStudy.estimate(cfg, windows, inputs.size());
        String plan = String.format(Locale.ROOT, "C4 : %d rejeux au pire (wallet a 2 liens compte double) x %.0f ms = %.2f min en serie (pool de %d : plus court).",
                est.worstCaseReplays(), est.replayMs(), est.sequentialMinutes(), POOL);
        Files.writeString(Path.of("target/exposure-production-plan.txt"), plan + "\n");
        System.out.println(plan);
        if (est.sequentialMinutes() > 10.0 && !Boolean.getBoolean("optimizer.calibration.confirm")) {
            System.out.println("ARRET : estimation > 10 min, confirmation requise (-Doptimizer.calibration.confirm=true).");
            return;
        }
        List<ExposureProductionReport.AssetProduction> assets = new ArrayList<>();
        ExposureProductionReport.WalletProduction wallet;
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            for (var e : inputs.entrySet()) {
                assets.add(ExposureProductionStudy.runAsset(e.getValue(), cfg, pool));
            }
            wallet = ExposureProductionStudy.runWallet(inputs.get("BTC"), inputs.get("ETH"), assets.get(0), assets.get(1), cfg, pool);
        } finally {
            pool.shutdown();
        }
        Path c3 = Path.of("target/exposure-calibration.json");
        if (Files.exists(c3)) {
            var tree = new com.fasterxml.jackson.databind.ObjectMapper().readTree(Files.readString(c3));
            double gap = 0.0;
            for (var a : tree.get("assets")) {
                var mine = assets.stream().filter(x -> x.asset().equals(a.get("asset").asText())).findFirst().orElseThrow();
                for (var p : a.get("profiles")) {
                    var pp = mine.profiles().stream().filter(x -> x.profile().equals(p.get("profile").asText())).findFirst().orElseThrow();
                    gap = Math.max(gap, Math.abs(p.get("noMargin").get("multiplier").asDouble() - pp.levelRef().multiplier()));
                }
            }
            notes.add(String.format(Locale.ROOT, "Controle C3 : niveaux k = 1 recalcules vs target/exposure-calibration.json, ecart max %.2e.", gap));
        }
        notes.add("Limite : un seul grand bear par actif (2021-22) : la marge de BTC repose sur un evenement, un repli plus profond depasserait le plafond ; plafond = cible calibree sur l'historique, pas garantie.");
        notes.add("Limite : frais et glissement simplifies (bareme statique), aucun minimum d'ordre ni arrondi d'exchange modelises, pas de test sur le live reel.");
        notes.add("Limite : bande du profil = min / max du StartingProfile, puissance x1, biais 0, marge admin ; wallet : capital = somme des capitaux de C3, partage 50 / 50, base de chaque lien = f x taux x part de cash ; PAXG exclu (historique insuffisant).");
        ExposureProductionReport report = new ExposureProductionReport(ExposureProductionReport.DEFINITION, cfg, assets, wallet, notes);
        Files.writeString(Path.of("target/exposure-production.json"), report.toJson());
        Files.writeString(Path.of("target/exposure-production.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
    }

    @Test
    @DisplayName("Étape C5 : la proposition au taux de profil (défauts admin x cash) rejouée sur les données réelles redonne la table de calage (BTC, ETH x 4 profils)")
    void baseRateReplay() throws IOException {
        Assumptions.assumeTrue(mode("base-rate-replay"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        Map<String, Double> table = Map.of("BTC/PRUDENT", -13.72, "BTC/BALANCED", -22.70, "BTC/DYNAMIC", -36.38, "BTC/FULL", -54.52,
                "ETH/PRUDENT", -13.64, "ETH/BALANCED", -22.73, "ETH/DYNAMIC", -36.37, "ETH/FULL", -54.55);
        var defaults = fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl.defaults(java.time.Instant.EPOCH, null);
        StringBuilder md = new StringBuilder("| Actif | Profil | Pire DD rejoué % | Table % | Écart | Plafond % | OK |\n|---|---|---|---|---|---|---|\n");
        boolean allOk = true;
        for (Case c : CASES.subList(0, 2)) {
            ScorerInputs in = loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null))
                    .withBaseSettings(fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings.neutral());
            for (var p : List.of(fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile.PRUDENT, fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile.BALANCED,
                    fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile.DYNAMIC, fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile.FULL)) {
                double dd = BaseRateReplayTest.worstDd(in, c.asset(), p);
                double expected = table.get(c.asset() + "/" + p.name());
                double cap = defaults.drawdownCaps().get(p).doubleValue();
                boolean ok = Math.abs(dd - expected) <= 1.0 && dd >= cap;
                allOk &= ok;
                md.append(String.format(Locale.ROOT, "| %s | %s | %.2f | %.2f | %+.2f | %.0f | %s |%n", c.asset(), p, dd, expected, dd - expected, cap, ok ? "oui" : "NON"));
            }
        }
        Files.writeString(Path.of("target/base-rate-replay.md"), md.toString());
        System.out.println(md);
        org.junit.jupiter.api.Assertions.assertTrue(allOk, "au moins un couple s'écarte de la table de calage (±1 pt) ou dépasse le plafond");
    }

    @Test
    @DisplayName("Étape C3 : calage de l'exposition par profil sur le pire cas, marge de sécurité mesurée (BTC, ETH), un seul run, une seule configuration")
    void exposureCalibration() throws IOException {
        Assumptions.assumeTrue(mode("exposure-calibration"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        ExposureCalibrationConfig cfg = ExposureCalibrationConfig.defaults(end);
        Map<String, ScorerInputs> inputs = new java.util.LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        for (Case c : CASES.subList(0, 2)) {
            try {
                inputs.put(c.asset(), loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null)));
            } catch (RuntimeException e) {
                notes.add(c.asset() + " non rejouable sans code nouveau : " + e.getMessage());
            }
        }
        double minutes = 0.0;
        StringBuilder plan = new StringBuilder();
        for (var e : inputs.entrySet()) {
            int windows = ExposureCalibrationStudy.windowsFor(e.getValue(), cfg).size();
            ExposureCalibrationReport.Estimate est = ExposureCalibrationStudy.estimate(cfg, windows);
            minutes += est.sequentialMinutes();
            plan.append(String.format(Locale.ROOT, "%s : %d niveaux x (%d fenetres + %d historiques ancres + %d blocs) + %d dates T x %d marges x 4 profils de tests + evaluations = %d rejeux "
                            + "au pire x %.0f ms = %.2f min en serie. ", e.getKey(), cfg.grid().size(), windows, cfg.anchors().size() + 1, cfg.parity().blockCount(),
                    cfg.anchors().size(), cfg.margins().size(), est.worstCaseReplays(), est.replayMs(), est.sequentialMinutes()));
        }
        plan.append(String.format(Locale.ROOT, "Total %.2f min en serie pour %d actif(s) (pool de %d : plus court).", minutes, inputs.size(), POOL));
        Files.writeString(Path.of("target/exposure-calibration-plan.txt"), plan + "\n");
        System.out.println(plan);
        if (minutes > 10.0 && !Boolean.getBoolean("optimizer.calibration.confirm")) {
            System.out.println("ARRET : estimation > 10 min, confirmation requise (-Doptimizer.calibration.confirm=true).");
            return;
        }
        List<ExposureCalibrationReport.AssetCalibration> assets = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            for (var e : inputs.entrySet()) {
                assets.add(ExposureCalibrationStudy.run(e.getValue(), cfg, pool));
            }
        } finally {
            pool.shutdown();
        }
        notes.add("Limite : un seul actif à la fois, avec son capital ; le cash commun entre actifs d'un wallet multi-actifs n'est pas simulé.");
        notes.add("Limite : le plafond est une cible calibrée sur le passé, pas une garantie ; un bear futur plus profond que celui de 2021-22 le dépasserait. "
                + "Formulation pour l'interface : « cible de risque calibrée sur l'historique, pas garantie ».");
        notes.add("Limite : 8 ans d'historique = un seul grand bear par actif ; les fenêtres glissantes se chevauchent (elles servent à trouver le pire cas, pas à compter des événements).");
        notes.add("Limite : un seul levier (montant de base du lien) ; ni bande d'exposition ni biais balayés ; preset, Trend et modulation inchangés.");
        ExposureCalibrationReport report = new ExposureCalibrationReport(ExposureCalibrationReport.DEFINITION, cfg, assets, notes);
        Files.writeString(Path.of("target/exposure-calibration.json"), report.toJson());
        Files.writeString(Path.of("target/exposure-calibration.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
        ExposureCalibrationReport.AssetCalibration btc = assets.stream().filter(a -> "BTC".equals(a.asset())).findFirst().orElse(null);
        if (btc != null && end.equals(LocalDate.parse("2026-11-17"))) {
            // contrôle : la constante ×1 sur le bloc récent redonne +2,41 % (C1, B')
            TuneBlocks.Block recent = TuneBlocks.build(end, 24, 4).getFirst();
            SensitivityEvaluator ev = new SensitivityEvaluator(inputs.get("BTC").withEndDate(recent.to()), 24, recent.from());
            double g = ExposurePolicyStudy.constantLine(ev, ev.template().sets(), false, 1.0, ev.referenceBase(ev.template().sets())).pnlPct();
            org.junit.jupiter.api.Assertions.assertEquals(2.41, g, 0.006, "×1 = preset bloc récent (C1)");
        }
    }

    @Test
    @DisplayName("Étape E0 : diagnostic descriptif des switchs Bull → Bear (BTC référence, ETH et PAXG rapportés), prix et régime seuls, un seul run")
    void switchDiagnostic() throws IOException {
        Assumptions.assumeTrue(mode("switch-diagnostic"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        SwitchDiagnosticConfig cfg = SwitchDiagnosticConfig.defaults(end);
        String plan = "E0 : aucun rejeu de stratégie ; chargement des bougies D1 (cache DB, rien téléchargé) + O(N) par actif, estimé < 1 min.";
        Files.writeString(Path.of("target/switch-diagnostic-plan.txt"), plan + "\n");
        System.out.println(plan);
        List<SwitchDiagnosticReport.AssetDiagnostic> assets = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        for (Case c : CASES) {
            try {
                ScorerInputs in = loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null));
                assets.add(SwitchDiagnosticStudy.run(in, cfg, "BTC".equals(c.asset())));
            } catch (RuntimeException e) {
                notes.add(c.asset() + " non rejouable sans code nouveau : " + e.getMessage());
            }
        }
        notes.add("Événements non indépendants : BTC, ETH et PAXG sont corrélés (ETH ~ BTC, switchs quasi simultanés) ; les phases Bear voisines se chevauchent ; "
                + "ETH et PAXG n'ajoutent pas d'indépendance réelle et sont hors verdict.");
        notes.add("Frais : barème simplifié du simulateur (" + cfg.feePct() + " % par ordre, aller-retour = 2 ordres), sans spread ni glissement.");
        notes.add("Hasard : " + cfg.nullDraws() + " dates uniformes dans l'historique rejouable (graine " + cfg.seed() + ") ; une valeur dont la fenêtre dépasse la fin des "
                + "données est exclue de sa mesure ; gain de coupure du hasard = vendre à la date tirée, racheter après une durée tirée dans les phases Bear fermées de l'actif.");
        notes.add("Verdict : N = switchs BTC fermés ; (b) compare la médiane NETTE de frais ; (c) sur les switchs fermés ; la phase de marché est le signe du rendement de P_S sur "
                + cfg.phaseLookbackDays() + " j.");
        notes.add("Multiplicité : une configuration, un run, 3 conditions conjointes (a, b, c) fixées avant lecture ; 8 mesures par switch rapportées sans correction ; aucune variante.");
        SwitchDiagnosticReport report = new SwitchDiagnosticReport(SwitchDiagnosticReport.DEFINITION, cfg, assets, notes);
        Files.writeString(Path.of("target/switch-diagnostic.json"), report.toJson());
        Files.writeString(Path.of("target/switch-diagnostic.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
    }

    @Test
    @DisplayName("Étape E1 : coupure du bag au switch Bull → Bear contre preset pur, à plafond de drawdown égal (BTC, ETH, PAXG ; avec et sans ré-entrée)")
    void switchCut() throws IOException {
        Assumptions.assumeTrue(mode("switch-cut"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        SwitchCutConfig cfg = SwitchCutConfig.defaults(end);
        double[] reentries = {cfg.reentryPct(), 0.0};
        String plan = String.format(Locale.ROOT, "E1 : %d rejeux au pire par run x %.0f ms ; %d actifs x %d ré-entrées = %.2f min en série.", cfg.replays(),
                cfg.parity().replayMs(), CASES.size(), reentries.length, cfg.replays() * cfg.parity().replayMs() * CASES.size() * reentries.length / 60_000.0);
        Files.writeString(Path.of("target/switch-cut-plan.txt"), plan + "\n");
        System.out.println(plan);
        List<SwitchCutReport.Run> runs = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        for (Case c : CASES) {
            ScorerInputs in;
            try {
                in = loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null));
            } catch (RuntimeException e) {
                notes.add(c.asset() + " non rejouable sans code nouveau : " + e.getMessage());
                continue;
            }
            for (double re : reentries) {
                runs.add(new SwitchCutReport.Run(c.asset() + (re > 0 ? " avec ré-entrée" : " sans ré-entrée"), re, SwitchCutStudy.run(in, cfg.withReentry(re))));
            }
        }
        notes.add("Preset pur : modulation ATH du preset désactivée (athOn = faux sur les deux jeux) pour les DEUX lignes ; réglages utilisateur neutres, ni politique ni plafond ATH.");
        notes.add("Coupure : vente de la fraction du bag de l'actif au jour où le jeu passe de Bull à Bear (crédit le lendemain, frais du simulateur) ; "
                + "ré-entrée : achat de la fraction du capital initial au jour où il repasse de Bear à Bull (borné au cash), absente quand la fraction est 0 ; "
                + "achats Rainbow habituels inchangés.");
        notes.add("Un seul levier d'exposition (multiplicateur du montant de base), grille de C1 élargie d'emblée ; interpolation en pire drawdown des blocs. "
                + "Les blocs sans historique suffisant sont écartés ; moins de 3 blocs rejouables => plafond NON_CONCLU.");
        notes.add("Limites : blocs non indépendants, ni bande de bruit ni décalages de départ ; retard Trend et faux switchs inclus (acceptés par décision de Clem) ; "
                + "BTC, ETH et PAXG sont corrélés (pas trois confirmations indépendantes) ; chaque actif en run isolé, multi-actif à cash commun non traité.");
        notes.add("Multiplicité : règle fixée avant lecture, " + runs.size() + " runs (3 actifs x 2 ré-entrées) × 4 plafonds ; le run BTC avec ré-entrée est celui déjà publié.");
        SwitchCutReport report = new SwitchCutReport(SwitchCutReport.DEFINITION, cfg, runs, notes);
        Files.writeString(Path.of("target/switch-cut.json"), report.toJson());
        Files.writeString(Path.of("target/switch-cut.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
    }

    @Test
    @DisplayName("Étape E2 : robustesse de la coupure au switch (taille de ré-entrée, bande de bruit, portefeuille BTC + ETH), BTC et ETH, runs fixés avant lecture")
    void switchRobustness() throws IOException {
        Assumptions.assumeTrue(mode("switch-robustness"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-17"));
        SwitchRobustnessConfig cfg = SwitchRobustnessConfig.defaults(end);
        List<Case> cases = CASES.subList(0, 2);
        double minutes = cfg.worstCaseMinutes(cases.size());
        String plan = String.format(Locale.ROOT, "E2 : %d rejeux (équivalents 1 lien) au pire x %.0f ms = %.2f min en série (pool de %d : plus court) ; seuil %.0f min.",
                cfg.worstCaseReplays(cases.size()), cfg.replayMs(), minutes, POOL, cfg.budgetMinutes());
        Files.writeString(Path.of("target/switch-robustness-plan.txt"), plan + "\n");
        System.out.println(plan);
        if (minutes > cfg.budgetMinutes() && !Boolean.getBoolean("optimizer.robustness.confirm")) {
            System.out.println("ARRET : estimation > 10 min, confirmation requise (-Doptimizer.robustness.confirm=true).");
            return;
        }
        long t0 = System.nanoTime();
        List<ScorerInputs> inputs = new ArrayList<>();
        for (Case c : cases) {
            inputs.add(loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null)));
        }
        List<SwitchRobustnessReport.AssetRobustness> assets = new ArrayList<>();
        SwitchRobustnessReport.WalletResult wallet;
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            for (ScorerInputs in : inputs) {
                assets.add(SwitchRobustness.runAsset(in, cfg, pool));
            }
            wallet = SwitchRobustness.runWallet(inputs.get(0), inputs.get(1), cfg, pool);
        } finally {
            pool.shutdown();
        }
        List<String> drift = new ArrayList<>();
        for (SwitchRobustnessReport.AssetRobustness a : assets) {
            drift.addAll(SwitchRobustness.drift(a.asset(), a.sizes()));
        }
        int nAssets = assets.size();
        List<String> notes = new ArrayList<>();
        notes.add("Timing pur : modulation ATH du preset désactivée sur TOUTES les lignes (pur et coupure) ; mécanisme de coupure d'E1 inchangé (vente 100 % du bag au switch Bull → Bear, "
                + "ré-entrée en % du capital initial au switch Bear → Bull) ; aucun preset modifié, rien appliqué ni persisté.");
        notes.add("Ré-entrées 0 % et 20 % : E1 reconstitué par le même code (les points par bloc d'E1 n'étaient plus stockés), comparé au tableau publié ; ce ne sont pas de nouveaux runs.");
        notes.add("Δ gain médian = médiane sur les blocs du (gain de la coupure − gain du pur), chaque ligne interpolée à son multiplicateur où le pire drawdown des blocs atteint le plafond ; "
                + "un plafond non encadré par la grille = non conclu = non positif.");
        notes.add("Portefeuille : cash commun = somme des capitaux d'E1 ; même multiplicateur sur les deux liens (base de référence de chaque actif) ; la ré-entrée d'un lien est la taille × "
                + cfg.walletShare() + " du cash commun (même montant relatif au lien qu'en E1) ; plafond lu sur le pire drawdown du WALLET ; « respecté » = pire drawdown rejoué au "
                + "multiplicateur interpolé >= plafond - " + cfg.capTolerancePts() + " pt, même test pour le pur.");
        notes.add("Multiplicité (aucune correction) : A = " + cfg.newSizes().size() * nAssets + " runs nouveaux (+ " + (cfg.sizes().size() - cfg.newSizes().size()) * nAssets
                + " runs E1 reconstitués) x 4 plafonds, " + cfg.sizes().size() * nAssets * 4 * cfg.cut().parity().blockCount() + " ablations (recalculs, 0 rejeu) ; B = "
                + nAssets * cfg.noiseSizes().size() * cfg.shifts().size() + " évaluations (" + nAssets + " actifs x " + cfg.noiseSizes().size() + " tailles x " + cfg.shifts().size()
                + " décalages, dont " + nAssets * cfg.noiseSizes().size() + " au décalage 0 = A) x 4 plafonds ; C = " + (1 + cfg.noiseSizes().size()) + " lignes de wallet x 4 plafonds ; "
                + "4 règles, 1 verdict global ; rejeux réels : actifs " + assets.stream().mapToLong(SwitchRobustnessReport.AssetRobustness::replays).sum() + ", wallet " + wallet.replays() + ".");
        notes.add("Limites : 4 blocs non indépendants ; BTC et ETH corrélés (pas deux confirmations indépendantes) ; PAXG exclu (historique < 24 mois) ; frais simplifiés (0,40 % par ordre) ; "
                + "interpolation linéaire entre points de grille ; un seul levier d'exposition ; pas de calage de la ré-entrée au-delà des 4 tailles.");
        SwitchRobustnessReport.Verdicts verdicts = SwitchRobustness.verdicts(assets, wallet, cfg);
        SwitchRobustnessReport report = new SwitchRobustnessReport(SwitchRobustnessReport.DEFINITION, cfg, assets, wallet, verdicts, drift, notes, (System.nanoTime() - t0) / 1_000_000);
        Files.writeString(Path.of("target/switch-robustness.json"), report.toJson());
        Files.writeString(Path.of("target/switch-robustness.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
        org.junit.jupiter.api.Assertions.assertTrue(drift.isEmpty(), "dérive contre E1 publié : " + drift);
    }

    // ---------------------------------------------------------------- presets L1 (étape 5)

    private ReferenceWallet presetWallet(User user, PresetOptimizerConfig config, LocalDate end) {
        return loader.loadReferenceWallet(user, OptimizerRunRequest.presetL1(null, config.profile().name(), List.of(
                new OptimizerRunRequest.LinkRef("BTC", 1L), new OptimizerRunRequest.LinkRef("ETH", 1L),
                new OptimizerRunRequest.LinkRef("PAXG", 3L)), null, null, null), end);
    }

    @Test
    @DisplayName("Presets L1 : walk-forward simple par actif (BTC, ETH, PAXG), challenger seulement, + estimation du coût des cadences")
    void presetOptimization() throws IOException {
        Assumptions.assumeTrue(mode("preset"));
        User user = users.findByUsername(USER).orElseThrow();
        PresetOptimizerConfig config = PresetOptimizerConfig.defaults();
        ReferenceWallet wallet = presetWallet(user, config, config.lastTestEnd());
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        PresetOptimizationReport report;
        try {
            report = new PresetOptimizer(pool, PresetSpaceSource.defaults()).run(wallet, config, SearchControl.none());
        } finally {
            pool.shutdownNow();
        }
        Files.writeString(Path.of("target/preset-optimization.json"), report.toJson());
        List<String> md = presetMarkdown(report);
        LocalDate cadenceEnd = TEST_END;
        PresetOptimizer.BudgetEstimate budget = PresetOptimizer.estimateCadenceBudget(report, config, cadenceEnd);
        md.add("");
        md.add("## Budget estimé de la comparaison des cadences " + budget.cadences() + " j (NON lancée : accord requis)");
        md.add(String.format(Locale.ROOT, "%d actifs optimisables ; %d fins d'entraînement distinctes ; %d recherches ; ~%d essais (%.0f / recherche) ; "
                        + "%.0f s par recherche (pool %d) ; ~%d rejeux hors échantillon ; durée estimée ~%.1f min.", budget.optimizableAssets(),
                budget.distinctTrainEnds(), budget.searches(), budget.estimatedTrials(), budget.trialsPerSearch(), budget.msPerSearch() / 1000, POOL,
                budget.estimatedOosReplays(), budget.estimatedMinutes()));
        Files.writeString(Path.of("target/preset-optimization.md"), String.join("\n", md) + "\n");
        md.forEach(System.out::println);
    }

    @Test
    @DisplayName("Presets L1 : cadences 30 / 90 / 180 j contre le preset statique (coûteux : à lancer après accord sur le budget)")
    void presetCadences() throws IOException {
        Assumptions.assumeTrue(mode("preset-cadences"));
        User user = users.findByUsername(USER).orElseThrow();
        PresetOptimizerConfig config = PresetOptimizerConfig.defaults();
        ReferenceWallet wallet = presetWallet(user, config, TEST_END);
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        PresetOptimizationReport report;
        try {
            report = new PresetOptimizer(pool, PresetSpaceSource.defaults()).runWithCadences(wallet, config, SearchControl.none());
        } finally {
            pool.shutdownNow();
        }
        Files.writeString(Path.of("target/preset-cadences.json"), report.toJson());
        List<String> md = presetMarkdown(report);
        Files.writeString(Path.of("target/preset-cadences.md"), String.join("\n", md) + "\n");
        md.forEach(System.out::println);
    }

    private static List<String> presetMarkdown(PresetOptimizationReport r) {
        List<String> md = new ArrayList<>();
        var in = r.inputs();
        var mult = r.multiplicity();
        md.add("Profil " + in.profile() + " (bande d'exposition " + in.exposureBandMinPct() + "–" + in.exposureBandMaxPct() + " %, plafond de drawdown "
                + in.drawdownCapPct() + " %) ; capital " + in.cash0() + " USDC ; référence DCA fixe autonomie " + in.autonomyDays() + " j ; graine " + in.seed()
                + " ; δ " + in.space().defaultDelta() + " ; pool " + POOL + " threads ; temps total " + r.timings().totalMs() + " ms.");
        md.add("Multiplicité : " + mult.assetsConsidered() + " actifs (" + mult.assetsOptimized() + " optimisés), " + mult.searches() + " recherches, "
                + mult.searchTrials() + " essais, " + mult.oosReplays() + " rejeux hors échantillon, cadences " + mult.cadencesCompared() + ". "
                + r.significanceNote());
        for (var a : r.assets()) {
            md.add("");
            md.add("## " + a.asset() + " — " + a.status() + (a.statusReason() == null ? "" : " (" + a.statusReason() + ")") + " — " + a.verdict().decision());
            md.add("Source " + a.source() + " ; motif : " + String.join(" ; ", a.verdict().reasons()));
            if (!a.history().isEmpty()) {
                md.add("Historique : " + a.history());
            }
            md.add("Preset en place : " + a.inPlace());
            md.add("Gelés : " + a.params().stream().filter(PresetParams.ParamInfo::frozen).map(p -> p.name() + " (" + p.reason() + ")").toList());
            md.add("| Pli (fin) | Décision | Gain OOS challenger % | Gain OOS preset % | Δ pts | Expo moy. chall. / preset % | Timing pur chall. / preset % | "
                    + "Excès timing pts | Vetos test chall. | Essais | Gagné |");
            md.add("|---|---|---|---|---|---|---|---|---|---|---|");
            for (var f : a.folds()) {
                md.add("| " + f.trainEnd() + " | " + f.foldDecision() + (f.foldReason() == null ? "" : " [" + f.foldReason() + "]") + " | " + pct(f.testGainChallengerPct())
                        + " | " + pct(f.testGainPresetPct()) + " | " + pct(f.deltaPts()) + " | " + pct(f.avgExposureChallengerPct()) + " / " + pct(f.avgExposurePresetPct())
                        + " | " + pct(f.pureTimingChallengerPct()) + " / " + pct(f.pureTimingPresetPct()) + " | " + pct(f.timingExcessPts()) + " | "
                        + f.testVetoesChallenger() + (f.testVeto() ? " BLOQUANT" : "") + " | " + f.trials() + " | " + (f.won() ? "oui" : "non") + " |");
            }
            md.add("Verdict : " + a.verdict().decision() + " — plis gagnés " + a.verdict().wins() + "/" + a.verdict().usableFolds() + ", entraînement vetoé "
                    + a.verdict().trainBlockedFolds() + "/" + a.verdict().usableFolds() + ", médiane Δ OOS " + pct(a.verdict().medianDeltaPts()) + " pts.");
        }
        for (var c : r.cadences()) {
            md.add("");
            md.add("## Cadence " + c.cadenceDays() + " j — processus bat le preset statique : " + c.processBeatsStatic());
            c.reasons().forEach(x -> md.add("- " + x));
            md.add("| Actif | Segments (évalués / prévus) | Challenger / preset gardé | Gain preset statique % | Gain chaîne % | Δ cumulé pts | Segments > preset | Entr. vetoé % |");
            md.add("|---|---|---|---|---|---|---|---|");
            c.assets().forEach(a -> md.add("| " + a.asset() + " | " + a.segmentsEvaluated() + " / " + a.segmentsPlanned() + " | " + a.segmentsChallenger() + " / "
                    + a.segmentsKeptPreset() + " | " + pct(a.cumulativeGainPresetPct()) + " | " + pct(a.cumulativeGainProcessPct()) + " | " + pct(a.cumulativeDeltaPts())
                    + " | " + a.positiveSegments() + " | " + String.format(Locale.ROOT, "%.0f", 100 * a.trainBlockedShare()) + " |"));
        }
        return md;
    }

    // ---------------------------------------------------------------- calibrage de la politique L2 (étape 4)

    @Test
    @DisplayName("Calibrage L2 : 4 profils, plis walk-forward annuels, wallet de référence BTC + ETH + PAXG à cash commun")
    void policyCalibration() throws IOException {
        Assumptions.assumeTrue(mode("policy"));
        User user = users.findByUsername(USER).orElseThrow();
        ReferenceWallet wallet = loader.loadReferenceWallet(user, OptimizerRunRequest.policyL2(null, null, List.of(
                new OptimizerRunRequest.LinkRef("BTC", 1L), new OptimizerRunRequest.LinkRef("ETH", 1L),
                new OptimizerRunRequest.LinkRef("PAXG", 3L)), null, null, null));
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        PolicyCalibrationReport report;
        try {
            report = new PolicyCalibrator(pool).run(wallet, CalibrationConfig.defaults(), SearchControl.none());
        } finally {
            pool.shutdownNow();
        }
        Files.writeString(Path.of("target/policy-calibration.json"), report.toJson());
        List<String> md = policyMarkdown(report);
        Files.writeString(Path.of("target/policy-calibration.md"), String.join("\n", md) + "\n");
        md.forEach(System.out::println);
    }

    /** Variantes du protocole (mêmes entrées, même graine) : une seule chargement du wallet, un fichier par variante + synthèse. */
    private record Variant(String name, boolean trainDd, boolean dropOnStart, int autonomy, java.util.Map<String, Double> start, int testMonths,
                           List<LocalDate> foldEnds, long seed) {
        Variant(String name, boolean trainDd, boolean dropOnStart, int autonomy) {
            this(name, trainDd, dropOnStart, autonomy, java.util.Map.of(), 0, List.of(), 0L);
        }

        Variant(String name, boolean trainDd, boolean dropOnStart, int autonomy, java.util.Map<String, Double> start, int testMonths,
                List<LocalDate> foldEnds) {
            this(name, trainDd, dropOnStart, autonomy, start, testMonths, foldEnds, 0L);
        }
    }

    @Test
    @DisplayName("Variantes du calibrage L2 : veto d'entraînement, pli conservé, autonomie de la référence")
    void policyVariants() throws IOException {
        Assumptions.assumeTrue(mode("policy-variants"));
        User user = users.findByUsername(USER).orElseThrow();
        ReferenceWallet base = loader.loadReferenceWallet(user, OptimizerRunRequest.policyL2(null, null, List.of(
                new OptimizerRunRequest.LinkRef("BTC", 1L), new OptimizerRunRequest.LinkRef("ETH", 1L),
                new OptimizerRunRequest.LinkRef("PAXG", 3L)), null, null, null));
        int defaultAutonomy = base.autonomyDays();
        List<LocalDate> semi = List.of(LocalDate.parse("2023-05-15"), LocalDate.parse("2023-11-15"), LocalDate.parse("2024-05-15"),
                LocalDate.parse("2024-11-15"), LocalDate.parse("2025-05-15"), LocalDate.parse("2025-11-15"));
        List<Variant> all = new ArrayList<>(List.of(new Variant("V0-base", true, true, defaultAutonomy),
                new Variant("V1-sans-veto-entrainement", false, true, defaultAutonomy),
                new Variant("V2-pli-garde-si-depart-vetoe", true, false, defaultAutonomy),
                new Variant("V3-V1+V2", false, false, defaultAutonomy),
                new Variant("V4-reference-360j", true, true, 360),
                new Variant("V5-V1+V2+reference-360j", false, false, 360),
                new Variant("V6-V2+reference-360j", true, false, 360),
                new Variant("W1-V6+depart-multiple-0.5", true, false, 360, java.util.Map.of(L2Params.BASE_MULTIPLIER, 0.5), 0, List.of()),
                new Variant("W2-V6+depart-bandes-defensives", true, false, 360,
                        java.util.Map.of(L2Params.BULL_MAX, 70.0, L2Params.BEAR_MAX, 15.0), 0, List.of()),
                new Variant("W3-V6+W1+W2", true, false, 360, java.util.Map.of(L2Params.BASE_MULTIPLIER, 0.5, L2Params.BULL_MAX, 70.0,
                        L2Params.BEAR_MAX, 15.0), 0, List.of()),
                new Variant("A1-V6+autonomie-180j", true, false, 180),
                new Variant("A2-V6+autonomie-720j", true, false, 720),
                new Variant("M6-V6+6-plis-test-6-mois", true, false, 360, java.util.Map.of(), 6, semi),
                new Variant("X1-W1+6-plis", true, false, 360, java.util.Map.of(L2Params.BASE_MULTIPLIER, 0.5), 6, semi),
                new Variant("X2-W3+6-plis", true, false, 360, java.util.Map.of(L2Params.BASE_MULTIPLIER, 0.5, L2Params.BULL_MAX, 70.0,
                        L2Params.BEAR_MAX, 15.0), 6, semi),
                new Variant("X3-A2+6-plis", true, false, 720, java.util.Map.of(), 6, semi)));
        for (long seed : new long[]{111L, 222L, 333L, 444L}) {
            all.add(new Variant("S" + seed + "-M6", true, false, 360, java.util.Map.of(), 6, semi, seed));
            all.add(new Variant("S" + seed + "-X2", true, false, 360, java.util.Map.of(L2Params.BASE_MULTIPLIER, 0.5, L2Params.BULL_MAX, 70.0,
                    L2Params.BEAR_MAX, 15.0), 6, semi, seed));
        }
        List<Variant> variants = all.stream()
                .filter(v -> System.getProperty("optimizer.only", "").isBlank()
                        || java.util.Arrays.stream(System.getProperty("optimizer.only").split(",")).anyMatch(v.name()::startsWith)).toList();
        List<String> summary = new ArrayList<>();
        summary.add("| Variante | Départ vetoé entr. | Plis GARDER_DEPART/ENTR. | Plis gagnés P/E/D/F | Médiane OOS % P/E/D/F | Plis avec veto test | Pénalité BTC/ETH (part) | Verdicts |");
        summary.add("|---|---|---|---|---|---|---|---|");
        for (Variant v : variants) {
            ReferenceWallet wallet = new ReferenceWallet(base.inputs(), v.autonomy());
            ExecutorService pool = Executors.newFixedThreadPool(POOL);
            PolicyCalibrationReport r;
            try {
                r = new PolicyCalibrator(pool).run(wallet, configOf(v), SearchControl.none());
            } finally {
                pool.shutdownNow();
            }
            Files.writeString(Path.of("target/policy-" + v.name() + ".md"), String.join("\n", policyMarkdown(r)) + "\n");
            int folds = r.profiles().stream().mapToInt(p -> p.folds().size()).sum();
            long startVetoed = r.profiles().stream().flatMap(p -> p.folds().stream()).filter(f -> !f.trainVetoesStart().isEmpty()).count();
            long blocked = r.profiles().stream().flatMap(p -> p.folds().stream()).filter(f -> OptimizerDefaults.FOLD_TRAIN_VETOED.equals(f.foldReason())).count();
            long testVeto = r.profiles().stream().flatMap(p -> p.folds().stream()).filter(f -> f.testVeto()).count();
            summary.add("| " + v.name() + " | " + startVetoed + "/" + folds + " | " + blocked + "/" + folds + " | "
                    + String.join("/", r.profiles().stream().map(p -> p.verdict().wins() + "/" + p.folds().size()).toList()) + " | "
                    + String.join(" / ", r.profiles().stream().map(p -> pct(p.verdict().medianTestGainPct())).toList()) + " | " + testVeto + "/" + folds + " | "
                    + String.join(" ; ", r.penaltyMeasure().stream().map(s -> s.asset() + " " + String.format(Locale.ROOT, "%.0f %%",
                    100 * (s.medianShareOfAbsScore() == null ? 0 : s.medianShareOfAbsScore()))).toList()) + " | "
                    + String.join(" ", r.profiles().stream().map(p -> p.verdict().decision()).toList()) + " |");
            System.out.println("VARIANT " + v.name() + " " + summary.getLast());
        }
        Files.writeString(Path.of("target/policy-variants.md"), String.join("\n", summary) + "\n");
    }

    private static CalibrationConfig configOf(Variant v) {
        CalibrationConfig c = CalibrationConfig.defaults().withVariant(v.trainDd(), v.dropOnStart()).withStart(v.start());
        if (v.seed() != 0L) {
            c = c.withSeed(v.seed());
        }
        return v.foldEnds().isEmpty() ? c : c.withFolds(v.foldEnds(), v.testMonths());
    }

    private static String pct(Double v) {
        return v == null ? "n/a" : String.format(Locale.ROOT, "%+.2f", v);
    }

    private static List<String> policyMarkdown(PolicyCalibrationReport r) {
        List<String> md = new ArrayList<>();
        var in = r.inputs();
        md.add("Capital " + in.cash0() + " USDC ; autonomie " + in.autonomyDays() + " j ; graine " + in.seed() + " ; pool " + POOL + " threads ; λ "
                + in.dispersionPenalty() + " ; essais (tous plis et profils) " + r.trials() + " ; rejeux hors recherche " + r.evaluationsOutsideSearch()
                + " ; temps total " + r.timings().totalMs() + " ms.");
        md.add("");
        md.add("## Liens et sources");
        in.links().forEach(l -> md.add("- " + l.asset() + " (lien #" + l.bindingId() + ") : source " + l.source() + ", multiplicateur moyen "
                + l.meanMultiplier() + ", base de référence (wallet complet) " + l.referenceBase()));
        md.add("");
        md.add("## Plis");
        in.folds().forEach(f -> md.add("- Entraînement jusqu'au " + f.trainEnd() + ", test " + f.testFrom() + " → " + f.testEnd() + " : liens " + f.included()
                + (f.excluded().isEmpty() ? "" : " ; EXCLUS " + f.excluded()) + (f.history().isEmpty() ? "" : " ; HISTORIQUE " + f.history()) + " ; bases " + f.referenceBases() + " ; empreintes " + f.trainFingerprints()));
        for (ProfileReport p : r.profiles()) {
            md.add("");
            md.add("## Profil " + p.profile() + " — " + p.verdict().decision());
            md.add("Motif : " + String.join(" ; ", p.verdict().reasons()) + ". Plis gagnés " + p.verdict().wins() + "/" + in.folds().size()
                    + " (majorité " + p.verdict().majority() + "), médiane hors échantillon " + pct(p.verdict().medianTestGainPct()) + " % du capital, veto en test "
                    + p.verdict().vetoInTest() + ".");
            md.add("Départ : " + p.start().values());
            md.add("| Pli (fin) | Liens | Retenu | Score entr. (retenu / départ) | Plateau | Gain OOS retenu % | Gain OOS départ % | Δ pts | DD test retenu / départ % "
                    + "| Vetos test retenu | Timing pur retenu / départ % | Essais | Gagné |");
            md.add("|---|---|---|---|---|---|---|---|---|---|---|---|---|");
            for (FoldResult f : p.folds()) {
                md.add("| " + f.trainEnd() + " | " + f.included() + " | " + (f.chosen() == null ? "—" : f.chosen().values()) + " | "
                        + String.format(Locale.ROOT, "%.2f / %.2f", f.trainScoreChosen(), f.trainScoreStart()) + (f.trainVetoed() ? " VETO " + f.trainVetoes() : "") + (f.trainVetoesStart().isEmpty() ? "" : " départ VETO " + f.trainVetoesStart())
                        + " | " + String.format(Locale.ROOT, "%.2f (%d/%d)%s", f.plateauScore(), f.plateauSize(), f.plateauNeighbors(), f.robust() ? " robuste" : "")
                        + " | " + pct(f.testGainChosenPct()) + " | " + pct(f.testGainStartPct()) + " | " + pct(f.deltaVsStartPts()) + " | "
                        + String.format(Locale.ROOT, "%.1f / %.1f", f.testMaxDrawdownChosenPct(), f.testMaxDrawdownStartPct()) + " | " + f.testVetoesChosen()
                        + (f.testVeto() ? " BLOQUANT" : "") + " | " + pct(f.pureTimingChosenPct()) + " / " + pct(f.pureTimingStartPct()) + " | " + f.trials()
                        + " | " + (f.won() ? "oui" : "non") + (f.foldReason() == null ? "" : " [" + f.foldDecision() + " " + f.foldReason() + "]") + (f.note() == null ? "" : " (" + f.note() + ")") + " |");
            }
            md.add("Sensibilités (effet en pts de score) : " + p.folds().stream().filter(f -> f.chosen() != null).map(f -> f.trainEnd() + " "
                    + f.sensitivities().stream().map(x -> x.name() + "=" + String.format(Locale.ROOT, "%.2f", x.effect())).toList()).toList());
            md.add("Stabilité des paramètres retenus (étendue / largeur de l'espace) : " + p.stability().stream()
                    .map(x -> x.name() + " " + x.values() + " (" + String.format(Locale.ROOT, "%.0f %%", 100 * x.rangeShare()) + ")").toList());
            md.add("Recommandé : " + (p.recommended() == null ? "aucun (garder le départ)" : p.recommended().values()));
        }
        md.add("");
        md.add("## Mesure 4.0 B — part de la pénalité de dispersion (au point de départ, actif seul)");
        r.penaltyMeasure().forEach(s -> {
            md.add("**" + s.asset() + "** : pénalité médiane " + String.format(Locale.ROOT, "%.2f", s.medianPenalty()) + " pt ; score brut médian "
                    + String.format(Locale.ROOT, "%.2f", s.medianRawScore()) + " ; part médiane du score absolu " + (s.medianShareOfAbsScore() == null ? "n/a"
                    : String.format(Locale.ROOT, "%.0f %%", 100 * s.medianShareOfAbsScore())) + " ; part médiane de l'amplitude " + String.format(Locale.ROOT, "%.0f %%",
                    100 * s.medianShareOfAmplitude()) + " ; mesures > 50 % : " + s.measuresOverAlert() + "/" + s.measures().size() + " ; alerte " + s.alert()
                    + ". " + s.proposal());
            md.add("| Profil | Pli | Gains par fenêtre % | Médiane | Dispersion | Pénalité | Score brut | Part score abs. | Part amplitude |");
            md.add("|---|---|---|---|---|---|---|---|---|");
            s.measures().forEach(m -> md.add("| " + m.profile() + " | " + m.trainEnd() + " | " + m.windowGainsPct() + " | " + pct(m.medianPct()) + " | "
                    + String.format(Locale.ROOT, "%.2f", m.dispersionPct()) + " | " + String.format(Locale.ROOT, "%.2f", m.penalty()) + " | "
                    + String.format(Locale.ROOT, "%.2f", m.rawScore()) + " | " + (m.shareOfAbsScore() == null ? "n/a" : String.format(Locale.ROOT, "%.0f %%",
                    100 * m.shareOfAbsScore())) + " | " + String.format(Locale.ROOT, "%.0f %%", 100 * m.shareOfAmplitude()) + " |"));
        });
        md.add("");
        md.add("## Temps (ms) : recherche / évaluations / ms par run");
        r.timings().folds().forEach(t -> md.add("- " + t.profile() + " " + t.trainEnd() + " : " + t.searchMs() + " / " + t.evaluationMs() + " / "
                + String.format(Locale.ROOT, "%.1f", t.msPerRun())));
        return md;
    }

    private static List<String> windowTable(String title, ScoreReport r) {
        List<String> md = new ArrayList<>();
        md.add("");
        md.add("**" + title + "** — score " + String.format(Locale.ROOT, "%.2f", r.score()) + (r.vetoed() ? " VETO " + r.vetoes() : "")
                + (r.excluded().isEmpty() ? "" : " ; exclues : " + r.excluded()));
        md.add("| Fenêtre | Du | Au | Final | DCA fixe | Gain % | DD max % | Expo moy. % | Exposition | Timing | Frais | Bloqués |");
        md.add("|---|---|---|---|---|---|---|---|---|---|---|---|");
        for (WindowReport w : r.windows()) {
            md.add(String.format(Locale.ROOT, "| %s | %s | %s | %.0f | %.0f | %+.2f | %.1f | %.1f | %+.0f | %+.0f | %+.0f | %d |", w.name(), w.from(),
                    w.to(), w.finalValue(), w.fixedFinalValue(), w.gainPct(), w.maxDrawdownPct(), w.avgExposurePct(), w.split().exposure(),
                    w.split().timing(), w.split().fees(), w.blockedDays()));
        }
        return md;
    }

    @Test
    @DisplayName("Étape D1a : un preset existant (BTC, ETH, PAXG) transfère-t-il sur un actif jamais vu ? 36 paires, aucun réglage, un seul run")
    void transferPresets() throws IOException {
        Assumptions.assumeTrue(mode("transfer"));
        User user = users.findByUsername(USER).orElseThrow();
        LocalDate end = LocalDate.parse(System.getProperty("optimizer.end", "2026-11-22"));
        TransferConfig cfg = TransferConfig.defaults();
        Path dir = Path.of(BenchCandleStore.DEFAULT_DIR);
        List<BenchCandleStore.Entry> news = BenchCandleStore.manifest(dir);
        int pairCount = (CASES.size() + news.size()) * TransferStudy.PRESET_ASSETS.size();
        double minutes = cfg.worstCaseMinutes(pairCount);
        String plan = String.format(Locale.ROOT, "D1a : %d paires (%d actifs x %d presets) ; au pire %.2f min en série (pool de %d : plus court) ; seuil %.0f min.",
                pairCount, CASES.size() + news.size(), TransferStudy.PRESET_ASSETS.size(), minutes, POOL, cfg.budgetMinutes());
        Files.writeString(Path.of("target/transfer-presets-plan.txt"), plan + "\n");
        System.out.println(plan);
        if (minutes > cfg.budgetMinutes() && !Boolean.getBoolean("optimizer.transfer.confirm")) {
            System.out.println("ARRET : estimation > 10 min, confirmation requise (-Doptimizer.transfer.confirm=true).");
            return;
        }
        long t0 = System.nanoTime();
        List<TransferStudy.Source> sources = new ArrayList<>();
        List<TransferStudy.Target> targets = new ArrayList<>();
        Map<String, ScorerInputs> loaded = new java.util.LinkedHashMap<>();
        for (Case c : CASES) {
            ScorerInputs in = loader.load(user, new OptimizerRunRequest(c.asset(), c.walletId(), c.cash0(), end, PROFILE, null, null, null));
            loaded.put(c.asset(), in);
            ScorerInputs.AssetInput a = in.assets().getFirst();
            Double linkBase = a.template().linkBaseAmount();
            double refBase = linkBase != null && linkBase > 0 ? linkBase : a.template().sets()[0].globals().baseAmount();
            sources.add(new TransferStudy.Source(c.asset(), a.template().sets(), a.template().windowMonths(), refBase / c.cash0()));
            targets.add(new TransferStudy.Target(c.asset(), a.source(), a.template().candles()));
        }
        var limits = loaded.values().iterator().next().limits();
        List<TransferReport.AssetInfo> infos = new ArrayList<>();
        Map<String, Double> atr = new java.util.LinkedHashMap<>();
        for (TransferStudy.Target t : targets) {
            double a = TransferStudy.medianAtrPct(t.candles(), cfg.atrPeriod());
            atr.put(t.asset(), a);
            infos.add(new TransferReport.AssetInfo(t.asset(), "CONTROLE", t.sourceLabel(), CandleFingerprint.of(t.asset(), t.candles(), t.lastDay()), a));
        }
        for (BenchCandleStore.Entry e : news) {
            BenchCandleStore.Bench b = BenchCandleStore.load(dir, e.asset());
            TransferStudy.Target t = new TransferStudy.Target(e.asset(), b.sourceLabel(), b.candles());
            targets.add(t);
            double a = TransferStudy.medianAtrPct(t.candles(), cfg.atrPeriod());
            atr.put(t.asset(), a);
            infos.add(new TransferReport.AssetInfo(t.asset(), "NOUVEAU", b.sourceLabel(), b.fingerprint(), a));
        }
        List<TransferStudy.PairResult> pairs;
        ExecutorService pool = Executors.newFixedThreadPool(POOL);
        try {
            pairs = TransferStudy.runAll(targets, sources, cfg, limits, pool);
        } finally {
            pool.shutdown();
        }
        TransferStudy.Verdict verdict = TransferStudy.verdict(pairs, atr, cfg);
        List<TransferReport.Drift> drift = new ArrayList<>();
        for (TransferStudy.Target t : targets.subList(0, CASES.size())) {
            ScorerInputs in = loaded.get(t.asset());
            TuneBlocks.Block b = TuneBlocks.build(t.lastDay(), cfg.blockMonths(), cfg.blockCount()).getFirst();
            SensitivityEvaluator ev = new SensitivityEvaluator(in.withEndDate(b.to()), cfg.blockMonths(), b.from());
            SensitivityEvaluator.Parity p = ev.parity(SwitchCutStudy.withoutAth(ev.template().sets()), false, 0, null);
            Double loaderGain = p == null ? null : p.preset().pnlPct();
            Double rebuilt = pairs.stream().filter(x -> x.target().equals(t.asset()) && x.preset().equals(t.asset())).findFirst()
                    .flatMap(x -> x.blocks().stream().filter(y -> y.valid() && y.index() == 0).findFirst()).map(TransferStudy.BlockDelta::presetGain).orElse(null);
            drift.add(new TransferReport.Drift(t.asset(), loaderGain, rebuilt, loaderGain == null || rebuilt == null ? null : rebuilt - loaderGain));
        }
        long nPairsOos = pairs.stream().filter(x -> !x.inSample()).count();
        long blocks = pairs.stream().mapToLong(x -> x.blocks().stream().filter(TransferStudy.BlockDelta::valid).count()).sum();
        long replays = pairs.stream().mapToLong(TransferStudy.PairResult::replays).sum();
        List<String> notes = new ArrayList<>();
        notes.add("Trend : celle du live pour un actif sans réglage dédié = « Trend de base » (RainbowLiveTrendConfigs.defaults) : TrendMixCalculator.Params.defaults() "
                + "(fenêtres 14 / 30 / 60, pente 400, enter 0,30, exit 0,10, confirm 10, SMA 100, ATR 5 x 1,25) + RangeMapping.KEEP_PREVIOUS ; identique pour les 12 actifs.");
        notes.add("Presets : jeux Bear / Bull live de BTC, ETH, PAXG lus par le chargeur du rejeu (DB), joués tels quels, modulation ATH désactivée (preset pur, comme E1) ; "
                + "montant de base = taux de base du lien source (base du lien / capital de son wallet, comme B' / E1 x1) x capital " + cfg.cash0() + " identique pour les 36 paires ; exposition du preset rapportée par bloc.");
        notes.add("Bougies : BTC / ETH / PAXG = bougies habituelles du rejeu (source indiquée par actif) ; 9 nouveaux = Binance USDT, stockage bench dédié (fichiers, manifeste, "
                + "étiquette " + BenchCandleStore.SOURCE_LABEL + ", empreinte), jamais lus par le live.");
        notes.add("Multiplicité : une configuration, un run, " + pairs.size() + " paires fixées d'avance (" + nPairsOos + " hors échantillon, " + (pairs.size() - nPairsOos)
                + " dans l'échantillon exclues du verdict) ; " + blocks + " blocs valides au total ; " + cfg.shiftCount() + " décalages de départ par plage ; " + replays + " rejeux.");
        notes.add("Bande de bruit : largeur = P80 des " + cfg.shiftCount() + " décalages (0-" + cfg.shiftMaxDays() + " j) du DCA calé moins le DCA calé non décalé ; Δ médian doit dépasser "
                + "la médiane de ces largeurs sur les blocs.");
        notes.add("Règle 3 : actifs hors des 3 sources seulement (pour une source le preset le plus proche est le sien) ; ATR " + cfg.atrPeriod() + " (RMA) en % du cours, médiane sur l'historique complet de l'actif ; "
                + "distance = |ln(rapport des ATR %)| ; aucune donnée de test utilisée pour le choix.");
        notes.add("Limites : cryptos fortement corrélées (nombre d'actifs indépendants bien inférieur à 12) ; biais de survie (actifs encore listés) ; peu de blocs par actif ; "
                + "quasi un seul grand bear (2021-22) ; Binance USDT contre USDC des presets ; coûts simplifiés du simulateur.");
        TransferReport report = new TransferReport(TransferReport.DEFINITION, cfg, infos, pairs, verdict, drift, notes, (System.nanoTime() - t0) / 1_000_000);
        Files.writeString(Path.of("target/transfer-presets.json"), report.toJson());
        Files.writeString(Path.of("target/transfer-presets.md"), report.toMarkdown());
        System.out.println(report.toMarkdown());
    }
}
