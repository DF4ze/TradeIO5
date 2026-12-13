package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorParameters;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorResult;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.macro.MacroEventImpact;
import fr.ses10doigts.tradeIO5.service.tree.indicator.Indicator;
import fr.ses10doigts.tradeIO5.service.tree.indicator.IndicatorCredentialResolver;
import fr.ses10doigts.tradeIO5.service.tree.macro.MacroEventCalendarService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Photo des indicateurs macro pour l'accueil (lecture seule, aucun effet sur la stratégie). Partagée entre utilisateurs et gardée
 * {@link #TTL} en mémoire : le DXY coûte 6 crédits Twelve Data par calcul (palier gratuit : 8 par minute).
 * Un indicateur en échec garde sa dernière valeur connue, avec sa date.
 */
@Service
@Slf4j
public class MacroSnapshotService {

    static final Duration TTL = Duration.ofMinutes(30);
    private static final Duration EVENTS_HORIZON = Duration.ofDays(7);
    private static final int MAX_EVENTS = 5;

    /** Ordre d'affichage. */
    private static final List<IndicatorType> TYPES = List.of(IndicatorType.VIX, IndicatorType.REAL_YIELD, IndicatorType.DXY,
            IndicatorType.NASDAQ, IndicatorType.SP500, IndicatorType.STABLECOIN_MARKET_CAP, IndicatorType.FEAR_GREED);

    /** {@code value} nul = jamais obtenu depuis le démarrage. */
    public record Item(IndicatorType code, Double value, Double previous, Instant readAt) {
    }

    public record Event(String title, String country, Instant dateTime) {
    }

    public record Snapshot(Instant asOf, List<Item> indicators, List<Event> events) {
    }

    private final Map<IndicatorType, Indicator> indicators = new EnumMap<>(IndicatorType.class);
    private final IndicatorCredentialResolver credentialResolver;
    private final MacroEventCalendarService calendarService;
    private final Map<IndicatorType, Item> lastKnown = new EnumMap<>(IndicatorType.class);
    private Snapshot cached;

    public MacroSnapshotService(List<Indicator> allIndicators, IndicatorCredentialResolver credentialResolver,
                                MacroEventCalendarService calendarService) {
        allIndicators.stream().filter(i -> TYPES.contains(i.getType())).forEach(i -> indicators.put(i.getType(), i));
        this.credentialResolver = credentialResolver;
        this.calendarService = calendarService;
    }

    public synchronized Snapshot snapshot() {
        Instant now = Instant.now();
        if (cached == null || cached.asOf().plus(TTL).isBefore(now)) {
            cached = new Snapshot(now, TYPES.stream().map(type -> read(type, now)).toList(), events(now));
        }
        return cached;
    }

    private Item read(IndicatorType type, Instant now) {
        Indicator indicator = indicators.get(type);
        try {
            if (indicator != null) {
                IndicatorResult result = indicator.compute(null, IndicatorParameters.builder()
                        .credential(credentialResolver.resolve(type))
                        .numerics(Map.of()).strings(Map.of()).booleans(Map.of())
                        .build());
                if (result.isValid()) {
                    Item item = item(type, result, now);
                    lastKnown.put(type, item);
                    return item;
                }
            }
        } catch (RuntimeException e) {
            // message non logué : il peut contenir une URL avec clé
            log.warn("Macro : {} illisible ({})", type, e.getClass().getSimpleName());
        }
        return lastKnown.getOrDefault(type, new Item(type, null, null, null));
    }

    private static Item item(IndicatorType type, IndicatorResult result, Instant now) {
        Map<String, Double> values = result.getValues() == null ? Map.of() : result.getValues();
        return switch (type) {
            case FEAR_GREED -> new Item(type, values.get("now"), values.get("yesterday"), now);
            case STABLECOIN_MARKET_CAP -> new Item(type, values.get("total"), values.get("totalPrevWeek"), now);
            default -> new Item(type, result.getValue(), values.get("previous"), now);
        };
    }

    private List<Event> events(Instant now) {
        try {
            return calendarService.getEvents(now, now.plus(EVENTS_HORIZON)).stream()
                    .filter(e -> e.getImpact() == MacroEventImpact.HIGH)
                    .limit(MAX_EVENTS)
                    .map(e -> new Event(e.getTitle(), e.getCountry(), e.getDateTime()))
                    .toList();
        } catch (RuntimeException e) {
            log.warn("Macro : calendrier illisible ({})", e.getClass().getSimpleName());
            return List.of();
        }
    }
}
