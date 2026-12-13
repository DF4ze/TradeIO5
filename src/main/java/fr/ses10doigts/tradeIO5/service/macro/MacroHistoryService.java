package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.repository.market.MacroDailyRepository;
import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.indicator.IndicatorType;
import fr.ses10doigts.tradeIO5.service.tree.indicator.IndicatorCredentialResolver;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.coinalyze.CoinalyzeHistoryProvider;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.feargreed.FearAndGreedHistoryProvider;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.fred.FredHistoryProvider;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.yahoo.YahooFinanceHistoryProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Historique d'un an des indicateurs macro, pour la page Macro (lecture seule). Partagé entre utilisateurs et gardé en mémoire
 * {@link #TTL} ; si une série manque, nouvel essai après {@link #RETRY}.
 */
@Service
@RequiredArgsConstructor
public class MacroHistoryService {

    static final Duration TTL = Duration.ofHours(6);
    static final Duration RETRY = Duration.ofMinutes(15);
    public static final String LONG_SHORT_RATIO = "LONG_SHORT_RATIO";
    private static final String REAL_YIELD_SERIES = "DFII10";
    /** Environ un an de jours ouvrés. */
    private static final int REAL_YIELD_POINTS = 260;

    /** {@code code} : nom d'{@link IndicatorType}, ou {@link #LONG_SHORT_RATIO}. */
    public record Series(String code, List<DailyPoint> points) {
    }

    public record History(Instant asOf, List<Series> series) {
    }

    private final YahooFinanceHistoryProvider yahoo;
    private final FredHistoryProvider fred;
    private final FearAndGreedHistoryProvider fearAndGreed;
    private final CoinalyzeHistoryProvider coinalyze;
    private final IndicatorCredentialResolver credentialResolver;
    private final MacroDailyRepository dailyRepository;
    private History cached;

    public synchronized History history() {
        Instant now = Instant.now();
        if (cached == null || cached.asOf().plus(ttl(cached)).isBefore(now)) {
            // Un seul identifiant Yahoo pour toutes les séries, DXY compris (l'indicateur DXY, lui, vient de Twelve Data).
            ApiCredentialDTO yahooCredential = credentialResolver.resolve(IndicatorType.VIX);
            ApiCredentialDTO coinalyzeCredential = credentialResolver.resolve(IndicatorType.OPEN_INTEREST);
            cached = new History(now, List.of(
                    yahooSeries(IndicatorType.VIX, yahooCredential, "^VIX"),
                    new Series(IndicatorType.REAL_YIELD.name(), fred.fetchHistory(
                            credentialResolver.resolve(IndicatorType.REAL_YIELD), REAL_YIELD_SERIES, REAL_YIELD_POINTS)),
                    yahooSeries(IndicatorType.DXY, yahooCredential, "DX-Y.NYB"),
                    yahooSeries(IndicatorType.NASDAQ, yahooCredential, "^IXIC"),
                    yahooSeries(IndicatorType.SP500, yahooCredential, "^GSPC"),
                    new Series(IndicatorType.FEAR_GREED.name(),
                            fearAndGreed.fetchHistory(credentialResolver.resolve(IndicatorType.FEAR_GREED))),
                    new Series(IndicatorType.OPEN_INTEREST.name(), coinalyze.openInterest(coinalyzeCredential, "BTC")),
                    new Series(IndicatorType.FUNDING_RATE.name(), coinalyze.fundingRate(coinalyzeCredential, "BTC")),
                    new Series(LONG_SHORT_RATIO, coinalyze.longShortRatio(coinalyzeCredential, "BTC"))));
        }
        // relevés par l'application (aucune API n'en restitue l'historique) : lus à chaque appel, hors cache
        List<Series> series = new ArrayList<>(cached.series());
        series.add(new Series(IndicatorType.STABLECOIN_MARKET_CAP.name(), dailyRepository
                .findByMetricAndDayAfterOrderByDay(IndicatorType.STABLECOIN_MARKET_CAP.name(), LocalDate.now(ZoneOffset.UTC).minusDays(366))
                .stream().map(r -> new DailyPoint(r.getDay(), r.getValue())).toList()));
        return new History(cached.asOf(), series);
    }

    private Series yahooSeries(IndicatorType type, ApiCredentialDTO credential, String symbol) {
        return new Series(type.name(), yahoo.fetchYear(credential, symbol));
    }

    private static Duration ttl(History history) {
        return history.series().stream().anyMatch(s -> s.points().isEmpty()) ? RETRY : TTL;
    }
}
