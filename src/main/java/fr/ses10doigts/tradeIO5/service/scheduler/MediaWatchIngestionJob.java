package fr.ses10doigts.tradeIO5.service.scheduler;

import fr.ses10doigts.tradeIO5.service.macro.MacroVideoService;
import fr.ses10doigts.tradeIO5.service.tree.media.TranscriptExtractionService;
import fr.ses10doigts.tradeIO5.model.entity.doctor.JobTrigger;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.doctor.JobOutcome;
import fr.ses10doigts.tradeIO5.service.doctor.JobRunRecorder;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.model.entity.media.ContentSourceEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.model.enumerate.media.VideoContentStatus;
import fr.ses10doigts.tradeIO5.repository.ContentSourceRepository;
import fr.ses10doigts.tradeIO5.repository.VideoContentRepository;
import fr.ses10doigts.tradeIO5.service.tree.media.MediaCredentialResolver;
import fr.ses10doigts.tradeIO5.service.tree.media.youtube.TranscriptSegment;
import fr.ses10doigts.tradeIO5.service.tree.media.youtube.YoutubeRssClient;
import fr.ses10doigts.tradeIO5.service.tree.media.youtube.YoutubeTranscriptClient;
import fr.ses10doigts.tradeIO5.service.tree.media.youtube.YoutubeVideoRef;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;

