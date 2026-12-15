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
    CONTRARIAN
}
