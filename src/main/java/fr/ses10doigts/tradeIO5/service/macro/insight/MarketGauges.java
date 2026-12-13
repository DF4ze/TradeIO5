package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.service.macro.MacroHistoryService;
import fr.ses10doigts.tradeIO5.service.macro.MacroLiquidityService;
import fr.ses10doigts.tradeIO5.service.macro.MacroSnapshotService;
import fr.ses10doigts.tradeIO5.service.macro.MacroVideoService;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Deux jauges continues de -1 (défavorable au BTC) à +1 : Macro et Crypto. Chaque entrée varie linéairement jusqu'à sa
 * saturation ; une entrée absente sort de la moyenne. Le score macro ne lit que des séries quotidiennes : il est rejouable.
 */
final class MarketGauges {

    static final String MACRO = "MACRO";
    static final String CRYPTO = "CRYPTO";

    private record Part(double value, double weight, String fact) {
    }

    private MarketGauges() {
    }

    static MarketAssessment.Gauge macro(MarketInsightRules.Inputs in) {
        List<Part> parts = new ArrayList<>();
        Double vix = MarketInsightRules.last(in, IndicatorType.VIX.name());
        if (vix != null) {
            add(parts, (21 - vix) / 4, 1, "VIX " + MarketInsightRules.num(vix, 1));
        }
        Double yield = MarketInsightRules.change(in, IndicatorType.REAL_YIELD.name(), 30);
        if (yield != null) {
            add(parts, -yield / 0.25, 1, "taux réel " + MarketInsightRules.signed(yield, 2) + " pt / 30 j");
        }
        trend(parts, in, IndicatorType.DXY, -2, "dollar");
        trend(parts, in, IndicatorType.NASDAQ, 6, "Nasdaq");
        trend(parts, in, IndicatorType.SP500, 4, "S&P 500");
        return gauge(MACRO, "Macro", parts);
    }

    static MarketAssessment.Gauge crypto(MarketInsightRules.Inputs in) {
        List<Part> parts = new ArrayList<>();
        derivatives(parts, in);
        MacroSnapshotService.Item stable = MarketInsightRules.item(in, IndicatorType.STABLECOIN_MARKET_CAP);
        if (stable != null && stable.value() != null && stable.previous() != null && stable.previous() != 0) {
            double pct = (stable.value() / stable.previous() - 1) * 100;
            add(parts, pct, 25, "stablecoins " + MarketInsightRules.signed(pct, 2) + " % / 7 j");
        }
        MacroLiquidityService.Liquidity book = in.liquidity();
        if (book != null && book.price() != null) {
            double bids = MarketInsightRules.near(book.bids(), book);
            double asks = MarketInsightRules.near(book.asks(), book);
            if (bids + asks > 0) {
                double imbalance = (bids - asks) / (bids + asks);
                add(parts, imbalance / 0.5, 15, "murs : déséquilibre " + MarketInsightRules.signed(imbalance, 2));
            }
        }
        Double fear = MarketInsightRules.fearGreed(in);
        if (fear != null) {
            // contrarien : la peur est favorable
            add(parts, (50 - fear) / 35, 20, "Fear & Greed " + MarketInsightRules.num(fear, 0));
        }
        List<MacroVideoService.View> views = in.views() == null ? List.of() : in.views().stream()
                .filter(s -> MarketInsightRules.SYMBOL.equals(s.symbol()))
                .flatMap(s -> s.views().stream())
                .toList();
        int voices = views.stream().mapToInt(MacroVideoService.View::channels).sum();
        if (voices > 0) {
            double mean = views.stream().mapToDouble(v -> v.score() * v.channels()).sum() / voices;
            add(parts, mean, 15, "avis YouTube " + MarketInsightRules.signed(mean, 2));
        }
        return gauge(CRYPTO, "Crypto / BTC", parts);
    }

    /** Une seule entrée « dérivés » (poids 25) : moyenne du funding, du long / short et de l'Open Interest. */
    private static void derivatives(List<Part> parts, MarketInsightRules.Inputs in) {
        List<Double> values = new ArrayList<>();
        List<String> facts = new ArrayList<>();
        Double funding = MarketInsightRules.last(in, IndicatorType.FUNDING_RATE.name());
        if (funding != null) {
            values.add(clamp((0.01 - funding) / 0.03));
            facts.add("funding " + MarketInsightRules.signed(funding, 4) + " %");
        }
        Double ratio = MarketInsightRules.last(in, MacroHistoryService.LONG_SHORT_RATIO);
        if (ratio != null) {
            values.add(clamp((1.45 - ratio) / 0.55));
            facts.add("long / short " + MarketInsightRules.num(ratio, 2));
        }
        Double interest = MarketInsightRules.changePct(in, IndicatorType.OPEN_INTEREST.name(), 7);
        if (interest != null) {
            // seul un levier qui s'ajoute côté acheteur pèse
            values.add(funding != null && funding > 0.01 ? -Math.max(0, clamp(interest / 20)) : 0.0);
            facts.add("Open Interest " + MarketInsightRules.signed(interest, 1) + " % / 7 j");
        }
        if (!values.isEmpty()) {
            add(parts, values.stream().mapToDouble(Double::doubleValue).average().orElse(0), 25, String.join(", ", facts));
        }
    }

    /** Score macro jour par jour, recalculé sur chaque jour coté du VIX avec les seules données connues ce jour-là. */
    static List<DailyPoint> macroHistory(MacroHistoryService.History history) {
        List<DailyPoint> out = new ArrayList<>();
        if (history == null) {
            return out;
        }
        List<LocalDate> days = history.series().stream()
                .filter(s -> IndicatorType.VIX.name().equals(s.code()))
                .flatMap(s -> s.points().stream())
                .map(DailyPoint::day)
                .toList();
        if (days.isEmpty()) {
            return out;
        }
        // les 30 premiers jours n'ont pas de recul suffisant
        LocalDate from = days.getFirst().plusDays(30);
        for (LocalDate day : days) {
            if (day.isBefore(from)) {
                continue;
            }
            var known = new MacroHistoryService.History(history.asOf(), history.series().stream()
                    .map(s -> new MacroHistoryService.Series(s.code(),
                            s.points().stream().filter(p -> !p.day().isAfter(day)).toList()))
                    .toList());
            Double value = macro(new MarketInsightRules.Inputs(history.asOf(), null, known, null, null, null)).value();
            if (value != null) {
                out.add(new DailyPoint(day, value));
            }
        }
        return out;
    }

    private static void trend(List<Part> parts, MarketInsightRules.Inputs in, IndicatorType type, double saturation, String name) {
        Double pct = MarketInsightRules.changePct(in, type.name(), 30);
        if (pct != null) {
            add(parts, pct / saturation, 1, name + " " + MarketInsightRules.signed(pct, 1) + " % / 30 j");
        }
    }

    private static void add(List<Part> parts, double value, double weight, String fact) {
        parts.add(new Part(clamp(value), weight, fact));
    }

    private static double clamp(double value) {
        return Math.max(-1, Math.min(1, value));
    }

    private static MarketAssessment.Gauge gauge(String code, String label, List<Part> parts) {
        double total = parts.stream().mapToDouble(Part::weight).sum();
        Double value = total == 0 ? null
                : Math.round(100 * parts.stream().mapToDouble(p -> p.value() * p.weight()).sum() / total) / 100.0;
        return new MarketAssessment.Gauge(code, label, value,
                parts.stream().map(p -> p.fact() + " => " + MarketInsightRules.signed(p.value(), 2)).toList());
    }
}
