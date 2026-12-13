package fr.ses10doigts.tradeIO5.service.tree.indicator.external.coinalyze;

import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.external.LongShortHistoryResponse;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.external.OpenInterestHistoryResponse;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoinalyzeHistoryProviderTest {

    @Test
    void readsTheRatioOfTheLongShortSeries() {
        LongShortHistoryResponse.HistoryPoint point = new LongShortHistoryResponse.HistoryPoint();
        point.setR(1.5);
        point.setL(60d);
        LongShortHistoryResponse.Entry entry = new LongShortHistoryResponse.Entry();
        entry.setHistory(List.of(point));
        LongShortHistoryResponse response = new LongShortHistoryResponse();
        response.setEntries(List.of(entry));

        assertEquals(List.of(new DailyPoint(LocalDate.of(1970, 1, 1), 1.5)), CoinalyzeHistoryProvider.toPoints(response));
        assertTrue(CoinalyzeHistoryProvider.toPoints(LongShortHistoryResponse.invalid()).isEmpty());
    }

    @Test
    void sortsClosesByDayAndIgnoresInvalidResponses() {
        OpenInterestHistoryResponse.HistoryPoint late = new OpenInterestHistoryResponse.HistoryPoint();
        late.setT(86400);
        late.setC(2d);
        OpenInterestHistoryResponse.HistoryPoint early = new OpenInterestHistoryResponse.HistoryPoint();
        early.setC(1d);
        OpenInterestHistoryResponse.Entry entry = new OpenInterestHistoryResponse.Entry();
        entry.setHistory(List.of(late, early));
        OpenInterestHistoryResponse response = new OpenInterestHistoryResponse();
        response.setEntries(List.of(entry));

        assertEquals(List.of(new DailyPoint(LocalDate.of(1970, 1, 1), 1d), new DailyPoint(LocalDate.of(1970, 1, 2), 2d)),
                CoinalyzeHistoryProvider.toPoints(response));
        assertTrue(CoinalyzeHistoryProvider.toPoints(OpenInterestHistoryResponse.invalid()).isEmpty());
    }
}
