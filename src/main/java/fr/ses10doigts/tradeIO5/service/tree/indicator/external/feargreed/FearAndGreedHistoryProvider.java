package fr.ses10doigts.tradeIO5.service.tree.indicator.external.feargreed;

import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;

import java.util.List;

/** Historique quotidien du Fear &amp; Greed, du plus ancien au plus récent ; vide si indisponible. */
public interface FearAndGreedHistoryProvider {

    List<DailyPoint> fetchHistory(ApiCredentialDTO credential);
}
