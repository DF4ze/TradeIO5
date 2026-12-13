package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.entity.market.MacroDailyEntity;
import fr.ses10doigts.tradeIO5.model.entity.market.MacroWallEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.repository.market.MacroDailyRepository;
import fr.ses10doigts.tradeIO5.repository.market.MacroWallRepository;
import fr.ses10doigts.tradeIO5.service.doctor.JobOutcome;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MacroOwnHistoryServiceTest {

    private final MacroSnapshotService snapshot = mock(MacroSnapshotService.class);
    private final MacroHistoryService history = mock(MacroHistoryService.class);
    private final MacroLiquidityService liquidity = mock(MacroLiquidityService.class);
    private final MacroDailyRepository daily = mock(MacroDailyRepository.class);
    private final MacroWallRepository walls = mock(MacroWallRepository.class);
    private final MacroOwnHistoryService service = new MacroOwnHistoryService(snapshot, history, liquidity, daily, walls);

    @Test
    void recordsTodaysValuesAndSkipsStaleOnes() {
        Instant now = Instant.now();
        when(snapshot.snapshot()).thenReturn(new MacroSnapshotService.Snapshot(now, List.of(
                new MacroSnapshotService.Item(IndicatorType.VIX, 18d, 17d, now),
                new MacroSnapshotService.Item(IndicatorType.DXY, 103d, 102d, now.minus(2, ChronoUnit.DAYS))), List.of()));
        when(history.history()).thenReturn(new MacroHistoryService.History(now, List.of()));
        when(liquidity.liquidity()).thenReturn(new MacroLiquidityService.Liquidity(now, 50000d, 250,
                List.of(new MacroLiquidityService.Wall(49750, 1000)), List.of()));

        JobOutcome outcome = service.record();

        ArgumentCaptor<MacroDailyEntity> saved = ArgumentCaptor.forClass(MacroDailyEntity.class);
        verify(daily, times(2)).save(saved.capture());
        assertEquals(List.of("VIX", "BTC_PRICE"), saved.getAllValues().stream().map(MacroDailyEntity::getMetric).toList());
        verify(walls).save(any());
        assertEquals(1, outcome.errors());
    }

    @Test
    void keepsTheBiggestWallOfEachDay() {
        LocalDate day = LocalDate.of(2026, 12, 13);
        when(walls.findByDayAfterOrderByDay(any())).thenReturn(List.of(
                new MacroWallEntity(day, "BID", 49000, 5), new MacroWallEntity(day, "BID", 49500, 9),
                new MacroWallEntity(day, "ASK", 51000, 3)));

        MacroOwnHistoryService.Walls result = service.walls();

        assertEquals(List.of(new DailyPoint(day, 49500)), result.bid());
        assertEquals(List.of(new DailyPoint(day, 51000)), result.ask());
    }
}
