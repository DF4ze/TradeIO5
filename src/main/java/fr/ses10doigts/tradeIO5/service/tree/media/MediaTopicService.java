package fr.ses10doigts.tradeIO5.service.tree.media;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.TopicTags;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.VideoDigest;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.LlmTier;
import fr.ses10doigts.tradeIO5.repository.VideoContentRepository;
import fr.ses10doigts.tradeIO5.service.connector.LlmService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Sujets abordés par les vidéos (stockés dans {@code VideoContentEntity.digest}), matière du suivi historique.
 * Le vocabulaire déjà utilisé est resoumis au LLM pour éviter les variantes d'un même sujet.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MediaTopicService {

    static final int MAX_TOPICS = 5;
    static final int BATCH = 30;
    static final String RULES = "topics : " + MAX_TOPICS + " sujets au plus, en français, 1 à 3 mots chacun (ex. \"Quantique\", \"Fed / taux\", "
            + "\"ETF\", \"Régulation\"). Pas un actif ni un sentiment. Réutilise un sujet déjà connu dès qu'il convient.";
    private static final String CALL_SITE = "media-watch:sujets";

    private final VideoContentRepository videoContentRepository;
    private final LlmService llmService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public List<String> knownTopics() {
        return distinct(videoContentRepository.findDigests().stream()
                .map(this::read)
                .filter(Objects::nonNull)
                .filter(d -> d.topics() != null)
                .flatMap(d -> d.topics().stream())
                .toList());
    }

    /** Un sujet par orthographe (casse ignorée), la première vue l'emporte. */
    static List<String> distinct(Collection<String> topics) {
        Map<String, String> byKey = new LinkedHashMap<>();
        topics.stream().filter(t -> t != null && !t.isBlank()).map(String::trim)
                .forEach(t -> byKey.putIfAbsent(t.toLowerCase(java.util.Locale.ROOT), t));
        return List.copyOf(byKey.values());
    }

    /** Ramène les sujets d'une vidéo à l'orthographe connue. */
    static List<String> canonical(List<String> topics, List<String> known) {
        if (topics == null) {
            return List.of();
        }
        return distinct(topics).stream()
                .map(t -> known.stream().filter(k -> k.equalsIgnoreCase(t)).findFirst().orElse(t))
                .limit(MAX_TOPICS)
                .toList();
    }

    /** Marque, par lots, les vidéos extraites avant l'ajout des sujets. */
    public void backfill() {
        List<VideoContentEntity> untagged = videoContentRepository.findWithUntaggedDigest();
        if (untagged.isEmpty()) {
            return;
        }
        List<String> known = knownTopics();
        for (int from = 0; from < untagged.size(); from += BATCH) {
            List<VideoContentEntity> batch = untagged.subList(from, Math.min(from + BATCH, untagged.size()));
            known = tag(batch, known);
        }
        log.info("MediaTopicService: {} vidéo(s) marquée(s).", untagged.size());
    }

    private List<String> tag(List<VideoContentEntity> batch, List<String> known) {
        String videos = batch.stream()
                .map(v -> "id=" + v.getId() + " | " + v.getTitle() + " | " + summaryOf(v))
                .collect(Collectors.joining("\n"));
        TopicTags tags = llmService.ask("""
                Donne les sujets abordés par chacune de ces vidéos crypto / macro.
                %s
                Sujets déjà connus : %s
                Vidéos :
                %s
                Réponds STRICTEMENT au format JSON : {"videos": [{"id": 1, "topics": ["..."]}]}
                """.formatted(RULES, String.join(", ", known), videos), LlmTier.MEDIUM, CALL_SITE, TopicTags.class);
        Map<Long, List<String>> byId = tags.videos().stream()
                .filter(t -> t.id() != null && t.topics() != null)
                .collect(Collectors.toMap(TopicTags.Tagged::id, TopicTags.Tagged::topics, (a, b) -> a));
        List<String> vocabulary = known;
        for (VideoContentEntity video : batch) {
            VideoDigest digest = read(video.getDigest());
            List<String> topics = canonical(byId.get(video.getId()), vocabulary);
            vocabulary = distinct(java.util.stream.Stream.concat(vocabulary.stream(), topics.stream()).toList());
            video.setDigest(write(digest, topics));
            videoContentRepository.save(video);
        }
        return vocabulary;
    }

    private String summaryOf(VideoContentEntity video) {
        VideoDigest digest = read(video.getDigest());
        return digest == null || digest.summary() == null ? "" : digest.summary();
    }

    private VideoDigest read(String json) {
        try {
            return objectMapper.readValue(json, VideoDigest.class);
        } catch (JsonProcessingException e) {
            log.warn("MediaTopicService: résumé illisible : {}", e.getMessage());
            return null;
        }
    }

    private String write(VideoDigest digest, List<String> topics) {
        VideoDigest tagged = digest == null ? new VideoDigest(null, List.of(), List.of(), topics)
                : new VideoDigest(digest.summary(), digest.keyLevels(), digest.scenarios(), topics);
        try {
            return objectMapper.writeValueAsString(tagged);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Résumé non sérialisable", e);
        }
    }
}
