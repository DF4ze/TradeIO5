package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.model.entity.market.MacroDailyEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.repository.market.MacroDailyRepository;
import fr.ses10doigts.tradeIO5.service.macro.MacroHistoryService;
import fr.ses10doigts.tradeIO5.service.tree.indicator.IndicatorCredentialResolver;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.fred.FredHistoryProvider;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.yahoo.YahooFinanceHistoryProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Score macro jour par jour sur dix ans, pour le Rainbow et le simulateur. Les cinq séries sont conservées dans {@code macro_daily}
 * (préfixe {@value #PREFIX}) et rafraîchies au plus une fois par {@link #TTL}. Le score d'un jour n'utilise que ce qui était publié
 * ce jour-là au moment de la décision (23:55 UTC) : le taux réel FRED a au moins un jour de retard.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MacroScoreService {

    static final String PREFIX = "SRC_";
    static final Duration TTL = Duration.ofHours(1);
    private static final int YEARS = 10;
    private static final int FRED_POINTS = 2800;
    private static final int WINDOW_DAYS = 90;
    /** Au-delà, les cotations sont jugées périmées : pas de score. */
    static final int STALE_DAYS = 5;
    /** FRED publie avec retard : un jour de décalage et les fériés s'ajoutent au week-end. */
    static final int REAL_YIELD_STALE_DAYS = 7;
    /** Indicateurs à jour exigés (VIX compris) : en dessous, la moyenne des seuls présents n'est pas représentative. */
    static final int MIN_INDICATORS = 4;
    private static final String REAL_YIELD_SERIES = "DFII10";
    private static final List<IndicatorType> SERIES = List.of(IndicatorType.VIX, IndicatorType.REAL_YIELD, IndicatorType.DXY,
            IndicatorType.NASDAQ, IndicatorType.SP500);
    private static final Map<IndicatorType, String> YAHOO = Map.of(IndicatorType.VIX, "^VIX", IndicatorType.DXY, "DX-Y.NYB",
            IndicatorType.NASDAQ, "^IXIC", IndicatorType.SP500, "^GSPC");

    private final YahooFinanceHistoryProvider yahoo;
    private final FredHistoryProvider fred;
    private final IndicatorCredentialResolver credentialResolver;
    private final MacroDailyRepository repository;
    private Instant refreshedAt;

    /** Score d'un jour (nul si trop peu d'indicateurs à jour) et date de la cotation de chaque indicateur utilisable. */
    public record Reading(Double score, Map<String, LocalDate> inputs) {
    }

    /** Score des jours {@code from..to} (week-ends compris, sur les dernières cotations) ; un jour sans donnée fraîche est absent. */
    public Map<LocalDate, Double> scores(LocalDate from, LocalDate to) {
        refresh();
        Map<IndicatorType, TreeMap<LocalDate, Double>> series = load(from.minusDays(WINDOW_DAYS));
        Map<LocalDate, Double> out = new LinkedHashMap<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            Double score = reading(series, day).score();
            if (score != null) {
                out.put(day, score);
            }
        }
        return out;
    }

    /** Score du jour donné ; nul si les données manquent ou sont périmées. */
    public Double scoreFor(LocalDate day) {
        return readingFor(day).score();
    }

    /** Score du jour donné avec les indicateurs qui le composent (journal d'exécution). */
    public Reading readingFor(LocalDate day) {
        refresh();
        return reading(load(day.minusDays(WINDOW_DAYS)), day);
    }

    /** Premier jour disposant d'une cotation VIX en base (profondeur de l'historique) ; nul si vide. */
    public LocalDate historyFrom() {
        refresh();
        TreeMap<LocalDate, Double> vix = load(LocalDate.now(ZoneOffset.UTC).minusYears(YEARS + 1)).get(IndicatorType.VIX);
        return vix.isEmpty() ? null : vix.firstKey();
    }

    static Reading reading(Map<IndicatorType, TreeMap<LocalDate, Double>> series, LocalDate day) {
        List<MacroHistoryService.Series> fresh = new ArrayList<>();
        Map<String, LocalDate> inputs = new LinkedHashMap<>();
        series.forEach((type, points) -> {
            boolean realYield = type == IndicatorType.REAL_YIELD;
            LocalDate until = realYield ? day.minusDays(1) : day;
            LocalDate latest = points.floorKey(until);
            if (latest == null || latest.isBefore(day.minusDays(realYield ? REAL_YIELD_STALE_DAYS : STALE_DAYS))) {
                return;
            }
            MacroHistoryService.Series known = new MacroHistoryService.Series(type.name(),
                    points.subMap(day.minusDays(WINDOW_DAYS), true, until, true)
                            .entrySet().stream().map(e -> new DailyPoint(e.getKey(), e.getValue())).toList());
            // un historique trop court pour la variation sur 30 jours ne compte pas
            if (gauge(List.of(known)) != null) {
                fresh.add(known);
                inputs.put(type.name(), latest);
            }
        });
        boolean enough = inputs.containsKey(IndicatorType.VIX.name()) && inputs.size() >= MIN_INDICATORS;
        return new Reading(enough ? gauge(fresh) : null, inputs);
    }

    private static Double gauge(List<MacroHistoryService.Series> series) {
        return MarketGauges.macro(new MarketInsightRules.Inputs(Instant.EPOCH, null,
                new MacroHistoryService.History(Instant.EPOCH, series), null, null, null)).value();
    }

    private Map<IndicatorType, TreeMap<LocalDate, Double>> load(LocalDate after) {
        Map<IndicatorType, TreeMap<LocalDate, Double>> series = new LinkedHashMap<>();
        for (IndicatorType type : SERIES) {
            TreeMap<LocalDate, Double> points = new TreeMap<>();
            repository.findByMetricAndDayAfterOrderByDay(PREFIX + type.name(), after).forEach(r -> points.put(r.getDay(), r.getValue()));
            series.put(type, points);
        }
        return series;
    }

    /** Une source en panne laisse l'historique déjà en base (et sera retentée au passage suivant). */
    synchronized void refresh() {
        Instant now = Instant.now();
        if (refreshedAt != null && refreshedAt.plus(TTL).isAfter(now)) {
            return;
        }
        refreshedAt = now;
        for (IndicatorType type : SERIES) {
            try {
                List<DailyPoint> points = type == IndicatorType.REAL_YIELD
                        ? fetch(() -> fred.fetchHistory(credentialResolver.resolve(type), REAL_YIELD_SERIES, FRED_POINTS))
                        : fetch(() -> yahoo.fetchRange(credentialResolver.resolve(IndicatorType.VIX), YAHOO.get(type), YEARS + "y"));
                store(PREFIX + type.name(), points, now);
            } catch (RuntimeException e) {
                // message non logué : il peut contenir une URL avec clé
                log.warn("Historique macro {} non rafraîchi ({})", type, e.getClass().getSimpleName());
            }
        }
    }

    private static List<DailyPoint> fetch(Supplier<List<DailyPoint>> source) {
        List<DailyPoint> points = source.get();
        return points == null ? List.of() : points;
    }

    private void store(String metric, List<DailyPoint> points, Instant now) {
        if (points.isEmpty()) {
            return;
        }
        Map<LocalDate, MacroDailyEntity> stored = new HashMap<>();
        repository.findByMetricAndDayAfterOrderByDay(metric, points.getFirst().day().minusDays(1))
                .forEach(r -> stored.put(r.getDay(), r));
        Map<LocalDate, MacroDailyEntity> changed = new LinkedHashMap<>();
        for (DailyPoint point : points) {
            MacroDailyEntity row = stored.get(point.day());
            if (row == null) {
                row = new MacroDailyEntity(metric, point.day());
            } else if (row.getValue() == point.value()) {
                continue;
            }
            row.setValue(point.value());
            row.setRecordedAt(now);
            changed.put(point.day(), row);
        }
        if (!changed.isEmpty()) {
            repository.saveAll(changed.values());
        }
    }
}
