package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.repository.market.MacroDailyRepository;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.coinalyze.CoinalyzeHistoryProvider;
import fr.ses10doigts.tradeIO5.service.tree.indicator.IndicatorCredentialResolver;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.feargreed.FearAndGreedHistoryProvider;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.fred.FredHistoryProvider;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.yahoo.YahooFinanceHistoryProvider;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MacroHistoryServiceTest {

    @Test
    void servesTheCacheAndKeepsMissingSeriesEmpty() {
        YahooFinanceHistoryProvider yahoo = mock(YahooFinanceHistoryProvider.class);
        when(yahoo.fetchYear(any(), any())).thenReturn(List.of(new DailyPoint(LocalDate.of(2026, 12, 11), 18d)));
        MacroHistoryService service = new MacroHistoryService(yahoo, mock(FredHistoryProvider.class),
                mock(FearAndGreedHistoryProvider.class),
                mock(CoinalyzeHistoryProvider.class),
                mock(IndicatorCredentialResolver.class),
                mock(MacroDailyRepository.class));

        service.history();
        MacroHistoryService.History history = service.history();

        assertEquals(10, history.series().size());
        assertTrue(history.series().get(1).points().isEmpty());
        verify(yahoo, times(4)).fetchYear(any(), any());
    }
}
