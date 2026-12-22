package fr.ses10doigts.tradeIO5.service.dca.atr;

/**
 * Rachat au retour Bull tel que demandé au dimensionnement : part de référence du preset, part demandée après
 * modulation par le score Trend ({@code p × (1 + a × s)}, bornée 0-100). Appliqué une seule fois, au dimensionnement de
 * l'ordre wallet ; l'état virtuel de référence garde la part de référence.
 *
 * @param score         score de la décision, {@code null} si indisponible
 * @param scoreFallback mode modulé sans score : la part de référence est appliquée
 */
public record RebuyPlan(double basePct, double demandedPct, boolean modulated, double variationPct, Double score,
                        boolean scoreFallback) {

    /** {@code null} si aucun rachat n'est demandé (part de référence à 0 ou pas de switch). */
    public static RebuyPlan of(double basePct, RainbowAtrTuning tuning, double rawScore) {
        if (!(basePct > 0)) {
            return null;
        }
        Double score = Double.isFinite(rawScore) ? Math.max(-1.0, Math.min(1.0, rawScore)) : null;
        boolean modulated = tuning.bullSwitchRebuyModulated();
        double variation = modulated ? tuning.bullSwitchRebuyVariationPct() : 0.0;
        double demanded = modulated && score != null
                ? Math.max(0.0, Math.min(100.0, basePct * (1 + variation / 100.0 * score))) : basePct;
        return new RebuyPlan(basePct, demanded, modulated, variation, score, modulated && score == null);
    }
}
