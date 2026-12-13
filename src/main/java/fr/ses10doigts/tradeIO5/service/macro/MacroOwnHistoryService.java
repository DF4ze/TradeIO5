package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.entity.market.MacroDailyEntity;
import fr.ses10doigts.tradeIO5.model.entity.market.MacroWallEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.repository.market.MacroDailyRepository;
import fr.ses10doigts.tradeIO5.repository.market.MacroWallRepository;
import fr.ses10doigts.tradeIO5.service.doctor.JobOutcome;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Historique macro construit jour par jour, pour ce qu'aucune API ne restitue dans le temps (murs du carnet, capitalisation des
 * stablecoins) et pour garder les valeurs telles que vues. Un relevé par jour (UTC) : le dernier passage de la journée l'emporte.
 */
@Service
@RequiredArgsConstructor
public class MacroOwnHistoryService {

    public static final String BTC_PRICE = "BTC_PRICE";
    /** Séries lues dans l'historique Coinalyze, absentes de la photo « En ce moment ». */
    private static final Set<String> DERIVATIVES = Set.of(IndicatorType.OPEN_INTEREST.name(), IndicatorType.FUNDING_RATE.name(),
            MacroHistoryService.LONG_SHORT_RATIO);
    private static final String BID = "BID";
    private static final String ASK = "ASK";

    /** Distance au cours en deçà de laquelle une tranche n'est pas un mur : les ordres s'y accumulent toujours. */
    static final double NEAR = 0.01;

    /** Cours et plus gros mur d'achat / de vente (prix bas de la tranche) de chaque jour relevé. */
    public record Walls(List<DailyPoint> price, List<DailyPoint> bid, List<DailyPoint> ask) {
    }

    private final MacroSnapshotService snapshotService;
    private final MacroHistoryService historyService;
    private final MacroLiquidityService liquidityService;
    private final MacroDailyRepository dailyRepository;
    private final MacroWallRepository wallRepository;

    /** Relève les valeurs du jour ; une erreur par mesure indisponible. */
    @Transactional
    public JobOutcome record() {
        Instant now = Instant.now();
        LocalDate day = LocalDate.ofInstant(now, ZoneOffset.UTC);
        Map<String, Double> values = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        // une valeur gardée d'un jour précédent (source en panne) n'est pas recopiée sur aujourd'hui
        for (MacroSnapshotService.Item item : snapshotService.snapshot().indicators()) {
            if (item.value() != null && item.readAt() != null && LocalDate.ofInstant(item.readAt(), ZoneOffset.UTC).equals(day)) {
                values.put(item.code().name(), item.value());
            } else {
                missing.add(item.code().name());
            }
        }
        historyService.history().series().stream()
                .filter(s -> DERIVATIVES.contains(s.code()))
                .forEach(s -> {
                    if (s.points().isEmpty()) {
                        missing.add(s.code());
                    } else {
                        values.put(s.code(), s.points().getLast().value());
                    }
                });
        MacroLiquidityService.Liquidity liquidity = liquidityService.liquidity();
        if (liquidity.price() == null) {
            missing.add("LIQUIDITY");
        } else {
            values.put(BTC_PRICE, liquidity.price());
            wallRepository.deleteDay(day);
            liquidity.bids().forEach(w -> wallRepository.save(new MacroWallEntity(day, BID, w.price(), w.amount())));
            liquidity.asks().forEach(w -> wallRepository.save(new MacroWallEntity(day, ASK, w.price(), w.amount())));
        }
        values.forEach((metric, value) -> {
            MacroDailyEntity row = dailyRepository.findByMetricAndDay(metric, day).orElseGet(() -> new MacroDailyEntity(metric, day));
            row.setValue(value);
            row.setRecordedAt(now);
            dailyRepository.save(row);
        });
        String summary = values.size() + " mesure(s) relevée(s)" + (missing.isEmpty() ? "" : " ; indisponible(s) : " + String.join(", ", missing));
        return new JobOutcome(missing.size(), summary);
    }

    /** Un an de relevés d'une mesure. */
    public List<DailyPoint> points(String metric) {
        return dailyRepository.findByMetricAndDayAfterOrderByDay(metric, yearAgo()).stream()
                .map(r -> new DailyPoint(r.getDay(), r.getValue()))
                .toList();
    }

    public Walls walls() {
        Map<LocalDate, MacroWallEntity> bids = new TreeMap<>();
        Map<LocalDate, MacroWallEntity> asks = new TreeMap<>();
        List<DailyPoint> price = points(BTC_PRICE);
        Map<LocalDate, Double> priceByDay = new HashMap<>();
        price.forEach(p -> priceByDay.put(p.day(), p.value()));
        for (MacroWallEntity wall : wallRepository.findByDayAfterOrderByDay(yearAgo())) {
            Double mid = priceByDay.get(wall.getDay());
            if (mid != null && Math.abs(wall.getPrice() + MacroLiquidityService.STEP / 2 - mid) < mid * NEAR) {
                continue;
            }
            (BID.equals(wall.getSide()) ? bids : asks).merge(wall.getDay(), wall, (a, b) -> a.getAmount() >= b.getAmount() ? a : b);
        }
        return new Walls(price, prices(bids), prices(asks));
    }

    private static List<DailyPoint> prices(Map<LocalDate, MacroWallEntity> byDay) {
        return byDay.values().stream().map(w -> new DailyPoint(w.getDay(), w.getPrice())).toList();
    }

    private static LocalDate yearAgo() {
        return LocalDate.now(ZoneOffset.UTC).minusDays(366);
    }
}
