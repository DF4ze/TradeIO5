package fr.ses10doigts.tradeIO5.model.dto.tree.media;

import java.util.List;

/** Contenu rédigé d'une vidéo, stocké en JSON sur {@code VideoContentEntity.digest}. */
public record VideoDigest(String summary, List<KeyLevel> keyLevels, List<String> scenarios, List<String> topics) {
}
