package fr.ses10doigts.tradeIO5.model.dto.portfolio;

/**
 * État de la machine Rainbow d'un lien à la fin d'un jour, pour le Journal : pourquoi « rien à faire » (attente d'un
 * trailing-stop, verrou jusqu'à Down2, cooldown, moon...). Lecture seule, figé par la passe du jour. Les champs
 * numériques sont nuls quand ils n'ont pas de sens pour le {@code kind}.
 *
 * @param kind        {@code MOON_ACTIVE}, {@code SELL_TRAILING}, {@code COOLDOWN}, {@code LOCKED_UNTIL_DOWN2},
 *                    {@code BUY_TRAILING} ou {@code WATCHING}
 * @param referencePrice plus bas (attente d'achat) / plus haut (vente, moon) depuis l'armement
 * @param triggerPrice   niveau qui déclenche l'ordre (trailing) ; nul sinon
 * @param down2          borne Down2 du jour (verrou jusqu'à Down2)
 * @param cooldownDays   jours de cooldown restants
 * @param armedDays      jours depuis l'armement (trailing)
 * @param buyLocked      le verrou d'achat « jusqu'à Down2 » est encore actif (peut accompagner un cooldown)
 * @param zone           zone Rainbow du jour (0 = EXTREME_BAS ... 5 = EXTREME_HAUT)
 * @param athDistance    distance du cours à l'ATH (0..1, 0,3 = 30 % sous l'ATH) ; sert à la modulation ATH
 * @param buyFactor      facteur ATH appliqué à l'achat (1 = neutre) ; {@code sellFactor} : idem à la vente
 * @param buyKind        nature de l'achat du signal du jour : {@code NONE}, {@code ZONE} ou {@code TRIGGERED} (achat déclenché ×3) ; nul avant la mise en place du suivi
 * @param multZone       multiplicateur de zone de l'achat (×3 déclenché, ×2, ×1, ×0,5) ; {@code sellKind} : {@code NONE}, {@code SELL} ou {@code MOON_STOP}
 */
public record StrategyStateDto(String kind, Double close, Double referencePrice, Double triggerPrice, Double down2,
                               Integer cooldownDays, Integer armedDays, boolean buyLocked, Integer zone,
                               String activeSet, String trendRegime,
                               Double athDistance, Double buyFactor, Double sellFactor,
                               String buyKind, Double multZone, String sellKind) {
}
