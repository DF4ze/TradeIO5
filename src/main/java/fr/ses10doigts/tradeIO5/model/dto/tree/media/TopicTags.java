package fr.ses10doigts.tradeIO5.model.dto.tree.media;

import java.util.List;

/** Réponse LLM du marquage en lot des vidéos déjà extraites. */
public record TopicTags(List<Tagged> videos) {

    public record Tagged(Long id, List<String> topics) {
    }
}
