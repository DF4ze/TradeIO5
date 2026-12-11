package fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Outils purs communs aux clients de bougies à fenêtre temporelle bornée par appel (One Trading, Bitvavo, Gate EU) : comblement des
 * trous internes et recherche de la première fenêtre non vide (actif listé après {@code since}).
 */
final class CandleWindows {

    private CandleWindows() {
    }

    /** Intervalles sans échange entre deux bougies triées : bougie plate à la clôture précédente, volume 0. */
    static List<MarketData> fillGaps(List<MarketData> sorted, TimeFrame timeFrame) {
        List<MarketData> result = new ArrayList<>(sorted.size());
        for (MarketData candle : sorted) {
            if (!result.isEmpty()) {
                MarketData previous = result.getLast();
                for (Instant t = timeFrame.addTo(previous.getTimestamp()); t.isBefore(candle.getTimestamp()); t = timeFrame.addTo(t)) {
                    BigDecimal flat = previous.getClose();
                    result.add(MarketData.builder().pair(previous.getPair()).timeFrame(timeFrame).timestamp(t)
                            .open(flat).high(flat).low(flat).close(flat).volume(BigDecimal.ZERO).build());
                }
            }
            result.add(candle);
        }
        return result;
    }

    /** Plus petite ouverture de bougie {@code >= instant}. */
    static Instant ceilToGrid(Instant instant, TimeFrame timeFrame) {
        Instant floor = CachingMarketDataApiClient.floorToGrid(instant, timeFrame);
        return floor.equals(instant) ? floor : timeFrame.addTo(floor);
    }

    /**
     * Page de {@link CandlePaginator} pour une API à fenêtre {@code [from, to[} plafonnée à {@code pageLimit} bougies : à partir de
     * {@code start} (arrondi à la grille), fenêtres successives de {@code pageLimit} bougies jusqu'à en réunir {@code pageLimit} ou atteindre
     * {@code until} / {@code now} (les fenêtres vides d'avant le listing de l'actif sont sautées) ; sans {@code start}, les {@code pageLimit} dernières avant {@code until} (ou {@code now}). Résultat croissant,
     * trous internes comblés, borné à {@code [start, until]} et à {@code pageLimit}.
     *
     * @param call bougies de {@code [from, to[}, dans n'importe quel ordre
     */
    static List<MarketData> page(Instant start, Instant until, int pageLimit, TimeFrame timeFrame, Instant now, int maxWindows,
                                 BiFunction<Instant, Instant, List<MarketData>> call) {
        Instant cap = timeFrame.addTo(CachingMarketDataApiClient.floorToGrid(until != null && until.isBefore(now) ? until : now, timeFrame));
        Instant from = start != null ? ceilToGrid(start, timeFrame) : timeFrame.removeTo(cap, pageLimit);
        List<MarketData> collected = new ArrayList<>();
        for (int i = 0; i < maxWindows && from.isBefore(cap) && collected.size() < pageLimit; i++) {
            Instant to = timeFrame.addTo(from, pageLimit);
            if (to.isAfter(cap)) {
                to = cap;
            }
            Instant lower = from;
            Instant upper = to;
            call.apply(from, to).stream()
                    .filter(c -> !c.getTimestamp().isBefore(lower) && c.getTimestamp().isBefore(upper))
                    .forEach(collected::add);
            if (start == null) {
                break;
            }
            from = to;
        }
        List<MarketData> inside = fillGaps(collected.stream().sorted(Comparator.comparing(MarketData::getTimestamp)).toList(), timeFrame)
                .stream()
                .filter(c -> (start == null || !c.getTimestamp().isBefore(start)) && (until == null || !c.getTimestamp().isAfter(until)))
                .toList();
        return inside.size() > pageLimit ? inside.subList(0, pageLimit) : inside;
    }
}
