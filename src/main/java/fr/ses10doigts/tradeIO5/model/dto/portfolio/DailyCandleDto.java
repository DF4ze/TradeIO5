package fr.ses10doigts.tradeIO5.model.dto.portfolio;

import java.time.LocalDate;

/** Bougie D1 (UTC) affichée sur la fiche actif. */
public record DailyCandleDto(LocalDate day, double open, double high, double low, double close) {
}
