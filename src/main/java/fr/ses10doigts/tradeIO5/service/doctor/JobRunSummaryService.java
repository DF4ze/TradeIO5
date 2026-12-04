package fr.ses10doigts.tradeIO5.service.doctor;

import fr.ses10doigts.tradeIO5.model.entity.doctor.JobRun;
import fr.ses10doigts.tradeIO5.model.entity.doctor.JobRunStatus;
import fr.ses10doigts.tradeIO5.repository.doctor.JobRunRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/** Journal des jobs agrégé : une entrée par job (dernières exécutions et compteurs), les jobs en défaut d'abord. */
@Service
@RequiredArgsConstructor
public class JobRunSummaryService {

    /** Fenêtre du compteur d'exécutions. */
    private static final Duration RUNS_WINDOW = Duration.ofHours(24);
    /** Fenêtre du compteur d'exécutions en défaut (PARTIAL ou FAILED). */
    private static final Duration ISSUES_WINDOW = Duration.ofDays(7);

    /** Ordre d'affichage selon le statut du dernier run, puis nom du job. */
    private static final Comparator<JobSummary> DISPLAY_ORDER = Comparator
            .<JobSummary>comparingInt(s -> rank(s.last().getStatus()))
            .thenComparing(JobSummary::jobName);

    private final JobRunRepository jobRuns;
    private final DomainClock clock;

    /** @param recent dernières exécutions, plus récente d'abord (jamais vide) */
    public record JobSummary(String jobName, List<JobRun> recent, long runs24h, long issues7d) {
        public JobRun last() {
            return recent.getFirst();
        }
    }

    @Transactional(readOnly = true)
    public List<JobSummary> summaries() {
        Instant now = clock.now();
        return jobRuns.findJobNames().stream()
                .map(name -> new JobSummary(name,
                        jobRuns.findTop20ByJobNameOrderByStartedAtDesc(name),
                        jobRuns.countByJobNameAndStartedAtAfter(name, now.minus(RUNS_WINDOW)),
                        jobRuns.countByJobNameAndStatusNotAndStartedAtAfter(name, JobRunStatus.OK, now.minus(ISSUES_WINDOW))))
                .filter(s -> !s.recent().isEmpty())
                .sorted(DISPLAY_ORDER)
                .toList();
    }

    private static int rank(JobRunStatus status) {
        return switch (status) {
            case FAILED -> 0;
            case PARTIAL -> 1;
            case OK -> 2;
        };
    }
}
