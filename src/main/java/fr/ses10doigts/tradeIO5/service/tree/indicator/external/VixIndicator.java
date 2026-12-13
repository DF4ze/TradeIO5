package fr.ses10doigts.tradeIO5.service.tree.indicator.external;

import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorContext;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorParameters;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorResult;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.service.tree.indicator.Indicator;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.yahoo.YahooFinanceQuote;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.yahoo.YahooFinanceQuoteProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
/** Volatilité implicite du S&amp;P 500 (Yahoo Finance, {@code ^VIX}). */
@Component
@Slf4j
public class VixIndicator implements Indicator {

    static final String SYMBOL = "^VIX";

    private final YahooFinanceQuoteProvider provider;

    @Override
    public IndicatorType getType() {
        return IndicatorType.VIX;
    }

    /** Valeur macro globale, jamais propre à un symbole crypto. */
    @Override
    public boolean isGlobal() {
        return true;
    }

    @Override
    public int getRequiredData(IndicatorParameters parameters) {
        return 0;
    }

    @Override
    public List<String> getParametersNames() {
        return List.of(AbstractExternalIndicator.P_CREDENTIAL);
    }

    @Override
    public IndicatorResult compute(IndicatorContext context, IndicatorParameters parameters) {
        YahooFinanceQuote quote = provider.fetchQuotes(parameters.getCredential(), List.of(SYMBOL)).get(SYMBOL);
        if (quote == null) {
            log.warn("{} : quote Yahoo Finance manquante pour {}", getType(), SYMBOL);
            return IndicatorResult.invalid();
        }
        Map<String, Double> values = new HashMap<>();
        if (quote.timestampEpochSeconds() != null) {
            values.put(Sp500Indicator.V_LAST_TRADE_TIME, quote.timestampEpochSeconds().doubleValue());
        }
        if (quote.previousClose() != null) {
            values.put(Sp500Indicator.V_PREVIOUS, quote.previousClose());
        }
        return IndicatorResult.builder().valid(true).value(quote.price()).values(values).build();
    }
}
