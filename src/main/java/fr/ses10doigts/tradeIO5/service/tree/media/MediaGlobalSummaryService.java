package fr.ses10doigts.tradeIO5.service.tree.media;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.GlobalSummary;
import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.MediaDigestEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.LlmTier;
import fr.ses10doigts.tradeIO5.repository.MediaClaimRepository;
import fr.ses10doigts.tradeIO5.repository.MediaDigestRepository;
import fr.ses10doigts.tradeIO5.service.connector.LlmService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Résumé global rédigé des vidéos à avis des 14 derniers jours, régénéré après une extraction. */
@Service
@RequiredArgsConstructor
public class MediaGlobalSummaryService {

    public static final Duration WINDOW = Duration.ofDays(14);
    private static final String CALL_SITE = "media-watch:synthese";

    private final MediaClaimRepository claimRepository;
    private final MediaDigestRepository digestRepository;
    private final LlmService llmService;
    private final MediaTopicService topicService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** Faux tant qu'aucun résumé avec thèmes n'existe. */
    public boolean upToDate() {
        return !previousThemes().isEmpty();
    }

    private List<GlobalSummary.Theme> previousThemes() {
        return digestRepository.findFirstByOrderByCreatedAtDesc().map(d -> {
            try {
                return objectMapper.readValue(d.getContent(), GlobalSummary.class).themes();
            } catch (JsonProcessingException e) {
                return null;
            }
        }).orElse(List.of());
    }

    /** Sans vidéo à avis sur la fenêtre : rien n'est généré. */
    public void refresh() {
        Map<Long, List<MediaClaimEntity>> byVideo = MediaClaims.unique(claimRepository.findRecentWithVideo(Instant.now().minus(WINDOW)))
                .stream().collect(Collectors.groupingBy(c -> c.getVideoContent().getId(), LinkedHashMap::new, Collectors.toList()));
        if (byVideo.isEmpty()) {
            return;
        }
        String videos = byVideo.values().stream().map(this::describe).collect(Collectors.joining("\n\n"));
        List<GlobalSummary.Theme> previous = previousThemes();
        List<String> tags = topicService.knownTopics();
        GlobalSummary answer = llmService.ask(buildPrompt(videos) + themeRules(tags, previous),
                LlmTier.MEDIUM, CALL_SITE, GlobalSummary.class);
        GlobalSummary summary = answer.themes() == null || answer.themes().isEmpty()
                ? new GlobalSummary(answer.summary(), answer.disagreements(), previous)
                : new GlobalSummary(answer.summary(), answer.disagreements(), onlyKnown(answer.themes(), tags));
        try {
            digestRepository.save(MediaDigestEntity.builder().createdAt(Instant.now()).videos(byVideo.size())
                    .content(objectMapper.writeValueAsString(summary)).build());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Résumé global non sérialisable", e);
        }
    }

    private String describe(List<MediaClaimEntity> claims) {
        VideoContentEntity video = claims.getFirst().getVideoContent();
        String views = claims.stream().map(c -> c.getSymbol() + " " + c.getSentiment() + " " + c.getHorizon())
                .collect(Collectors.joining(", "));
        return "%s | %s | %s\nAvis : %s\n%s".formatted(video.getPublishedAt(), video.getSource().getDisplayName(),
                video.getTitle(), views, video.getDigest() == null ? "" : video.getDigest());
    }

    /** Écarte les étiquettes que le LLM aurait inventées ou déformées. */
    static List<GlobalSummary.Theme> onlyKnown(List<GlobalSummary.Theme> themes, List<String> tags) {
        return themes.stream()
                .map(t -> new GlobalSummary.Theme(t.name(), t.tags() == null ? List.of() : t.tags().stream().filter(tags::contains).toList()))
                .filter(t -> !t.tags().isEmpty())
                .toList();
    }

    private String themeRules(List<String> tags, List<GlobalSummary.Theme> previous) {
        String current = previous.stream().map(t -> t.name() + " = " + String.join(", ", t.tags()))
                .collect(Collectors.joining("\n"));
        return """
                themes : range CHAQUE étiquette ci-dessous dans un seul thème (une douzaine de thèmes au plus). Garde les \
                thèmes actuels qui restent précis, scinde ceux qui sont trop larges (deux sujets qui peuvent évoluer séparément, \\
                ex. quantique et IA, font deux thèmes) ; crée un thème si un sujet nouveau n'entre dans aucun ; fusionne les \\
                synonymes ; pas de thème fourre-tout. Recopie les étiquettes à l'identique.
                Étiquettes : %s
                Thèmes actuels :
                %s
                """.formatted(String.join(", ", tags), current);
    }

    static String buildPrompt(String videos) {
        return """
                Voici les vidéos crypto / macro des 14 derniers jours, des plus récentes aux plus anciennes (avis, résumé, \
                niveaux, scénarios) :

                %s

                Rédige en français un résumé global : ce que disent les auteurs dans l'ensemble, les thèmes qui reviennent, \
                les niveaux les plus cités, l'évolution récente du ton. Le plus récent pèse le plus. N'invente rien et ne \
                donne aucun conseil. Réponds STRICTEMENT au format JSON :
                {"summary": "6 à 10 phrases", "disagreements": ["une phrase par désaccord entre chaînes, avec leurs noms"],
                 "themes": [{"name": "thème", "tags": ["étiquette"]}]}
                """.formatted(videos);
    }
}
