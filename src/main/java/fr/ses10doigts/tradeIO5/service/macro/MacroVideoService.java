package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.media.ClaimHorizon;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.repository.MediaClaimRepository;
import fr.ses10doigts.tradeIO5.service.tree.media.MediaClaims;
import fr.ses10doigts.tradeIO5.service.tree.opinion.impl.MediaMarketOpinion;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.KeyLevel;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.VideoDigest;
import fr.ses10doigts.tradeIO5.model.enumerate.media.VideoContentStatus;
import fr.ses10doigts.tradeIO5.repository.VideoContentRepository;
import fr.ses10doigts.tradeIO5.service.tree.media.TranscriptExtractionService;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.GlobalSummary;
import fr.ses10doigts.tradeIO5.repository.MediaDigestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Avis tirés des vidéos suivies pour la page Macro (lecture seule) : synthèse par actif et horizon, puis dernières vidéos. */
@Service
@RequiredArgsConstructor
@Slf4j
public class MacroVideoService {

    public static final Duration WINDOW = Duration.ofDays(14);
    /** Score en valeur absolue sous lequel la synthèse est neutre. */
    static final double NEUTRAL_BAND = 0.2;

    public record Claim(String symbol, SignalType sentiment, ClaimHorizon horizon) {
    }

    public record Video(String title, String channel, String url, Instant publishedAt, VideoContentStatus status, String error,
                        List<Claim> claims, String summary, List<KeyLevel> keyLevels, List<String> scenarios, List<String> topics) {
    }

    /**
     * Synthèse d'un horizon : sens, score pondéré (-1 à 1), nombre de chaînes qui en parlent, dont haussières / baissières.
     * {@code disagreement} : au moins une chaîne haussière et une baissière.
     */
    public record View(ClaimHorizon horizon, SignalType sentiment, double score, int channels, int bullish, int bearish, boolean disagreement) {
    }

    public record SymbolViews(String symbol, List<View> views) {
    }

    /** Résumé rédigé le plus récent ; champs nuls tant qu'aucun n'a été généré. */
    public record Digest(Instant createdAt, int videos, String summary, List<String> disagreements) {
    }

