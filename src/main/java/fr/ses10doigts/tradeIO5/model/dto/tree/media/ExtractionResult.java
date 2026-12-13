package fr.ses10doigts.tradeIO5.model.dto.tree.media;

import java.util.List;

/** Réponse LLM d'extraction d'une vidéo (ou d'une tranche, ou de la consolidation des tranches). */
public record ExtractionResult(String summary, List<ExtractedClaim> claims, List<KeyLevel> keyLevels, List<String> scenarios,
                               List<String> topics) {
}
