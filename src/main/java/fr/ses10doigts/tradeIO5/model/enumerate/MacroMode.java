package fr.ses10doigts.tradeIO5.model.enumerate;

/** Effet de la jauge Macro sur les montants du Rainbow. */
public enum MacroMode {
    /** Aucun effet. */
    OFF,
    /** A : macro défavorable => achat freiné. */
    BRAKE,
    /** B : macro défavorable => achat freiné et vente accentuée. */
    BRAKE_SELL,
    /** C : agit dans les deux sens (macro favorable => achat accentué, vente freinée). */
    SYMMETRIC,
    /** D (test) : inverse de C — macro défavorable => achat accentué, vente freinée ; macro favorable => l'inverse. */
    CONTRARIAN,
    /** E (test, simulateur seul) : le score module le plafond d'exposition max ; surplus laissé aux ventes Rainbow. */
    CEILING,
    /** F (test, simulateur seul) : comme E, et vente immédiate du surplus d'exposition au-dessus du plafond. */
    CEILING_SELL,
    /** G (test, simulateur seul) : comme E avec le score lissé (moyenne des {@link #SMOOTH_DAYS} derniers jours). */
    CEILING_SMOOTH,
    /** H (test, simulateur seul) : comme F avec le score lissé (moyenne des {@link #SMOOTH_DAYS} derniers jours). */
    CEILING_SELL_SMOOTH;

    /** Fenêtre (jours calendaires, jour courant inclus) du lissage des modes G et H. */
    public static final int SMOOTH_DAYS = 10;

    /** Modes qui agissent sur le plafond d'exposition (E, F, G, H) et non sur les montants. */
    public boolean ceiling() {
        return this == CEILING || this == CEILING_SELL || this == CEILING_SMOOTH || this == CEILING_SELL_SMOOTH;
    }

    /** Modes qui vendent immédiatement le surplus d'exposition au-dessus du plafond (F, H). */
    public boolean sellsSurplus() {
        return this == CEILING_SELL || this == CEILING_SELL_SMOOTH;
    }

    /** Modes qui lissent le score avant de calculer le plafond (G, H). */
    public boolean smoothed() {
        return this == CEILING_SMOOTH || this == CEILING_SELL_SMOOTH;
    }
}
