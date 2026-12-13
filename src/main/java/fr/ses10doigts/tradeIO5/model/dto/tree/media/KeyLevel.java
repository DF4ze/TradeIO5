package fr.ses10doigts.tradeIO5.model.dto.tree.media;

/** Niveau de prix cité : {@code level} en texte (« 56 000 », « 58-60k »), {@code label} = son rôle. */
public record KeyLevel(String symbol, String level, String label) {
}
