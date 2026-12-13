package fr.ses10doigts.tradeIO5.service.tree.indicator.external.fred;

import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;

import java.util.List;

/** Observations d'une série FRED, de la plus ancienne à la plus récente ; vide si indisponible. */
public interface FredHistoryProvider {

    List<DailyPoint> fetchHistory(ApiCredentialDTO credential, String seriesId, int limit);
}
