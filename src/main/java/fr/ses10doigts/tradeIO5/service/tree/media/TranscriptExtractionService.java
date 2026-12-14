package fr.ses10doigts.tradeIO5.service.tree.media;

import com.openai.errors.OpenAIException;
import com.openai.errors.OpenAIServiceException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.VideoDigest;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.ExtractedClaim;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.ExtractionResult;
import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.media.VideoContentStatus;
import fr.ses10doigts.tradeIO5.exceptions.LlmResponseParsingException;
import fr.ses10doigts.tradeIO5.repository.MediaClaimRepository;
import fr.ses10doigts.tradeIO5.repository.VideoContentRepository;
import fr.ses10doigts.tradeIO5.service.doctor.JobOutcome;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

/**
 * Orchestrateur de l'extraction : consomme les {@code VideoContentEntity} en statut {@code PENDING} ; sans avis extrait,
 * la vidéo est classée {@code IRRELEVANT}.
 * <p>
 * Isolation d'erreur à deux niveaux : une vidéo en échec (timeout LLM, JSON invalide) ne bloque
 * jamais le traitement des autres vidéos de la même exécution ; un claim individuel avec un
 * sentiment/horizon invalide ne bloque jamais la persistance des autres claims de la même vidéo.
 */
@Service
@Slf4j
public class TranscriptExtractionService {


    private final VideoContentRepository videoContentRepository;
    private final MediaClaimRepository mediaClaimRepository;
    private final TranscriptClaimExtractionService claimExtractionService;
    private final MediaGlobalSummaryService summaryService;
    private final MediaTopicService topicService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public TranscriptExtractionService(VideoContentRepository videoContentRepository,
                                        MediaClaimRepository mediaClaimRepository,
                                        TranscriptClaimExtractionService claimExtractionService,
                                        MediaGlobalSummaryService summaryService,
                                        MediaTopicService topicService) {
        this.videoContentRepository = videoContentRepository;
        this.mediaClaimRepository = mediaClaimRepository;
        this.claimExtractionService = claimExtractionService;
        this.summaryService = summaryService;
        this.topicService = topicService;
    }

    public static final String INVALID_RESPONSE_ERROR = "llm_response_invalid";
    private static final int ERROR_REASON_MAX = 255;

    /** @return bilan pour le journal des jobs : vidéo ou résumé global en échec (LLM indisponible compris) = erreur. */
    public JobOutcome processPendingVideos() {
        // Au-delà de la fenêtre de la page Macro, une vidéo est périmée : ni extraite ni payée.
        List<VideoContentEntity> pending = videoContentRepository.findByStatusAndPublishedAtAfter(VideoContentStatus.PENDING,
                Instant.now().minus(MediaGlobalSummaryService.WINDOW));

        int processed = 0;
        int irrelevant = 0;
        int errors = 0;
        int waiting = 0;

        for (VideoContentEntity video : pending) {
            try {
                VideoContentStatus resultStatus = processVideo(video);
                if (resultStatus == VideoContentStatus.PROCESSED) {
                    processed++;
                } else if (resultStatus == VideoContentStatus.IRRELEVANT) {
                    irrelevant++;
                }
            } catch (OpenAIException e) {
                errors++;
                if (!isPermanent(e)) {
                    waiting++;
                    // LLM indisponible (crédit, quota, clé, réseau) : la vidéo reste PENDING, reprise au prochain passage.
                    log.warn("TranscriptExtractionService: LLM indisponible, vidéo '{}' laissée en attente : {}",
                            video.getVideoId(), e.getMessage());
                    continue;
                }
                log.error("TranscriptExtractionService: requête refusée pour la vidéo '{}' ({})",
                        video.getTitle(), video.getVideoId(), e);
                video.setStatus(VideoContentStatus.ERROR);
                video.setErrorReason(describeError(e));
                videoContentRepository.save(video);
            } catch (Exception e) {
                errors++;
                log.error("TranscriptExtractionService: échec de traitement de la vidéo '{}' ({})",
                        video.getTitle(), video.getVideoId(), e);
                video.setStatus(VideoContentStatus.ERROR);
                video.setErrorReason(describeError(e));
                videoContentRepository.save(video);
            }
        }

        log.info("TranscriptExtractionService: exécution terminée — {} traitée(s), {} hors-sujet, "
                        + "{} erreur(s) (sur {} vidéo(s) en attente).",
                processed, irrelevant, errors, pending.size());
        backfillTopics();
        boolean summaryOk = refreshSummary(processed + irrelevant > 0);
        return new JobOutcome(summaryOk ? errors : errors + 1,
                processed + " traitée(s), " + irrelevant + " hors-sujet, " + errors + " erreur(s) dont " + waiting
                        + " en attente (LLM indisponible), sur " + pending.size()
                        + (summaryOk ? "" : " ; résumé global non régénéré"));
    }

