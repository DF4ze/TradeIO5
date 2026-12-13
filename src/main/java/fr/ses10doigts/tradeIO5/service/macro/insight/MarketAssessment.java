package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;

import java.time.Instant;
import java.util.List;

/** Lecture du marché par règles : verdict par bloc, note pondérée (-1 à 1), points à surveiller. Information seule. */
public record MarketAssessment(Instant asOf, Double score, SignalType sentiment, List<Block> blocks, List<WatchPoint> watch) {

    /** {@code verdict} : +1 favorable, 0 neutre, -1 défavorable au BTC ; nul si les données manquent. */
    public record Block(String code, String label, Integer verdict, int weight, String phrase) {
    }

    /** {@code key} : identifiant stable du point (sert à détecter un changement), {@code text} : phrase affichée. */
    public record WatchPoint(String key, String text) {
    }
}
