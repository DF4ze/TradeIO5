package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.model.dto.tree.media.KeyLevel;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.service.macro.MacroHistoryService;
import fr.ses10doigts.tradeIO5.service.macro.MacroLiquidityService;
import fr.ses10doigts.tradeIO5.service.macro.MacroSnapshotService;
import fr.ses10doigts.tradeIO5.service.macro.MacroVideoService;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** Règles de lecture des indicateurs (BTC + macro). Sans état ni appel réseau : poids et seuils sont tous ici. */
final class MarketInsightRules {

    static final int MACRO_WEIGHT = 30;
    static final int DERIVATIVES_WEIGHT = 20;
    static final int LIQUIDITY_WEIGHT = 15;
    static final int MEDIA_WEIGHT = 15;
    static final int WALLS_WEIGHT = 10;
    static final int SENTIMENT_WEIGHT = 10;
    /** Note en valeur absolue sous laquelle le sentiment est neutre. */
    static final double NEUTRAL_BAND = 0.2;
    static final int MAX_WATCH = 5;
    static final String SYMBOL = "BTC";
    private static final Duration EVENT_HORIZON = Duration.ofHours(48);
    private static final double WALL_NEAR = 0.03;
    private static final double WALL_RANGE = 0.05;
    private static final Pattern US = Pattern.compile("(?i)US|USD");

    /** Tout ce que les règles lisent ; une source indisponible vaut {@code null}. */
    record Inputs(Instant now, MacroSnapshotService.Snapshot snapshot, MacroHistoryService.History history,
                  MacroLiquidityService.Liquidity liquidity, List<MacroVideoService.SymbolViews> views,
                  List<MacroVideoService.Video> videos) {
    }

    private MarketInsightRules() {
    }

    static MarketAssessment assess(Inputs in) {
        MarketAssessment.Block media = media(in);
        List<MarketAssessment.Block> blocks = List.of(macro(in), derivatives(in), liquidity(in), media, walls(in), sentiment(in));
        Double score = score(blocks);
        return new MarketAssessment(in.now(), score, sentimentOf(score), blocks, watch(in, blocks, media),
                List.of(MarketGauges.macro(in), MarketGauges.crypto(in)));
    }

    static Double score(List<MarketAssessment.Block> blocks) {
        int total = blocks.stream().filter(b -> b.verdict() != null).mapToInt(MarketAssessment.Block::weight).sum();
        if (total == 0) {
            return null;
        }
        int sum = blocks.stream().filter(b -> b.verdict() != null).mapToInt(b -> b.verdict() * b.weight()).sum();
        return Math.round(100.0 * sum / total) / 100.0;
    }

    static SignalType sentimentOf(Double score) {
        if (score == null || Math.abs(score) < NEUTRAL_BAND) {
            return SignalType.NEUTRAL;
        }
        return score > 0 ? SignalType.BULLISH : SignalType.BEARISH;
    }

    private static MarketAssessment.Block macro(Inputs in) {
        List<Integer> votes = new ArrayList<>();
        List<String> facts = new ArrayList<>();
        Double vix = last(in, IndicatorType.VIX.name());
        if (vix != null) {
            votes.add(vix < 17 ? 1 : vix > 25 ? -1 : 0);
            facts.add("VIX " + num(vix, 1));
        }
        Double yield = change(in, IndicatorType.REAL_YIELD.name(), 30);
        if (yield != null) {
            votes.add(yield < -0.10 ? 1 : yield > 0.10 ? -1 : 0);
            facts.add("taux réel " + signed(yield, 2) + " pt sur 30 j");
        }
        trend(in, IndicatorType.DXY, 1.0, -1, "dollar", votes, facts);
        trend(in, IndicatorType.NASDAQ, 3.0, 1, "Nasdaq", votes, facts);
        trend(in, IndicatorType.SP500, 2.0, 1, "S&P 500", votes, facts);
        Integer verdict = null;
        if (!votes.isEmpty()) {
            double mean = votes.stream().mapToInt(Integer::intValue).average().orElse(0);
            verdict = mean >= 0.34 ? 1 : mean <= -0.34 ? -1 : 0;
        }
        return block("MACRO", "Macro", verdict, MACRO_WEIGHT, facts);
    }

    /** {@code direction} : -1 quand la hausse de la série est défavorable. */
    private static void trend(Inputs in, IndicatorType type, double threshold, int direction, String name,
                              List<Integer> votes, List<String> facts) {
        Double pct = changePct(in, type.name(), 30);
        if (pct != null) {
            votes.add(direction * (pct > threshold ? 1 : pct < -threshold ? -1 : 0));
            facts.add(name + " " + signed(pct, 1) + " % sur 30 j");
        }
    }

