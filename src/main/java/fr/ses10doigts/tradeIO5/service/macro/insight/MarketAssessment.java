package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Lecture du marché par règles : verdict par bloc, note pondérée (-1 à 1), points à surveiller. Information seule. */
public record MarketAssessment(Instant asOf, Double score, SignalType sentiment, List<Block> blocks, List<WatchPoint> watch,
                               List<Gauge> gauges) {

    /** Jauge continue de -1 à +1 (nulle sans donnée) ; {@code detail} : une ligne par entrée. */
    public record Gauge(String code, String label, Double value, List<String> detail) {
    }

    public Double gauge(String code) {
        return gauges.stream().filter(g -> g.code().equals(code)).map(Gauge::value).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** {@code verdict} : +1 favorable, 0 neutre, -1 défavorable au BTC ; nul si les données manquent. */
    public record Block(String code, String label, Integer verdict, int weight, String phrase) {
    }

    /** {@code key} : identifiant stable du point (sert à détecter un changement), {@code text} : phrase affichée. */
    public record WatchPoint(String key, String text) {
    }
}
