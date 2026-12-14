package fr.ses10doigts.tradeIO5.service.tree.indicator.external.yahoo;

import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;

import java.util.List;

/** Clôtures quotidiennes d'un symbole Yahoo sur un an, de la plus ancienne à la plus récente ; vide si indisponible. */
public interface YahooFinanceHistoryProvider {

    List<DailyPoint> fetchYear(ApiCredentialDTO credential, String symbol);

    /** Idem sur une plage Yahoo ({@code 1y}, {@code 10y}...). */
    default List<DailyPoint> fetchRange(ApiCredentialDTO credential, String symbol, String range) {
        return fetchYear(credential, symbol);
    }
}
