package fr.ses10doigts.tradeIO5.service.tree.indicator.external.fred;

import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;

import java.util.List;

public interface FredSeriesProvider {

    /** Dernières valeurs de la série, de la plus récente à la plus ancienne ; liste vide en cas d'échec. */
    List<Double> fetchLatest(ApiCredentialDTO credential, String seriesId, int limit);
}
