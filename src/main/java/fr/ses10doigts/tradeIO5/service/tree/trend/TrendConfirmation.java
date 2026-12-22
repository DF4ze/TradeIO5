package fr.ses10doigts.tradeIO5.service.tree.trend;

import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector.RangeMapping;

/**
 * Confirmation causale du régime composé : un changement de direction n'est appliqué qu'après N clôtures consécutives
 * (la première bougie du signal compte), sans antidatage. Le premier verdict décisif (amorçage) s'applique aussitôt.
 * Après amorçage, un RANGE vaut la direction du mapping explicite ; avec {@code KEEP_PREVIOUS} il conserve le régime
 * confirmé et interrompt la série.
 */
public final class TrendConfirmation {

    /**
     * Séries par bougie. {@code pending} : direction en attente ({@code null} si aucune) ; {@code count} / {@code required} :
     * clôtures acquises / requises (0 hors attente, renseignés aussi le jour de la bascule) ; {@code confirmedAt} : la
     * bougie porte une bascule du régime confirmé ; {@code mapped} : signal après résolution du RANGE.
     */
    public record Result(TrendRegime[] confirmed, TrendRegime[] pending, int[] count, int[] required,
                         boolean[] confirmedAt, TrendRegime[] mapped) {
    }

    private TrendConfirmation() {
    }

    public static Result apply(TrendRegime[] composed, int confirmBull, int confirmBear, RangeMapping mapping) {
        int n = composed.length;
        TrendRegime[] out = new TrendRegime[n];
        TrendRegime[] pending = new TrendRegime[n];
        TrendRegime[] mapped = new TrendRegime[n];
        int[] count = new int[n];
        int[] required = new int[n];
        boolean[] at = new boolean[n];
        TrendRegime current = null;
        int streak = 0;
        for (int i = 0; i < n; i++) {
            TrendRegime signal = composed[i];
            if (signal == null) {
                continue;
            }
            if (signal == TrendRegime.RANGE && current != null) {
                signal = mapping == RangeMapping.TO_BEAR ? TrendRegime.DOWN
                        : mapping == RangeMapping.TO_BULL ? TrendRegime.UP : TrendRegime.RANGE;
            }
            mapped[i] = signal;
            if (signal == TrendRegime.RANGE || signal == current) {
                streak = 0;
            } else if (current == null) {
                current = signal;
            } else {
                int need = Math.max(1, signal == TrendRegime.UP ? confirmBull : confirmBear);
                streak++;
                count[i] = streak;
                required[i] = need;
                if (streak >= need) {
                    current = signal;
                    at[i] = true;
                    streak = 0;
                } else {
                    pending[i] = signal;
                }
            }
            out[i] = current == null ? TrendRegime.RANGE : current;
        }
        return new Result(out, pending, count, required, at, mapped);
    }
}
