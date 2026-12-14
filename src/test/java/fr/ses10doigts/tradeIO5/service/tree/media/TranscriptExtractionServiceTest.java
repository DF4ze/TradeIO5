package fr.ses10doigts.tradeIO5.service.tree.media;

import com.openai.errors.OpenAIIoException;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.ExtractedClaim;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.ExtractionResult;
import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.media.VideoContentStatus;
import fr.ses10doigts.tradeIO5.repository.MediaClaimRepository;
import fr.ses10doigts.tradeIO5.repository.VideoContentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Media - TranscriptExtractionService (orchestrateur)")
class TranscriptExtractionServiceTest {

    private VideoContentRepository videoContentRepository;
    private MediaClaimRepository mediaClaimRepository;
    private TranscriptClaimExtractionService claimExtractionService;
    private MediaGlobalSummaryService summaryService;
    private TranscriptExtractionService service;

    @BeforeEach
    void setUp() {
        videoContentRepository = mock(VideoContentRepository.class);
        mediaClaimRepository = mock(MediaClaimRepository.class);
        claimExtractionService = mock(TranscriptClaimExtractionService.class);
        summaryService = mock(MediaGlobalSummaryService.class);

        service = new TranscriptExtractionService(videoContentRepository, mediaClaimRepository, claimExtractionService, summaryService, mock(MediaTopicService.class));
    }

    @Test
    @DisplayName("résumé global en échec -> l'extraction reste acquise")
    void processPendingVideos_keepsExtraction_whenSummaryFails() {
        VideoContentEntity video = videoPending("V9");
        when(videoContentRepository.findByStatusAndPublishedAtAfter(eq(VideoContentStatus.PENDING), any())).thenReturn(List.of(video));
        when(claimExtractionService.extractClaims(eq(video), any())).thenReturn(result());
        doThrow(new RuntimeException("LLM")).when(summaryService).refresh();

        var outcome = assertDoesNotThrow(() -> service.processPendingVideos());

        assertEquals(1, outcome.errors());
        assertEquals(VideoContentStatus.IRRELEVANT, video.getStatus());
    }

    @Test
    @DisplayName("aucun avis extrait -> statut IRRELEVANT")
    void processPendingVideos_marksIrrelevant_whenNoClaim() {
        VideoContentEntity video = videoPending("V1");
        when(videoContentRepository.findByStatusAndPublishedAtAfter(eq(VideoContentStatus.PENDING), any())).thenReturn(List.of(video));
        when(claimExtractionService.extractClaims(eq(video), any())).thenReturn(result());

        service.processPendingVideos();

        assertEquals(VideoContentStatus.IRRELEVANT, video.getStatus());
        verify(videoContentRepository).save(video);
    }

    @Test
    @DisplayName("avis extraits -> persistés, statut PROCESSED")
    void processPendingVideos_persistsClaims_whenRelevant() {
        VideoContentEntity video = videoPending("V2");

        when(videoContentRepository.findByStatusAndPublishedAtAfter(eq(VideoContentStatus.PENDING), any())).thenReturn(List.of(video));
        when(claimExtractionService.extractClaims(eq(video), any())).thenReturn(result(
                new ExtractedClaim("BTC", "BULLISH", "COURT_TERME", 0.8, "extrait 1")));

        service.processPendingVideos();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MediaClaimEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaClaimRepository).saveAll(captor.capture());