    private void backfillTopics() {
        try {
            topicService.backfill();
        } catch (RuntimeException e) {
            log.warn("TranscriptExtractionService: marquage des sujets reporté : {}", e.getMessage());
        }
    }

    /** Un échec du résumé global ne remet pas en cause l'extraction : repris au passage suivant s'il n'est pas à jour. */
    private boolean refreshSummary(boolean changed) {
        try {
            if (changed || !summaryService.upToDate()) {
                summaryService.refresh();
            }
            return true;
        } catch (RuntimeException e) {
            log.warn("TranscriptExtractionService: résumé global non régénéré : {}", e.getMessage());
            return false;
        }
    }

    /** Requête refusée pour ce contenu (trop long, invalide) : réessayer ne changerait rien. */
    private static boolean isPermanent(OpenAIException e) {
        return e instanceof OpenAIServiceException service && (service.statusCode() == 400 || service.statusCode() == 413);
    }

    private VideoContentStatus processVideo(VideoContentEntity video) {
        List<String> knownTopics = topicService.knownTopics();
        ExtractionResult extraction = claimExtractionService.extractClaims(video, knownTopics);
        List<MediaClaimEntity> claims = toEntities(video, extraction);
        // Une vidéo rejouée remplace ses avis.
        mediaClaimRepository.deleteByVideoContent(video);
        if (!claims.isEmpty()) {
            mediaClaimRepository.saveAll(claims);
        }
        video.setDigest(digest(extraction, knownTopics));
        VideoContentStatus status = claims.isEmpty() ? VideoContentStatus.IRRELEVANT : VideoContentStatus.PROCESSED;
        video.setStatus(status);
        videoContentRepository.save(video);
        return status;
    }

    private String digest(ExtractionResult extraction, List<String> knownTopics) {
        if (extraction == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(
                    new VideoDigest(extraction.summary(), extraction.keyLevels(), extraction.scenarios(),
                            MediaTopicService.canonical(extraction.topics(), knownTopics)));
        } catch (JsonProcessingException e) {
            log.error("TranscriptExtractionService: résumé non sérialisable", e);
            return null;
        }
    }

    private List<MediaClaimEntity> toEntities(VideoContentEntity video, ExtractionResult extraction) {
        if (extraction == null || extraction.claims() == null) {
            return List.of();
        }

        List<MediaClaimEntity> entities = new ArrayList<>();

        for (ExtractedClaim claim : extraction.claims()) {
            try {
                entities.add(MediaClaimEntity.builder()
                        .videoContent(video)
                        .symbol(claim.symbol())
                        .sentiment(TranscriptClaimExtractionService.parseSentiment(claim.sentiment()))
                        .horizon(TranscriptClaimExtractionService.parseHorizon(claim.horizon()))
                        .confidence(claim.confidence())
                        .excerpt(claim.excerpt())
                        .build());
            } catch (IllegalArgumentException | NullPointerException e) {
                // sentiment/horizon invalide (valueOf) sur CE claim précis uniquement : on
                // l'ignore plutôt que de faire échouer toute la liste de claims de la vidéo.
                log.warn("TranscriptExtractionService: claim ignoré (sentiment/horizon invalide) pour la vidéo '{}' : {}",
                        video.getVideoId(), e.getMessage());
            }
        }

        return MediaClaims.unique(entities);
    }

    /**
     * Message d'erreur explicite plutôt que générique (Lot 4, observabilité) : distingue
     * spécifiquement un échec côté LLM (JSON invalide, réponse vide/timeout — les deux remontent
     * via {@link LlmResponseParsingException}, cf. {@code LlmService#ask(..., Class)}) d'une
     * autre erreur de traitement.
     */
    private String describeError(Exception e) {
        String error = e instanceof LlmResponseParsingException
                ? INVALID_RESPONSE_ERROR + ": " + e.getMessage()
                : "processing_error (" + e.getClass().getSimpleName() + ")"
                        + (e.getMessage() != null ? ": " + e.getMessage() : "");
        // colonne error_reason : varchar(255), un message plus long ferait échouer le save et tout le run
        return error.length() <= ERROR_REASON_MAX ? error : error.substring(0, ERROR_REASON_MAX);
    }
}
