package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.service.macro.MacroHistoryService;
import fr.ses10doigts.tradeIO5.service.macro.MacroLiquidityService;
import fr.ses10doigts.tradeIO5.service.macro.MacroSnapshotService;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketInsightRulesTest {

    private final Instant now = Instant.now();

    @Test
    void withoutDataEveryBlockIsUnavailableAndNeutral() {
        MarketAssessment a = MarketInsightRules.assess(new MarketInsightRules.Inputs(now, null, null, null, null, null));

        assertNull(a.score());
        assertEquals(SignalType.NEUTRAL, a.sentiment());
        assertTrue(a.blocks().stream().allMatch(b -> b.verdict() == null));
        assertTrue(a.watch().isEmpty());
    }

    @Test
    void scoreOnlyWeighsAvailableBlocks() {
        var snapshot = new MacroSnapshotService.Snapshot(now,
                List.of(new MacroSnapshotService.Item(IndicatorType.FEAR_GREED, 10d, 12d, now)),
                List.of(new MacroSnapshotService.Event("CPI", "USD", now.plus(5, ChronoUnit.HOURS))));
        LocalDate day = LocalDate.of(2026, 12, 13);
        var history = new MacroHistoryService.History(now, List.of(new MacroHistoryService.Series(IndicatorType.DXY.name(),
                List.of(new DailyPoint(day.minusDays(30), 100d), new DailyPoint(day, 103d)))));
        var book = new MacroLiquidityService.Liquidity(now, 50000d, 250,
                List.of(new MacroLiquidityService.Wall(49750, 9_000_000)), List.of(new MacroLiquidityService.Wall(50250, 1_000_000)));

        MarketAssessment a = MarketInsightRules.assess(new MarketInsightRules.Inputs(now, snapshot, history, book, null, null));

        // macro -1 (30), murs +1 (10), Fear & Greed +1 (10)
        assertEquals(-0.2, a.score(), 1e-9);
        assertEquals(SignalType.BEARISH, a.sentiment());
        assertEquals(3, a.watch().size());
        assertTrue(a.watch().getFirst().key().startsWith("EVENT:"));
    }
}
