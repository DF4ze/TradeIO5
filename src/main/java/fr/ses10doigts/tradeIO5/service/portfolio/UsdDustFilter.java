package fr.ses10doigts.tradeIO5.service.portfolio;

import fr.ses10doigts.tradeIO5.model.entity.exchange.ApiCredential;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.service.connector.balance.DustFilter;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveCandleSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Poussière = solde valant strictement moins de {@link #THRESHOLD_USD} sur un exchange. Sans cours, le solde est conservé
 * (on ne masque jamais ce qu'on ne sait pas valoriser).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UsdDustFilter implements DustFilter {

    static final double THRESHOLD_USD = 1.0;

    /** Résolu à l'usage : le moteur de données dépend lui-même de clients d'exchange (cycle de beans sinon). */
    private final ObjectProvider<UsdValuationService> valuation;

    @Override
    public Map<String, BigDecimal> apply(Map<String, BigDecimal> balances, ApiCredential credential) {
        if (balances.isEmpty()) {
            return balances;
        }
        UsdValuationService prices = valuation.getObject();
        Set<String> stables = prices.stableSymbols();
        Set<MarketDataSource> sources = sourcesOf(credential);
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        balances.forEach((symbol, quantity) -> {
            Double price = stables.contains(symbol) ? Double.valueOf(1.0) : price(prices, symbol, sources);
            boolean dust = price != null && quantity != null && quantity.signum() > 0 && quantity.doubleValue() * price < THRESHOLD_USD;
            if (dust) {
                log.debug("Poussière ignorée : {} {}", quantity.toPlainString(), symbol);
            }
            out.put(symbol, dust ? BigDecimal.ZERO : quantity);
        });
        return out;
    }

    private static Double price(UsdValuationService prices, String symbol, Set<MarketDataSource> sources) {
        try {
            return prices.latestPrice(symbol, sources);
        } catch (RuntimeException e) {
            log.warn("Poussières : cours indisponible pour {}, solde conservé : {}", symbol, e.getMessage());
            return null;
        }
    }

    private static Set<MarketDataSource> sourcesOf(ApiCredential credential) {
        if (credential.getWebProvider() == null) {
            return Set.of();
        }
        MarketDataSource source = LiveCandleSource.forProvider(credential.getWebProvider().getCode());
        return source == null ? Set.of() : Set.of(source);
    }
}
