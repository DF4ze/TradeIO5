package fr.ses10doigts.tradeIO5.model.entity.execution;

/**
 * Origine d'une ligne d'actif du plan quand ce n'est pas le DCA ordinaire : {@code RETURN} = ordre de retour dans la bande
 * d'exposition (plafonds et compteurs dédiés à l'exécution). Nulle pour un ordre ordinaire : le plan est alors identique à avant.
 */
public enum PlanOrigin {
    RETURN,
    /** Rachat au switch Bear -> Bull : chiffré sur le cash, hors plafond calculé, limité (non bloqué) au plafond admin. */
    SWITCH_REBUY,
    /** Vente totale au switch Bull -> Bear : sortie immédiate (escalier de tolérance, sans blocage de coût), reliquat relancé. */
    SWITCH_EXIT
}