        assertEquals(1, captor.getValue().size());
        assertEquals("BTC", captor.getValue().get(0).getSymbol());
        assertEquals(VideoContentStatus.PROCESSED, video.getStatus());
    }

    @Test
    @DisplayName("Un claim avec sentiment/horizon invalide est ignoré sans casser les autres claims de la vidéo")
    void processPendingVideos_isolatesInvalidClaim_amongValidOnes() {
        VideoContentEntity video = videoPending("V3");

        when(videoContentRepository.findByStatusAndPublishedAtAfter(eq(VideoContentStatus.PENDING), any())).thenReturn(List.of(video));
        when(claimExtractionService.extractClaims(eq(video), any())).thenReturn(result(
                new ExtractedClaim("BTC", "BULLISH", "COURT_TERME", 0.8, "valide"),
                new ExtractedClaim("ETH", "haussier", "COURT_TERME", 0.5, "sentiment invalide"),
                new ExtractedClaim("SOL", "BEARISH", "jamais", 0.3, "horizon invalide")));

        assertDoesNotThrow(() -> service.processPendingVideos());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MediaClaimEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaClaimRepository).saveAll(captor.capture());

        assertEquals(1, captor.getValue().size());
        assertEquals("BTC", captor.getValue().get(0).getSymbol());
        assertEquals(VideoContentStatus.PROCESSED, video.getStatus());
    }

    @Test
    @DisplayName("Isolation entre vidéos : une vidéo en échec n'empêche pas le traitement des autres")
    void processPendingVideos_isolatesErrors_betweenVideos() {
        VideoContentEntity failing = videoPending("FAIL");
        VideoContentEntity ok = videoPending("OK");

        when(videoContentRepository.findByStatusAndPublishedAtAfter(eq(VideoContentStatus.PENDING), any())).thenReturn(List.of(failing, ok));
        when(claimExtractionService.extractClaims(eq(failing), any())).thenThrow(new RuntimeException("timeout LLM"));
        when(claimExtractionService.extractClaims(eq(ok), any())).thenReturn(result(
                new ExtractedClaim("BTC", "BULLISH", "COURT_TERME", 0.8, "valide")));

        assertDoesNotThrow(() -> service.processPendingVideos());

        assertEquals(VideoContentStatus.ERROR, failing.getStatus());
        assertTrue(failing.getErrorReason() != null && failing.getErrorReason().contains("timeout LLM"));
        assertEquals(VideoContentStatus.PROCESSED, ok.getStatus());

        verify(videoContentRepository, times(1)).save(failing);
        verify(videoContentRepository, times(1)).save(ok);
    }

    @Test
    @DisplayName("LLM indisponible (réseau, crédit) -> la vidéo reste PENDING, rien n'est enregistré")
    void processPendingVideos_keepsPending_whenLlmUnavailable() {
        VideoContentEntity video = videoPending("V4");
        when(videoContentRepository.findByStatusAndPublishedAtAfter(eq(VideoContentStatus.PENDING), any())).thenReturn(List.of(video));
        when(claimExtractionService.extractClaims(eq(video), any())).thenThrow(new OpenAIIoException("réseau"));

        var outcome = service.processPendingVideos();

        assertEquals(1, outcome.errors());
        assertEquals(VideoContentStatus.PENDING, video.getStatus());
        verify(videoContentRepository, never()).save(video);
    }

    @Test
    @DisplayName("Message d'erreur très long -> tronqué à 255 (colonne error_reason), le run continue")
    void processPendingVideos_truncatesLongErrorReason() {
        VideoContentEntity video = videoPending("V5");
        when(videoContentRepository.findByStatusAndPublishedAtAfter(eq(VideoContentStatus.PENDING), any())).thenReturn(List.of(video));
        when(claimExtractionService.extractClaims(eq(video), any())).thenThrow(new RuntimeException("x".repeat(1000)));

        service.processPendingVideos();

        assertEquals(255, video.getErrorReason().length());
    }

    private static ExtractionResult result(ExtractedClaim... claims) {
        return new ExtractionResult("résumé", List.of(claims), List.of(), List.of(), List.of());
    }

    private VideoContentEntity videoPending(String videoId) {
        return VideoContentEntity.builder()
                .videoId(videoId)
                .title("Titre " + videoId)
                .transcript("[]")
                .status(VideoContentStatus.PENDING)
                .build();
    }
}
