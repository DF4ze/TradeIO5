package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.media.ClaimHorizon;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.repository.MediaClaimRepository;
import fr.ses10doigts.tradeIO5.service.tree.media.MediaClaims;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dernières vidéos de la veille et les avis qui en ont été extraits, pour la page Macro. Ni extrait ni transcription : titre,
 * chaîne, lien vers la vidéo et avis par actif.
 */
@Service
@RequiredArgsConstructor
public class MacroVideoService {

    static final Duration WINDOW = Duration.ofDays(14);
    private static final int MAX_VIDEOS = 6;

    public record Claim(String symbol, SignalType sentiment, ClaimHorizon horizon) {
    }

    public record Video(String title, String channel, String url, Instant publishedAt, List<Claim> claims) {
    }

    private final MediaClaimRepository claimRepository;

    @Transactional(readOnly = true)
    public List<Video> latest() {
        Map<Long, VideoContentEntity> videos = new LinkedHashMap<>();
        Map<Long, List<Claim>> claims = new HashMap<>();
        for (MediaClaimEntity c : MediaClaims.unique(claimRepository.findRecentWithVideo(Instant.now().minus(WINDOW)))) {
            videos.putIfAbsent(c.getVideoContent().getId(), c.getVideoContent());
            claims.computeIfAbsent(c.getVideoContent().getId(), id -> new ArrayList<>())
                    .add(new Claim(c.getSymbol(), c.getSentiment(), c.getHorizon()));
        }
        return videos.values().stream()
                .limit(MAX_VIDEOS)
                .map(v -> new Video(v.getTitle(), v.getSource().getDisplayName(),
                        "https://www.youtube.com/watch?v=" + v.getVideoId(), v.getPublishedAt(), claims.get(v.getId())))
                .toList();
    }
}
