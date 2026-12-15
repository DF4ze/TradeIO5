package fr.ses10doigts.tradeIO5.service.modulation;

import fr.ses10doigts.tradeIO5.model.enumerate.MacroMode;

/** Choix d'influence macro d'un utilisateur : mode et intensité (0..1). */
public record MacroInfluence(MacroMode mode, double intensity) {

    public static final MacroInfluence OFF = new MacroInfluence(MacroMode.OFF, 0.0);

    public MacroInfluence {
        if (mode == null) {
            mode = MacroMode.OFF;
        }
    }

    /** Multiplicateurs appliqués au côté achat et au côté vente. */
    public record Factors(double buyFactor, double sellFactor) {
    }

    public boolean active() {
        return mode != MacroMode.OFF && intensity > 0;
    }

    /** Modes qui agissent sur le plafond d'exposition (E à H) et non sur les montants. */
    public boolean ceilingMode() {
        return active() && mode.ceiling();
    }

    /** Plafond d'exposition du jour (%) : {@code max × (1 + k·s)} borné à [min, plafond absolu] ; score nul ⇒ {@code max}. */
    public double ceilingPct(double userMin, double userMax, Double score, double absoluteMax) {
        if (!ceilingMode() || score == null) {
            return userMax;
        }
        double s = Math.max(-1.0, Math.min(1.0, score));
        return Math.max(userMin, Math.min(absoluteMax, userMax * (1.0 + intensity * s)));
    }

    public MacroInfluence capped(double max) {
        return new MacroInfluence(mode, Math.max(0.0, Math.min(intensity, max)));
    }

    /** {@code score} de -1 (macro défavorable) à +1 ; nul (donnée indisponible) => aucun effet. */
    public Factors factors(Double score) {
        if (!active() || score == null) {
            return new Factors(1.0, 1.0);
        }
        double s = Math.max(-1.0, Math.min(1.0, score));
        double adverse = Math.max(0.0, -s);
        return switch (mode) {
            case BRAKE -> new Factors(1.0 - intensity * adverse, 1.0);
            case BRAKE_SELL -> new Factors(1.0 - intensity * adverse, 1.0 + intensity * adverse);
            case SYMMETRIC -> new Factors(1.0 + intensity * s, 1.0 - intensity * s);
            case CEILING, CEILING_SELL, CEILING_SMOOTH, CEILING_SELL_SMOOTH -> new Factors(1.0, 1.0);
            case CONTRARIAN -> new Factors(1.0 - intensity * s, 1.0 + intensity * s);
            case OFF -> new Factors(1.0, 1.0);
        };
    }
}
