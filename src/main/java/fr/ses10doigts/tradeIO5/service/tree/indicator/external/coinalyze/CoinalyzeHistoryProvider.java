package fr.ses10doigts.tradeIO5.service.tree.indicator.external.coinalyze;

import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.external.LongShortHistoryResponse;
import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.external.OpenInterestHistoryResponse;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;

/** Un an de séries quotidiennes du perpétuel résolu par {@link CoinalyzeSymbolResolver} : Open Interest, funding, ratio long/court. */
@Component
@RequiredArgsConstructor
public class CoinalyzeHistoryProvider {

    private static final String DAILY = "daily";

    private final CoinalyzeClient client;
    private final CoinalyzeSymbolResolver symbolResolver;

    /** Clôtures en unités de l'actif. Liste vide si la source ne répond pas ou n'est pas configurée (idem ci-dessous). */
    public List<DailyPoint> openInterest(ApiCredentialDTO credential, String asset) {
        String symbol = symbol(credential, asset);
        return symbol == null ? List.of() : toPoints(client.fetchOpenInterestHistory(credential, symbol, yearAgo(), Instant.now(), DAILY));
    }

    /** Clôtures, en %. */
    public List<DailyPoint> fundingRate(ApiCredentialDTO credential, String asset) {
        String symbol = symbol(credential, asset);
        return symbol == null ? List.of() : toPoints(client.fetchFundingRateHistory(credential, symbol, yearAgo(), Instant.now(), DAILY));
    }

    public List<DailyPoint> longShortRatio(ApiCredentialDTO credential, String asset) {
        String symbol = symbol(credential, asset);
        return symbol == null ? List.of() : toPoints(client.fetchLongShortHistory(credential, symbol, yearAgo(), Instant.now(), DAILY));
    }

    private String symbol(ApiCredentialDTO credential, String asset) {
        return credential == null ? null : symbolResolver.resolve(credential, asset);
    }

    private static Instant yearAgo() {
        return Instant.now().minus(Duration.ofDays(366));
    }

    static List<DailyPoint> toPoints(OpenInterestHistoryResponse response) {
        if (!response.isValid() || response.getEntries() == null || response.getEntries().isEmpty()
                || response.getEntries().getFirst().getHistory() == null) {
            return List.of();
        }
        return response.getEntries().getFirst().getHistory().stream()
                .sorted(Comparator.comparingLong(OpenInterestHistoryResponse.HistoryPoint::getT))
                .map(p -> point(p.getT(), p.getC()))
                .toList();
    }

    static List<DailyPoint> toPoints(LongShortHistoryResponse response) {
        if (!response.isValid() || response.getEntries() == null || response.getEntries().isEmpty()
                || response.getEntries().getFirst().getHistory() == null) {
            return List.of();
        }
        return response.getEntries().getFirst().getHistory().stream()
                .sorted(Comparator.comparingLong(LongShortHistoryResponse.HistoryPoint::getT))
                .map(p -> point(p.getT(), p.getR()))
                .toList();
    }

    private static DailyPoint point(long epochSecond, double value) {
        return new DailyPoint(LocalDate.ofInstant(Instant.ofEpochSecond(epochSecond), ZoneOffset.UTC), value);
    }
}