    private final MediaClaimRepository claimRepository;
    private final MediaDigestRepository digestRepository;
    private final VideoContentRepository videoRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Synthèse par actif et horizon sur toutes les vidéos de la fenêtre, pondérée comme {@link MediaMarketOpinion}
     * (confiance × crédibilité × décroissance selon l'horizon). Une voix par chaîne (son avis le plus récent).
     * Actifs les plus commentés d'abord.
     */
    @Transactional(readOnly = true)
    public List<SymbolViews> synthesis() {
        Instant now = Instant.now();
        Map<String, Map<ClaimHorizon, List<MediaClaimEntity>>> bySymbol = new TreeMap<>();
        for (MediaClaimEntity c : recent(now)) {
            bySymbol.computeIfAbsent(c.getSymbol().trim().toUpperCase(Locale.ROOT), s -> new EnumMap<>(ClaimHorizon.class))
                    .computeIfAbsent(c.getHorizon(), h -> new ArrayList<>()).add(c);
        }
        return bySymbol.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<String, Map<ClaimHorizon, List<MediaClaimEntity>>> e) ->
                        e.getValue().values().stream().mapToInt(List::size).sum()).reversed())
                .map(e -> new SymbolViews(e.getKey(), e.getValue().entrySet().stream()
                        .map(h -> view(h.getKey(), latestPerChannel(h.getValue()), now))
                        .toList()))
                .toList();
    }

    /** Toutes les vidéos ingérées sur la fenêtre, y compris sans avis, en attente ou en erreur. */
    @Transactional(readOnly = true)
    public List<Video> latest() {
        Instant now = Instant.now();
        Map<Long, List<Claim>> claims = new HashMap<>();
        for (MediaClaimEntity c : recent(now)) {
            claims.computeIfAbsent(c.getVideoContent().getId(), id -> new ArrayList<>())
                    .add(new Claim(c.getSymbol(), c.getSentiment(), c.getHorizon()));
        }
        return videoRepository.findByPublishedAtAfterOrderByPublishedAtDesc(now.minus(WINDOW)).stream()
                .map(v -> video(v, claims.getOrDefault(v.getId(), List.of())))
                .toList();
    }

    public Digest globalSummary() {
        return digestRepository.findFirstByOrderByCreatedAtDesc().map(d -> {
            try {
                GlobalSummary content = objectMapper.readValue(d.getContent(), GlobalSummary.class);
                return new Digest(d.getCreatedAt(), d.getVideos(), content.summary(),
                        content.disagreements() == null ? List.of() : content.disagreements());
            } catch (JsonProcessingException e) {
                log.warn("Résumé global illisible ({}) : {}", d.getId(), e.getMessage());
                return null;
            }
        }).orElse(new Digest(null, 0, null, List.of()));
    }

    private Video video(VideoContentEntity v, List<Claim> claims) {
        VideoDigest digest = digest(v);
        return new Video(v.getTitle(), v.getSource().getDisplayName(), "https://www.youtube.com/watch?v=" + v.getVideoId(),
                v.getPublishedAt(), v.getStatus(), errorLabel(v), claims, digest.summary(),
                digest.keyLevels() == null ? List.of() : digest.keyLevels(), digest.scenarios() == null ? List.of() : digest.scenarios(),
                digest.topics() == null ? List.of() : digest.topics());
    }

    /** Motif lisible : le détail technique reste dans la base et les logs (page visible de tous les utilisateurs). */
    private static String errorLabel(VideoContentEntity video) {
        String reason = video.getErrorReason();
        if (video.getStatus() != VideoContentStatus.ERROR || reason == null) {
            return null;
        }
        if (reason.startsWith(TranscriptExtractionService.INVALID_RESPONSE_ERROR)) {
            return "réponse de l'IA illisible";
        }
        return reason.contains("transcript") ? "sous-titres indisponibles" : "échec du traitement";
    }

    private VideoDigest digest(VideoContentEntity video) {
        if (video.getDigest() != null) {
            try {
                return objectMapper.readValue(video.getDigest(), VideoDigest.class);
            } catch (JsonProcessingException e) {
                log.warn("Résumé illisible pour la vidéo {} : {}", video.getVideoId(), e.getMessage());
            }
        }
        return new VideoDigest(null, List.of(), List.of(), List.of());
    }

    private static List<MediaClaimEntity> latestPerChannel(List<MediaClaimEntity> claims) {
        Map<String, MediaClaimEntity> byChannel = new LinkedHashMap<>();
        for (MediaClaimEntity c : claims) {
            byChannel.merge(c.getVideoContent().getSource().getChannelId(), c, (kept, next) ->
                    next.getVideoContent().getPublishedAt().isAfter(kept.getVideoContent().getPublishedAt()) ? next : kept);
        }
        return new ArrayList<>(byChannel.values());
    }

    private List<MediaClaimEntity> recent(Instant now) {
        return MediaClaims.unique(claimRepository.findRecentWithVideo(now.minus(WINDOW)));
    }

    private static View view(ClaimHorizon horizon, List<MediaClaimEntity> claims, Instant now) {
        double sum = 0.0;
        double total = 0.0;
        int bullish = 0;
        int bearish = 0;
        for (MediaClaimEntity c : claims) {
            if (c.getSentiment() == SignalType.BULLISH) {
                bullish++;
            } else if (c.getSentiment() == SignalType.BEARISH) {
                bearish++;
            }
            double weight = MediaMarketOpinion.computeWeight(c, now);
            sum += MediaMarketOpinion.directionalSign(c.getSentiment()) * weight;
            total += weight;
        }
        double score = total > 0.0 ? sum / total : 0.0;
        SignalType sentiment = score >= NEUTRAL_BAND ? SignalType.BULLISH
                : score <= -NEUTRAL_BAND ? SignalType.BEARISH : SignalType.NEUTRAL;
        return new View(horizon, sentiment, score, claims.size(), bullish, bearish, bullish > 0 && bearish > 0);
    }
}
