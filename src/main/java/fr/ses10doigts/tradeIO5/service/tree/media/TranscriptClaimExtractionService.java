package fr.ses10doigts.tradeIO5.service.tree.media;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.ExtractionResult;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.LlmTier;
import fr.ses10doigts.tradeIO5.model.enumerate.media.ClaimHorizon;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.service.connector.LlmService;
import fr.ses10doigts.tradeIO5.service.tree.media.youtube.TranscriptSegment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Extraction d'une vidéo : avis, résumé, niveaux clés et scénarios. Au-delà de {@link #LONG_VIDEO_SECONDS}, le transcript est
 * lu par tranches de {@link #CHUNK_SECONDS} puis les résultats sont consolidés par un dernier appel.
 */
@Service
@Slf4j
public class TranscriptClaimExtractionService {

    static final int LONG_VIDEO_SECONDS = 30 * 60;
    static final int CHUNK_SECONDS = 15 * 60;
    /** Une dernière tranche plus courte est rattachée à la précédente. */
    static final int MIN_CHUNK_SECONDS = 5 * 60;
    private static final String CALL_SITE = "media-watch:extraction";
    private static final String CONSOLIDATION_CALL_SITE = "media-watch:consolidation";

    private static final String FORMAT = """
            Rédige TOUS les textes (summary, excerpt, label, scenarios, topics) en français, même si la vidéo est dans une \
            autre langue (l'extrait est alors traduit).
            Réponds en français, STRICTEMENT au format JSON :
            {
              "summary": "3 à 6 phrases : la thèse de l'auteur et ses arguments",
              "claims": [
                {"symbol": "BTC", "sentiment": "BULLISH|BEARISH|NEUTRAL", "horizon": "COURT_TERME|MOYEN_TERME|LONG_TERME",
                 "confidence": 0.0, "excerpt": "court extrait justifiant l'avis"}
              ],
              "keyLevels": [{"symbol": "BTC", "level": "56000", "label": "support, résistance, objectif, liquidations..."}],
              "scenarios": ["une phrase par scénario : condition => conséquence"],
              "topics": ["sujet"]
            }
            Règle impérative : UN SEUL claim par couple (symbol, horizon). Plusieurs arguments pour le même couple => \
            synthèse : le sentiment est celui que l'auteur privilégie, "NEUTRAL" s'il ne tranche pas.
            Un claim suppose un avis directionnel argumenté de l'auteur sur un actif. Contenu historique, biographique, \
            tutoriel, actualité sans avis, discussion avec le public => aucun claim.
            Couvre TOUS les actifs sur lesquels l'auteur donne un avis, même bref (BTC, ETH, SOL, altcoins, indices, or...). Altcoins en général => symbole "ALTS".
            Un niveau (keyLevels) est un prix ou une valeur d'indice, jamais un ratio (Fibonacci 0.618, 0.786) ni un pourcentage.
            N'invente rien : niveau ou scénario non cité => liste vide.
            """;

    private final LlmService llmService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public TranscriptClaimExtractionService(LlmService llmService) {
        this.llmService = llmService;
    }

    public ExtractionResult extractClaims(VideoContentEntity video, List<String> knownTopics) {
        List<String> chunks = chunks(deserializeTranscript(video.getTranscript()));
        if (chunks.size() == 1) {
            return llmService.ask(buildPrompt(video.getTitle(), chunks.getFirst(), knownTopics), LlmTier.MEDIUM, CALL_SITE, ExtractionResult.class);
        }
        List<ExtractionResult> parts = chunks.stream()
                .map(chunk -> llmService.ask(buildPrompt(video.getTitle(), chunk, knownTopics), LlmTier.MEDIUM, CALL_SITE, ExtractionResult.class))
                .toList();
        return llmService.ask(buildConsolidationPrompt(video.getTitle(), parts, knownTopics), LlmTier.MEDIUM, CONSOLIDATION_CALL_SITE,
                ExtractionResult.class);
    }

    /** Texte du transcript, en une ou plusieurs tranches selon la durée. */
    static List<String> chunks(List<TranscriptSegment> segments) {
        double end = segments.stream().mapToDouble(TranscriptSegment::startSeconds).max().orElse(0.0);
        if (end <= LONG_VIDEO_SECONDS) {
            return List.of(text(segments));
        }
        int count = (int) (end / CHUNK_SECONDS) + 1;
        if (end - (count - 1) * (double) CHUNK_SECONDS < MIN_CHUNK_SECONDS) {
            count--;
        }
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double from = i * (double) CHUNK_SECONDS;
            double to = i == count - 1 ? Double.MAX_VALUE : from + CHUNK_SECONDS;
            chunks.add(text(segments.stream().filter(s -> s.startSeconds() >= from && s.startSeconds() < to).toList()));
        }
        return chunks;
    }

    private static String text(List<TranscriptSegment> segments) {
        return segments.stream().map(TranscriptSegment::text).collect(Collectors.joining(" "));
    }

    static String buildPrompt(String title, String transcript, List<String> knownTopics) {
        return """
                Tu extrais les informations de marché d'une vidéo crypto / macro.
                Titre : %s
                Transcript (vidéo entière, ou une tranche d'une longue vidéo) :
                %s
                %s%s""".formatted(title, transcript, FORMAT, topicRules(knownTopics));
    }

    private String buildConsolidationPrompt(String title, List<ExtractionResult> parts, List<String> knownTopics) {
        try {
            return """
                    Voici les extractions successives des tranches d'une même longue vidéo, dans l'ordre. Consolide-les en une \
                    seule : l'avis le plus tardif ou conclusif l'emporte, sans doublon de niveau ni de scénario (8 niveaux et \
                    5 scénarios au plus, les plus importants).
                    Titre : %s
                    Extractions :
                    %s
                    %s%s""".formatted(title, objectMapper.writeValueAsString(parts), FORMAT, topicRules(knownTopics));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Sérialisation des extractions partielles impossible", e);
        }
    }

    private static String topicRules(List<String> knownTopics) {
        return MediaTopicService.RULES + "\nSujets déjà connus : " + String.join(", ", knownTopics) + "\n";
    }

    private List<TranscriptSegment> deserializeTranscript(String transcriptJson) {
        if (transcriptJson == null || transcriptJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(transcriptJson, new TypeReference<List<TranscriptSegment>>() {});
        } catch (JsonProcessingException e) {
            log.error("TranscriptClaimExtractionService: transcript JSON illisible", e);
            return List.of();
        }
    }

    public static SignalType parseSentiment(String raw) {
        return SignalType.valueOf(raw);
    }

    public static ClaimHorizon parseHorizon(String raw) {
        return ClaimHorizon.valueOf(raw);
    }
}
