package fr.ses10doigts.tradeIO5.service.tree.indicator.external.fred;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FredClientTest {

    @Test
    void skipsMissingDays() {
        String body = "{\"observations\":[{\"value\":\"1.95\"},{\"value\":\".\"},{\"value\":\"1.90\"}]}";

        assertEquals(List.of(1.95, 1.90), FredClient.parse(body));
    }

    @Test
    void emptyOnUnreadableBody() {
        assertTrue(FredClient.parse("<html>").isEmpty());
    }
}
