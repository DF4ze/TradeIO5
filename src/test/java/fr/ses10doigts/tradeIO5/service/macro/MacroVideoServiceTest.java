package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.entity.media.ContentSourceEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.media.ClaimHorizon;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.repository.MediaClaimRepository;
import fr.ses10doigts.tradeIO5.repository.MediaDigestRepository;
import fr.ses10doigts.tradeIO5.repository.VideoContentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Macro - synthèse des avis par actif et horizon")
class MacroVideoServiceTest {

    private static MediaClaimEntity claim(String video, ClaimHorizon horizon, SignalType sentiment) {
        ContentSourceEntity source = new ContentSourceEntity();
        source.setCredibilityWeight(1.0);
        source.setChannelId("chaine-" + video);
        return MediaClaimEntity.builder()
                .videoContent(VideoContentEntity.builder().videoId(video).source(source).publishedAt(Instant.now()).build())
                .symbol("BTC").horizon(horizon).sentiment(sentiment).confidence(0.8).build();
    }

    @Test
    @DisplayName("avis opposés à poids égal => neutre ; horizons séparés")
    void synthesis_bySymbolAndHorizon() {
        MediaClaimRepository repository = mock(MediaClaimRepository.class);
        when(repository.findRecentWithVideo(any())).thenReturn(List.of(
                claim("v1", ClaimHorizon.COURT_TERME, SignalType.BULLISH),
                claim("v2", ClaimHorizon.COURT_TERME, SignalType.BEARISH),
                claim("v1", ClaimHorizon.LONG_TERME, SignalType.BULLISH)));

        var views = new MacroVideoService(repository, mock(MediaDigestRepository.class), mock(VideoContentRepository.class)).synthesis().getFirst().views();

        assertEquals(SignalType.NEUTRAL, views.getFirst().sentiment());
        assertEquals(2, views.getFirst().channels());
        assertEquals(SignalType.BULLISH, views.getLast().sentiment());
        assertTrue(views.getFirst().disagreement());
        assertFalse(views.getLast().disagreement());
    }
}
