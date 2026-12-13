package fr.ses10doigts.tradeIO5.service.tree.media;

import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.media.ClaimHorizon;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Media - un avis par vidéo × symbole × horizon")
class MediaClaimsTest {

    private static MediaClaimEntity claim(String video, String symbol, ClaimHorizon horizon, double confidence) {
        return MediaClaimEntity.builder()
                .videoContent(VideoContentEntity.builder().videoId(video).build())
                .symbol(symbol).horizon(horizon).confidence(confidence).build();
    }

    @Test
    @DisplayName("doublons fusionnés (le plus confiant), autres vidéos et horizons conservés")
    void unique_keepsMostConfidentPerKey() {
        var low = claim("v1", "BTC", ClaimHorizon.COURT_TERME, 0.6);
        var high = claim("v1", "btc", ClaimHorizon.COURT_TERME, 0.9);
        var other = claim("v1", "BTC", ClaimHorizon.LONG_TERME, 0.5);
        var otherVideo = claim("v2", "BTC", ClaimHorizon.COURT_TERME, 0.4);

        assertEquals(List.of(high, other, otherVideo), MediaClaims.unique(List.of(low, high, other, otherVideo)));
    }
}
