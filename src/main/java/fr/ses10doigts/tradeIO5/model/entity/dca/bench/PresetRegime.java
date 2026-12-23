package fr.ses10doigts.tradeIO5.model.entity.dca.bench;

/**
 * Tag d'un preset Rainbow : le régime de Trend auquel il est rattaché ({@link #UP} = Bull, {@link #DOWN} = Bear). Les menus UP / DOWN des
 * Affectations et du simulateur ne proposent que les presets du bon tag ; un preset sans tag ({@code null}, antérieur au tag) reste
 * (« Unique » à l'écran) est accepté partout : un même preset peut alors occuper UP et DOWN.
 */
public enum PresetRegime {
    UP,
    DOWN;

    /** Valeur de requête qui retire le tag (preset unique) ; jamais persistée. */
    public static final String UNTAG = "BOTH";

    /** Refuse un preset taggé de l'autre régime que l'emplacement visé ; sans tag = accepté. */
    public static void requireSlot(RainbowPreset preset, PresetRegime slot, String field) {
        if (preset != null && preset.getRegime() != null && preset.getRegime() != slot) {
            throw new IllegalArgumentException("Le preset Rainbow « " + preset.getName() + " » est taggé " + preset.getRegime()
                    + " : il ne peut pas être joué en " + slot + (field == null ? "" : " (" + field + ")"));
        }
    }

    /** Tag d'un preset de base d'après son rôle. */
    public static PresetRegime ofBase(BasePresetRole role) {
        return role == BasePresetRole.RAINBOW_BULL ? UP : role == BasePresetRole.RAINBOW_BEAR ? DOWN : null;
    }

    /** Lecture d'un tag de requête : nul/vide = nul ; sinon {@code UP} ou {@code DOWN} (insensible à la casse), sinon 400. */
    public static PresetRegime parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Régime de preset invalide : " + value + " (UP ou DOWN)");
        }
    }
}
