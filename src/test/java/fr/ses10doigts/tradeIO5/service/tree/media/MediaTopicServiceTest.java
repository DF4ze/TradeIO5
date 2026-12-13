package fr.ses10doigts.tradeIO5.service.tree.media;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Media - sujets des vidéos")
class MediaTopicServiceTest {

    @Test
    @DisplayName("orthographe connue reprise, doublons et excédent retirés")
    void canonical_reusesKnownSpelling() {
        assertEquals(List.of("Quantique", "ETF", "a", "b", "c"),
                MediaTopicService.canonical(List.of(" quantique", "ETF", "etf", "a", "b", "c", "d"), List.of("Quantique")));
        assertEquals(List.of(), MediaTopicService.canonical(null, List.of()));
    }
}
