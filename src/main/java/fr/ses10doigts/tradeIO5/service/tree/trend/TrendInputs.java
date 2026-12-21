package fr.ses10doigts.tradeIO5.service.tree.trend;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;

import java.math.BigDecimal;

/** Contrôles d'entrée communs à {@code Donchian}, {@code Supertrend} et {@code KaufmanEfficiencyRatio}. */
final class TrendInputs {

    private TrendInputs() {
    }

    static MarketData candle(MarketData candle, int index) {
        if (candle == null) {
            throw new IllegalArgumentException("candle " + index + " must not be null");
        }
        return candle;
    }

    static double value(BigDecimal value, String field, int index) {
        if (value == null || !Double.isFinite(value.doubleValue())) {
            throw new IllegalArgumentException(field + " missing or not finite at " + index);
        }
        return value.doubleValue();
    }
}
