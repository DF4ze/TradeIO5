package fr.ses10doigts.tradeIO5.service.tree.indicator.external;

import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorParameters;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RealYieldIndicatorTest {

    private final IndicatorParameters parameters = IndicatorParameters.builder()
            .numerics(Map.of()).strings(Map.of()).booleans(Map.of()).build();

    @Test
    void exposesLatestAndPrevious() {
        IndicatorResult result = new RealYieldIndicator((c, s, l) -> List.of(1.9, 1.8)).compute(null, parameters);

        assertTrue(result.isValid());
        assertEquals(1.9, result.getValue(), 0.001);
        assertEquals(1.8, result.getValues().get(Sp500Indicator.V_PREVIOUS), 0.001);
    }

    @Test
    void invalidWhenNoValue() {
        assertFalse(new RealYieldIndicator((c, s, l) -> List.of()).compute(null, parameters).isValid());
    }
}
