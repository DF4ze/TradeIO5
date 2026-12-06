package fr.ses10doigts.tradeIO5.service.execution.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClientOrderUuidsTest {

    @Test
    void uuidEstV4EtVarianteRfc4122() {
        UUID uuid = UUID.fromString(ClientOrderUuids.of("t5testmxbw04v6"));
        assertEquals(4, uuid.version());
        assertEquals(2, uuid.variant());
    }

    @Test
    void deterministeEtDistinctSelonClOrdId() {
        assertEquals(ClientOrderUuids.of("abc"), ClientOrderUuids.of("abc"));
        assertNotEquals(ClientOrderUuids.of("abc"), ClientOrderUuids.of("abd"));
    }
}
