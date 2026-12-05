package fr.ses10doigts.tradeIO5.service.dca.atr;

/**
 * Changement de jeu Bear / Bull entre la bougie précédente et la bougie courante. Déclenche les options de switch du jeu
 * dans lequel on ENTRE ({@link RainbowAtrTuning}) ; sans option activée, aucun effet.
 */
public enum RainbowSwitch {
    NONE, TO_BEAR, TO_BULL;

    /** Switch de la bougie {@code i} d'après les jeux {@code [BEAR, BULL]} par bougie (barres inactives comprises). */
    public static RainbowSwitch at(int[] setOfBar, int i) {
        if (i <= 0) {
            return NONE;
        }
        int before = RainbowAtrReplay.setIndex(setOfBar[i - 1]);
        int now = RainbowAtrReplay.setIndex(setOfBar[i]);
        if (before == now) {
            return NONE;
        }
        return now == RainbowAtrPresets.BULL ? TO_BULL : TO_BEAR;
    }
}
