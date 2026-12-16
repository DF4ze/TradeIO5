package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class MacroScoreServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 16);

    private final Map<IndicatorType, TreeMap<LocalDate, Double>> series = new LinkedHashMap<>();

    /** Série plate (neutre hors VIX) sur 60 jours, arrêtée {@code age} jours avant {@link #DAY}. */
    private void put(IndicatorType type, double value, int age) {
        TreeMap<LocalDate, Double> points = new TreeMap<>();
        for (int i = age; i < age + 60; i++) {
            points.put(DAY.minusDays(i), value);
        }
        series.put(type, points);
    }

    private void putAll() {
        put(IndicatorType.VIX, 17, 0);
        put(IndicatorType.REAL_YIELD, 2, 1);
        put(IndicatorType.DXY, 100, 0);
        put(IndicatorType.NASDAQ, 100, 0);
        put(IndicatorType.SP500, 100, 0);
    }

    @Test
    void allIndicatorsFresh() {
        putAll();
        assertEquals(0.2, MacroScoreService.reading(series, DAY).score());
    }

    @Test
    void vixAloneGivesNoScore() {
        put(IndicatorType.VIX, 17, 0);
        assertNull(MacroScoreService.reading(series, DAY).score());
    }

    @Test
    void oneStaleSeriesIsExcluded() {
        putAll();
        put(IndicatorType.NASDAQ, 100, 6);
        MacroScoreService.Reading reading = MacroScoreService.reading(series, DAY);
        assertEquals(0.25, reading.score());
        assertFalse(reading.inputs().containsKey(IndicatorType.NASDAQ.name()));
    }

    @Test
    void twoStaleSeriesGiveNoScore() {
        putAll();
        put(IndicatorType.NASDAQ, 100, 6);
        put(IndicatorType.DXY, 100, 6);
        assertNull(MacroScoreService.reading(series, DAY).score());
    }

    @Test
    void staleVixGivesNoScore() {
        putAll();
        put(IndicatorType.VIX, 17, 6);
        assertNull(MacroScoreService.reading(series, DAY).score());
    }

    @Test
    void realYieldToleratesSevenDays() {
        putAll();
        put(IndicatorType.REAL_YIELD, 2, 7);
        assertNotNull(MacroScoreService.reading(series, DAY).inputs().get(IndicatorType.REAL_YIELD.name()));
    }
}
