package fr.ses10doigts.tradeIO5.service.tree.indicator.external;

import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorContext;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorParameters;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.IndicatorResult;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.service.tree.indicator.Indicator;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.fred.FredSeriesProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
/** Taux réel américain à 10 ans, en % (FRED, série {@code DFII10}). */
@Component
@Slf4j
public class RealYieldIndicator implements Indicator {

    static final String SERIES = "DFII10";
    private static final int LIMIT = 10;

    private final FredSeriesProvider provider;

    @Override
    public IndicatorType getType() {
        return IndicatorType.REAL_YIELD;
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
        List<Double> latest = provider.fetchLatest(parameters.getCredential(), SERIES, LIMIT);
        if (latest.isEmpty()) {
            log.warn("{} : aucune valeur FRED pour {}", getType(), SERIES);
            return IndicatorResult.invalid();
        }
        Map<String, Double> values = new HashMap<>();
        if (latest.size() > 1) {
            values.put(Sp500Indicator.V_PREVIOUS, latest.get(1));
        }
        return IndicatorResult.builder().valid(true).value(latest.getFirst()).values(values).build();
    }
}
