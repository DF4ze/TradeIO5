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
            case CONTRARIAN -> new Factors(1.0 - intensity * s, 1.0 + intensity * s);
            case OFF -> new Factors(1.0, 1.0);
        };
    }
}