    private static MarketAssessment.Block derivatives(Inputs in) {
        List<String> facts = new ArrayList<>();
        int sum = 0;
        boolean known = false;
        Double funding = last(in, IndicatorType.FUNDING_RATE.name());
        if (funding != null) {
            known = true;
            sum += funding > 0.03 ? -1 : funding < -0.005 ? 1 : 0;
            facts.add("funding " + signed(funding, 4) + " %");
        }
        Double ratio = last(in, MacroHistoryService.LONG_SHORT_RATIO);
        if (ratio != null) {
            known = true;
            sum += ratio > 2.0 ? -1 : ratio < 0.9 ? 1 : 0;
            facts.add("long / short " + num(ratio, 2));
        }
        Double interest = changePct(in, IndicatorType.OPEN_INTEREST.name(), 7);
        if (interest != null) {
            known = true;
            // du levier qui s'ajoute côté acheteur fragilise la hausse
            sum += interest > 10 && funding != null && funding > 0.01 ? -1 : 0;
            facts.add("Open Interest " + signed(interest, 1) + " % sur 7 j");
        }
        return block("DERIVATIVES", "Dérivés BTC", known ? Integer.signum(sum) : null, DERIVATIVES_WEIGHT, facts);
    }

    private static MarketAssessment.Block liquidity(Inputs in) {
        MacroSnapshotService.Item item = item(in, IndicatorType.STABLECOIN_MARKET_CAP);
        if (item == null || item.value() == null || item.previous() == null || item.previous() == 0) {
            return block("LIQUIDITY", "Liquidité", null, LIQUIDITY_WEIGHT, List.of());
        }
        double pct = (item.value() / item.previous() - 1) * 100;
        return block("LIQUIDITY", "Liquidité", pct > 0.5 ? 1 : pct < -0.5 ? -1 : 0, LIQUIDITY_WEIGHT,
                List.of("stablecoins " + signed(pct, 2) + " % sur 7 j"));
    }

    private static MarketAssessment.Block media(Inputs in) {
        List<MacroVideoService.View> views = in.views() == null ? List.of() : in.views().stream()
                .filter(s -> SYMBOL.equals(s.symbol()))
                .flatMap(s -> s.views().stream())
                .toList();
        int voices = views.stream().mapToInt(MacroVideoService.View::channels).sum();
        if (voices == 0) {
            return block("MEDIA", "Avis YouTube", null, MEDIA_WEIGHT, List.of());
        }
        double mean = views.stream().mapToDouble(v -> v.score() * v.channels()).sum() / voices;
        int bullish = views.stream().mapToInt(MacroVideoService.View::bullish).sum();
        int bearish = views.stream().mapToInt(MacroVideoService.View::bearish).sum();
        return block("MEDIA", "Avis YouTube", mean >= NEUTRAL_BAND ? 1 : mean <= -NEUTRAL_BAND ? -1 : 0, MEDIA_WEIGHT,
                List.of("avis sur 14 j : " + bullish + " haussiers, " + bearish + " baissiers, sur " + voices));
    }

    private static MarketAssessment.Block walls(Inputs in) {
        MacroLiquidityService.Liquidity book = in.liquidity();
        if (book == null || book.price() == null) {
            return block("WALLS", "Murs BTC", null, WALLS_WEIGHT, List.of());
        }
        double bids = near(book.bids(), book);
        double asks = near(book.asks(), book);
        if (bids + asks == 0) {
            return block("WALLS", "Murs BTC", null, WALLS_WEIGHT, List.of());
        }
        double imbalance = (bids - asks) / (bids + asks);
        return block("WALLS", "Murs BTC", imbalance > 0.2 ? 1 : imbalance < -0.2 ? -1 : 0, WALLS_WEIGHT,
                List.of("à ± 5 % du cours : " + num(bids / 1e6, 1) + " M$ à l'achat, " + num(asks / 1e6, 1) + " M$ à la vente"));
    }

    static double near(List<MacroLiquidityService.Wall> walls, MacroLiquidityService.Liquidity book) {
        return walls.stream()
                .filter(w -> Math.abs(w.price() + book.step() / 2 - book.price()) <= book.price() * WALL_RANGE)
                .mapToDouble(MacroLiquidityService.Wall::amount)
                .sum();
    }

    private static MarketAssessment.Block sentiment(Inputs in) {
        Double value = fearGreed(in);
        if (value == null) {
            return block("SENTIMENT", "Fear & Greed", null, SENTIMENT_WEIGHT, List.of());
        }
        // lecture contrarienne, aux extrêmes seulement
        return block("SENTIMENT", "Fear & Greed", value < 25 ? 1 : value > 75 ? -1 : 0, SENTIMENT_WEIGHT,
                List.of("indice " + num(value, 0) + " / 100"));
    }