/**
 * Premier job planifié du projet (package {@code service/scheduler/} vide jusqu'ici) — poll
 * périodique de chaque {@link ContentSourceEntity} active pour découvrir de nouvelles vidéos,
 * récupérer leur transcript, et les écrire en statut {@code PENDING}
 * (docs/archive/etudes/etude-veille-media-youtube.md §4, Lot 1 ; prompt supprimé (docs/prompts retiré le 2026-11-10),
 * Lot 1b). {@code @EnableScheduling} déjà présent sur {@code TradeIO5} (classe principale).
 * <p>
 * Cadence par défaut : 4×/jour (9h30, 15h30, 21h30, 3h30, heure locale de la JVM — confirmé
 * {@code Europe/Paris} sur la machine de déploiement, aucun {@code zone} explicite sur
 * {@code @Scheduled}). Révisé le 2026-07-15 (était {@code 0 0 *&#47;6 * * *}, soit 00h/06h/12h/18h) :
 * l'analyse des horaires réels de publication Cryptolyze (§ mémoire projet) montre deux créneaux
 * quotidiens réguliers, ~09h00 et ~18h17 heure de Paris. L'ancien calage à 00h/06h/12h/18h ratait
 * de peu la vidéo du soir (captée seulement à minuit, ~5h43 de retard) et ne remontait la vidéo du
 * matin qu'à 12h (~3h de retard). Le nouveau calage à 9h30/15h30/21h30/3h30 capte la vidéo du matin
 * en moins de 30 min (dispo avant 10h avec l'extraction à 9h45, cf. {@link MediaWatchExtractionJob})
 * et réduit le retard sur la vidéo du soir à ~3h13 (poll de 21h30) au lieu de ~5h43.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MediaWatchIngestionJob {

    private static final String NO_TRANSCRIPT_ERROR = "no_transcript_available";


    private final ContentSourceRepository contentSourceRepository;
    private final VideoContentRepository videoContentRepository;
    private final YoutubeRssClient rssClient;
    private final YoutubeTranscriptClient transcriptClient;
    private final MediaCredentialResolver credentialResolver;
    private final JobRunRecorder recorder;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Scheduled(cron = "${tradeio.media-watch.poll-cron:0 30 9,15,21,3 * * *}")
    public void pollActiveSources() {
        recorder.runOutcome(DoctorDefaults.JOB_MEDIA_INGESTION, JobTrigger.CRON, this::pollSources);
    }

    private JobOutcome pollSources() {
        List<ContentSourceEntity> sources = contentSourceRepository.findByActiveTrue();

        ApiCredentialDTO credential = credentialResolver.resolve(WebProviderCode.YOUTUBE);
        if (credential == null) {
            log.warn("MediaWatchIngestionJob: aucune credential YOUTUBE résolue, exécution ignorée.");
            return new JobOutcome(1, "aucune credential YOUTUBE résolue");
        }

        int discovered = 0;
        int alreadyKnown = 0;
        int errorSources = 0;

        for (ContentSourceEntity source : sources) {
            // Isolation par source (même principe que ForexFactoryCalendarClient, dégradation
            // gracieuse) : une source en échec (RSS injoignable, etc.) ne doit jamais empêcher le
            // traitement des autres.
            try {
                int[] counts = ingestSource(source, credential);
                discovered += counts[0];
                alreadyKnown += counts[1];
            } catch (Exception e) {
                errorSources++;
                log.error("MediaWatchIngestionJob: échec de traitement de la source '{}' ({})",
                        source.getDisplayName(), source.getChannelId(), e);
            }
        }

        int retried = retryErrors(credential);
        log.info("MediaWatchIngestionJob: {} vidéo(s) en erreur relancée(s).", retried);
        log.info("MediaWatchIngestionJob: exécution terminée — {} nouvelle(s) vidéo(s), "
                        + "{} déjà connue(s), {} source(s) en erreur (sur {} source(s) active(s)).",
                discovered, alreadyKnown, errorSources, sources.size());
        return new JobOutcome(errorSources, discovered + " nouvelle(s), " + alreadyKnown + " connue(s), " + errorSources
                + " source(s) en erreur sur " + sources.size() + ", " + retried + " relancée(s)");
    }

    /**
     * Reprend les vidéos en erreur publiées dans la fenêtre affichée : transcript présent => retour en attente d'extraction,
     * transcript absent => nouvelle récupération. Exclu : réponse LLM illisible (rejouer coûterait sans résultat sûr).
     */
    private int retryErrors(ApiCredentialDTO credential) {
        int retried = 0;
        for (VideoContentEntity video : videoContentRepository.findByStatusAndPublishedAtAfter(
                VideoContentStatus.ERROR, Instant.now().minus(MacroVideoService.WINDOW))) {
            String reason = video.getErrorReason();
            if (reason != null && reason.startsWith(TranscriptExtractionService.INVALID_RESPONSE_ERROR)) {
                continue;
            }
            if (video.getTranscript() == null) {
                Optional<String> fetched = transcriptClient.fetchTranscript(credential, video.getVideoId()).flatMap(this::serialize);
                if (fetched.isEmpty()) {
                    continue;
                }
                video.setTranscript(fetched.get());
            }
            video.setStatus(VideoContentStatus.PENDING);
            video.setErrorReason(null);
            videoContentRepository.save(video);
            retried++;
        }
        return retried;
    }

    private int[] ingestSource(ContentSourceEntity source, ApiCredentialDTO credential) {
        List<YoutubeVideoRef> latestVideos = rssClient.fetchLatestVideos(credential, source.getChannelId());

        int discovered = 0;
        int alreadyKnown = 0;

        for (YoutubeVideoRef ref : latestVideos) {
            // Idempotence : ne jamais retraiter une vidéo déjà connue.
            if (videoContentRepository.existsBySourceAndVideoId(source, ref.videoId())) {
                alreadyKnown++;
                continue;
            }

            discovered++;
            ingestVideo(source, ref, credential);
        }

        return new int[]{discovered, alreadyKnown};
    }

    private void ingestVideo(ContentSourceEntity source, YoutubeVideoRef ref, ApiCredentialDTO credential) {
        VideoContentEntity.VideoContentEntityBuilder builder = VideoContentEntity.builder()
                .source(source)
                .videoId(ref.videoId())
                .title(ref.title())
                .publishedAt(ref.publishedAt());

        Optional<List<TranscriptSegment>> transcript = transcriptClient.fetchTranscript(credential, ref.videoId());

        if (transcript.isEmpty()) {
            videoContentRepository.save(builder
                    .status(VideoContentStatus.ERROR)
                    .errorReason(NO_TRANSCRIPT_ERROR)
                    .build());
            return;
        }

        Optional<String> serialized = serialize(transcript.get());
        if (serialized.isEmpty()) {
            // Anomalie de sérialisation improbable mais possible : on isole cette vidéo en erreur
            // plutôt que de faire échouer tout le job (même principe d'isolation qu'au niveau source).
            videoContentRepository.save(builder
                    .status(VideoContentStatus.ERROR)
                    .errorReason("transcript_serialization_failed")
                    .build());
            return;
        }

        videoContentRepository.save(builder
                .transcript(serialized.get())
                .status(VideoContentStatus.PENDING)
                .build());
    }

    private Optional<String> serialize(List<TranscriptSegment> segments) {
        try {
            return Optional.of(objectMapper.writeValueAsString(segments));
        } catch (JsonProcessingException e) {
            log.error("MediaWatchIngestionJob: échec de sérialisation du transcript", e);
            return Optional.empty();
        }
    }
}
