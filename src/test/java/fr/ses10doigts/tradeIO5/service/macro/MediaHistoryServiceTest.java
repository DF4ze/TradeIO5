package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.entity.media.MediaDigestEntity;
import fr.ses10doigts.tradeIO5.repository.MediaClaimRepository;
import fr.ses10doigts.tradeIO5.repository.MediaDigestRepository;
import fr.ses10doigts.tradeIO5.repository.VideoContentRepository;
import fr.ses10doigts.tradeIO5.model.enumerate.media.ClaimHorizon;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.service.market.dataset.MarketDatasetEngine;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Macro - suivi historique des vidéos")
class MediaHistoryServiceTest {

    private static VideoContentRepository.DigestRow row(String channel, String topic) {
        Instant now = Instant.now();
        return new VideoContentRepository.DigestRow() {
            public Instant getPublishedAt() {
                return now;
            }

            public String getChannel() {
                return channel;
            }

            public String getDigest() {
                return "{\"topics\":[\"" + topic + "\"]}";
            }
        };
    }

    private static MediaClaimRepository.OpinionRow opinion(String channel, SignalType sentiment) {
        MediaClaimRepository.OpinionRow row = mock(MediaClaimRepository.OpinionRow.class);
        when(row.getPublishedAt()).thenReturn(Instant.now());
        when(row.getChannel()).thenReturn(channel);
        when(row.getSymbol()).thenReturn("BTC");
        when(row.getHorizon()).thenReturn(ClaimHorizon.COURT_TERME);
        when(row.getSentiment()).thenReturn(sentiment);
        when(row.getConfidence()).thenReturn(0.8);
        when(row.getCredibility()).thenReturn(1.0);
        return row;
    }

    @Test
    @DisplayName("score BTC : moyenne des chaînes ; une seule chaîne => pas de point")
    void scores_averageChannels() {
        var two = MediaHistoryService.scores(List.of(opinion("a", SignalType.BULLISH), opinion("b", SignalType.NEUTRAL)), LocalDate.now().minusDays(1));
        var one = MediaHistoryService.scores(List.of(opinion("a", SignalType.BULLISH)), LocalDate.now().minusDays(1));

        assertEquals(0.5, two.get(ClaimHorizon.COURT_TERME).getLast().value(), 0.001);
        assertEquals(0, one.get(ClaimHorizon.COURT_TERME).size());
    }

    @Test
    @DisplayName("étiquettes regroupées par thème ; une seule chaîne => pas de thème")
    void history_groupsTagsAndRequiresTwoChannels() {
        VideoContentRepository videos = mock(VideoContentRepository.class);
        MediaDigestRepository digests = mock(MediaDigestRepository.class);
        when(videos.findDigestRows(any())).thenReturn(List.of(row("a", "Quantique"), row("b", "courbes elliptiques"), row("a", "Minage")));
        when(digests.findFirstByOrderByCreatedAtDesc()).thenReturn(Optional.of(MediaDigestEntity.builder()
                .content("{\"themes\":[{\"name\":\"Crypto quantique\",\"tags\":[\"Quantique\",\"Courbes elliptiques\"]}]}").build()));

        var themes = new MediaHistoryService(videos, mock(MediaClaimRepository.class), digests,
                mock(MarketDatasetEngine.class)).history(90).themes();

        assertEquals(1, themes.size());
        assertEquals("Crypto quantique", themes.getFirst().name());
        assertEquals(2, themes.getFirst().points().getLast().value());
    }
}
