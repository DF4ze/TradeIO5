package fr.ses10doigts.tradeIO5.service.tree.media;

import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Règle des avis : un seul par vidéo × symbole × horizon. */
public final class MediaClaims {

    private record Key(String videoId, String symbol, Object horizon) {
    }

    private MediaClaims() {
    }

    /** Garde l'avis le plus confiant de chaque clé (le premier à égalité), dans l'ordre de première apparition. */
    public static List<MediaClaimEntity> unique(Collection<MediaClaimEntity> claims) {
        Map<Key, MediaClaimEntity> kept = new LinkedHashMap<>();
        for (MediaClaimEntity claim : claims) {
            Key key = new Key(claim.getVideoContent() == null ? null : claim.getVideoContent().getVideoId(),
                    claim.getSymbol() == null ? null : claim.getSymbol().trim().toUpperCase(Locale.ROOT), claim.getHorizon());
            kept.merge(key, claim, (first, next) -> next.getConfidence() > first.getConfidence() ? next : first);
        }
        return new ArrayList<>(kept.values());
    }
}
