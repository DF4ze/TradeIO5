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
        Tracker tracker = new Tracker(composed.length);
        for (int i = 0; i < composed.length; i++) {
            tracker.step(i, composed[i], confirmBull, confirmBear, mapping);
        }
        return tracker.result();
    }

    /** Même confirmation, bougie par bougie : les N requis peuvent changer d'une bougie à l'autre. */
    static final class Tracker {
        private final Result out;
        private TrendRegime current;
        private int streak;

        Tracker(int n) {
            out = new Result(new TrendRegime[n], new TrendRegime[n], new int[n], new int[n], new boolean[n],
                    new TrendRegime[n]);
        }

        /** Abandonne la série en cours (le signal change de source). */
        void resetStreak() {
            streak = 0;
        }

        /** Régime confirmé après la bougie {@code i} ({@code null} si elle n'a pas de signal). */
        TrendRegime step(int i, TrendRegime signal, int confirmBull, int confirmBear, RangeMapping mapping) {
            if (signal == null) {
                return null;
            }
            if (signal == TrendRegime.RANGE && current != null) {
                signal = mapping == RangeMapping.TO_BEAR ? TrendRegime.DOWN
                        : mapping == RangeMapping.TO_BULL ? TrendRegime.UP : TrendRegime.RANGE;
            }
            out.mapped()[i] = signal;
            if (signal == TrendRegime.RANGE || signal == current) {
                streak = 0;
            } else if (current == null) {
                current = signal;
            } else {
                int need = Math.max(1, signal == TrendRegime.UP ? confirmBull : confirmBear);
                streak++;
                out.count()[i] = streak;
                out.required()[i] = need;
                if (streak >= need) {
                    current = signal;
                    out.confirmedAt()[i] = true;
                    streak = 0;
                } else {
                    out.pending()[i] = signal;
                }
            }
            out.confirmed()[i] = current == null ? TrendRegime.RANGE : current;
            return out.confirmed()[i];
        }

        Result result() {
            return out;
        }
    }
}
