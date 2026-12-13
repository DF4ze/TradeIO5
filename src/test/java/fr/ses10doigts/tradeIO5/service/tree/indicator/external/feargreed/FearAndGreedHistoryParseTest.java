package fr.ses10doigts.tradeIO5.service.tree.indicator.external.feargreed;

import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FearAndGreedHistoryParseTest {

    @Test
    void parsesAndSortsByDay() {
        List<DailyPoint> points = CoinstatsFearAndGreedClient.parseHistory("""
                {"data":[{"timestamp":"1765497600","value":30},{"timestamp":"1765411200","value":25}]}""");

        assertEquals(List.of(new DailyPoint(LocalDate.of(2025, 12, 11), 25), new DailyPoint(LocalDate.of(2025, 12, 12), 30)), points);
    }
}
