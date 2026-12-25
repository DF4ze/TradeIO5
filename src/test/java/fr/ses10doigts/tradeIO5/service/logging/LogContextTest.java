package fr.ses10doigts.tradeIO5.service.logging;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LogContextTest {

    @Test
    void restaureLaValeurPrecedente() {
        try (LogContext outer = LogContext.with(LogContext.PLAN, 1L)) {
            try (LogContext inner = LogContext.with(LogContext.PLAN, 2L)) {
                assertEquals("2", MDC.get(LogContext.PLAN));
            }
            assertEquals("1", MDC.get(LogContext.PLAN));
        }
        assertNull(MDC.get(LogContext.PLAN));
    }
}