    private static List<MarketAssessment.WatchPoint> watch(Inputs in, List<MarketAssessment.Block> blocks,
                                                          MarketAssessment.Block media) {
        List<MarketAssessment.WatchPoint> out = new ArrayList<>();
        if (in.snapshot() != null) {
            in.snapshot().events().stream()
                    .filter(e -> e.dateTime().isAfter(in.now()) && e.dateTime().isBefore(in.now().plus(EVENT_HORIZON)))
                    // hors États-Unis, l'effet sur les cryptos est faible et indirect
                    .filter(e -> US.matcher(e.country()).matches())
                    .limit(2)
                    .forEach(e -> out.add(point("EVENT:" + e.title() + e.dateTime(),
                            "Annonce à fort impact sous 48 h : " + e.country() + " " + e.title())));
        }
        Double others = score(blocks.stream().filter(b -> b != media).toList());
        if (media.verdict() != null && others != null && media.verdict() * sentimentSign(others) < 0) {
            out.add(point("DIVERGENCE", "Les avis YouTube vont à l'inverse des indicateurs."));
        }
        Double funding = last(in, IndicatorType.FUNDING_RATE.name());
        if (funding != null && (funding > 0.03 || funding < -0.005)) {
            out.add(point("FUNDING:" + (funding > 0), "Funding extrême (" + signed(funding, 4) + " %) : risque de purge."));
        }
        Double fear = fearGreed(in);
        if (fear != null && (fear < 25 || fear > 75)) {
            out.add(point("FEAR_GREED:" + (fear > 75), "Fear & Greed à un extrême (" + num(fear, 0) + " / 100)."));
        }
        wallPoint(in, out);
        if (in.videos() != null) {
            in.videos().stream()
                    .flatMap(v -> v.keyLevels().stream()
                            .filter(l -> SYMBOL.equalsIgnoreCase(l.symbol()))
                            .map(l -> levelPoint(l, v.channel())))
                    .limit(2)
                    .forEach(out::add);
        }
        return out.stream().limit(MAX_WATCH).toList();
    }

    private static int sentimentSign(Double score) {
        return switch (sentimentOf(score)) {
            case BULLISH -> 1;
            case BEARISH -> -1;
            case NEUTRAL -> 0;
        };
    }

    /** Le plus gros mur à moins de 3 % du cours, tous côtés confondus. */
    private static void wallPoint(Inputs in, List<MarketAssessment.WatchPoint> out) {
        MacroLiquidityService.Liquidity book = in.liquidity();
        if (book == null || book.price() == null) {
            return;
        }
        List<MacroLiquidityService.Wall> all = new ArrayList<>(book.bids());
        all.addAll(book.asks());
        all.stream()
                .filter(w -> Math.abs(w.price() + book.step() / 2 - book.price()) <= book.price() * WALL_NEAR)
                .max((a, b) -> Double.compare(a.amount(), b.amount()))
                .ifPresent(w -> {
                    boolean above = w.price() + book.step() / 2 > book.price();
                    out.add(point("WALL:" + above + ":" + Math.round(w.price()),
                            "Mur " + (above ? "de vente" : "d'achat") + " proche vers " + num(w.price(), 0) + " $ ("
                                    + num(w.amount() / 1e6, 1) + " M$)."));
                });
    }

    private static MarketAssessment.WatchPoint levelPoint(KeyLevel level, String channel) {
        return point("LEVEL:" + level.level(), "Niveau cité par " + channel + " : " + level.level() + " (" + level.label() + ")");
    }

    private static MarketAssessment.WatchPoint point(String key, String text) {
        return new MarketAssessment.WatchPoint(key, text);
    }

    private static MarketAssessment.Block block(String code, String label, Integer verdict, int weight, List<String> facts) {
        return new MarketAssessment.Block(code, label, verdict, weight,
                facts.isEmpty() ? "Données indisponibles" : String.join(" · ", facts));
    }

    static MacroSnapshotService.Item item(Inputs in, IndicatorType type) {
        return in.snapshot() == null ? null : in.snapshot().indicators().stream()
                .filter(i -> i.code() == type)
                .findFirst()
                .orElse(null);
    }

    static Double fearGreed(Inputs in) {
        MacroSnapshotService.Item item = item(in, IndicatorType.FEAR_GREED);
        return item != null && item.value() != null ? item.value() : last(in, IndicatorType.FEAR_GREED.name());
    }

    private static List<DailyPoint> points(Inputs in, String code) {
        return in.history() == null ? List.of() : in.history().series().stream()
                .filter(s -> Objects.equals(s.code(), code))
                .findFirst()
                .map(MacroHistoryService.Series::points)
                .orElse(List.of());
    }

    static Double last(Inputs in, String code) {
        List<DailyPoint> points = points(in, code);
        return points.isEmpty() ? null : points.getLast().value();
    }

    /** Valeur au dernier jour daté d'au moins {@code days} jours avant le dernier point ; nul si l'historique est trop court. */
    private static Double reference(List<DailyPoint> points, int days) {
        if (points.isEmpty()) {
            return null;
        }
        LocalDate limit = points.getLast().day().minusDays(days);
        return points.reversed().stream()
                .filter(p -> !p.day().isAfter(limit))
                .findFirst()
                .map(DailyPoint::value)
                .orElse(null);
    }

    static Double change(Inputs in, String code, int days) {
        Double reference = reference(points(in, code), days);
        return reference == null ? null : last(in, code) - reference;
    }

    static Double changePct(Inputs in, String code, int days) {
        Double reference = reference(points(in, code), days);
        return reference == null || reference == 0 ? null : (last(in, code) / reference - 1) * 100;
    }

    static String num(double value, int digits) {
        return String.format(Locale.FRANCE, "%,." + digits + "f", value);
    }

    static String signed(double value, int digits) {
        return (value > 0 ? "+" : "") + num(value, digits);
    }
}
