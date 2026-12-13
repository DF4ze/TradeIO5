package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.dto.market.OrderBookSnapshot;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacroLiquidityServiceTest {

    private static OrderBookSnapshot.OrderBookLevel level(String price, String quantity) {
        return new OrderBookSnapshot.OrderBookLevel(new BigDecimal(price), new BigDecimal(quantity));
    }

    @Test
    void groupsAmountsByPriceStepAndDropsFarLevels() {
        MacroLiquidityService.Liquidity result = MacroLiquidityService.group(Instant.EPOCH, new OrderBookSnapshot(
                List.of(level("49990", "1"), level("49800", "1"), level("40000", "9")),
                List.of(level("50010", "2"))));

        assertEquals(50000d, result.price());
        assertEquals(List.of(new MacroLiquidityService.Wall(49750, 99790)), result.bids());
        assertEquals(List.of(new MacroLiquidityService.Wall(50000, 100020)), result.asks());
    }

    @Test
    void isEmptyWithoutBook() {
        MacroLiquidityService.Liquidity result = MacroLiquidityService.group(Instant.EPOCH, null);

        assertNull(result.price());
        assertTrue(result.bids().isEmpty());
    }
}
