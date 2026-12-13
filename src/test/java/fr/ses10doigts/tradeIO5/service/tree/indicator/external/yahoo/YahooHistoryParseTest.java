package fr.ses10doigts.tradeIO5.service.tree.indicator.external.yahoo;

import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class YahooHistoryParseTest {

    @Test
    void skipsDaysWithoutClose() {
        List<DailyPoint> points = YahooFinanceQuoteClient.parseHistory("""
                {"chart":{"result":[{"timestamp":[1765411200,1765497600],"indicators":{"quote":[{"close":[null,17.5]}]}}]}}""");

        assertEquals(List.of(new DailyPoint(LocalDate.of(2025, 12, 12), 17.5)), points);
    }
}
