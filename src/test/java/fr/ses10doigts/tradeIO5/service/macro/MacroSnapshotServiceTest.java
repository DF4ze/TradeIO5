package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorResult;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.service.tree.indicator.Indicator;
import fr.ses10doigts.tradeIO5.service.tree.indicator.IndicatorCredentialResolver;
import fr.ses10doigts.tradeIO5.service.tree.macro.MacroEventCalendarService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MacroSnapshotServiceTest {

    @Test
    void readsOnceThenServesTheCache() {
        Indicator vix = mock(Indicator.class);
        when(vix.getType()).thenReturn(IndicatorType.VIX);
        when(vix.compute(any(), any())).thenReturn(IndicatorResult.builder().valid(true).value(18d)
                .values(Map.of("previous", 17d)).build());
        MacroSnapshotService service = new MacroSnapshotService(List.of(vix),
                mock(IndicatorCredentialResolver.class), mock(MacroEventCalendarService.class));

        service.snapshot();
        MacroSnapshotService.Snapshot snapshot = service.snapshot();

        assertEquals(18d, snapshot.indicators().getFirst().value());
        assertEquals(17d, snapshot.indicators().getFirst().previous());
        assertNull(snapshot.indicators().getLast().value());
        verify(vix, times(1)).compute(any(), any());
    }
}
