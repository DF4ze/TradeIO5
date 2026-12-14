package fr.ses10doigts.tradeIO5.service.portfolio;

import fr.ses10doigts.tradeIO5.model.entity.exchange.ApiCredential;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UsdDustFilterTest {

    private final UsdValuationService valuation = mock(UsdValuationService.class);

    @SuppressWarnings("unchecked")
    private Map<String, BigDecimal> apply(Map<String, BigDecimal> balances) {
        ObjectProvider<UsdValuationService> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(valuation);
        return new UsdDustFilter(provider).apply(balances, new ApiCredential());
    }

    @Test
    void zeroesOnlyBalancesWorthLessThanOneDollar() {
        when(valuation.stableSymbols()).thenReturn(Set.of("USDC"));
        when(valuation.latestPrice(eq("BTC"), any())).thenReturn(100_000.0);
        when(valuation.latestPrice(eq("ETH"), any())).thenReturn(2_000.0);
        when(valuation.latestPrice(eq("XYZ"), any())).thenReturn(null);

        Map<String, BigDecimal> out = apply(Map.of(
                "USDC", new BigDecimal("0.99"),
                "BTC", new BigDecimal("0.00000500"),
                "ETH", new BigDecimal("0.0005"),
                "XYZ", new BigDecimal("0.001")));

        assertEquals(BigDecimal.ZERO, out.get("USDC"));
        assertEquals(BigDecimal.ZERO, out.get("BTC"));
        assertEquals(new BigDecimal("0.0005"), out.get("ETH"));
        assertEquals(new BigDecimal("0.001"), out.get("XYZ"));
    }
}
