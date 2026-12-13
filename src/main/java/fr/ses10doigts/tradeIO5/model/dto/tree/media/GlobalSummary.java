package fr.ses10doigts.tradeIO5.model.dto.tree.media;

import java.util.List;

/** Résumé rédigé de l'ensemble des vidéos récentes (réponse LLM, stockée en JSON). */
public record GlobalSummary(String summary, List<String> disagreements, List<Theme> themes) {

    /** Regroupement évolutif des étiquettes libres des vidéos ; appliqué à l'affichage, rétroactif. */
    public record Theme(String name, List<String> tags) {
    }
}
