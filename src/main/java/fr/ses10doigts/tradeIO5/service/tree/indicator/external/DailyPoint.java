package fr.ses10doigts.tradeIO5.service.tree.indicator.external;

import java.time.LocalDate;

/** Valeur d'une série à une date (historique quotidien). */
public record DailyPoint(LocalDate day, double value) {
}
