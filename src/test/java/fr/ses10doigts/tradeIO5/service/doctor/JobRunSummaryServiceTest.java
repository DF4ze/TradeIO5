package fr.ses10doigts.tradeIO5.service.doctor;

import fr.ses10doigts.tradeIO5.model.entity.doctor.JobRun;
import fr.ses10doigts.tradeIO5.model.entity.doctor.JobRunStatus;
import fr.ses10doigts.tradeIO5.model.entity.doctor.JobTrigger;
import fr.ses10doigts.tradeIO5.repository.doctor.JobRunRepository;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@DisplayName("JobRunSummaryService : journal des jobs agrégé")
class JobRunSummaryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T15:00:00Z");

    @Autowired
    private JobRunRepository repository;

    private JobRunSummaryService service() {
        return new JobRunSummaryService(repository, new FixedDomainClock(NOW));
    }

    private void run(String job, JobRunStatus status, Duration ago) {
        repository.save(JobRun.builder().jobName(job).triggeredBy(JobTrigger.CRON).status(status)
                .startedAt(NOW.minus(ago)).durationMs(1).errors(0).build());
    }

    @Test
    @DisplayName("journal vide : aucune entrée")
    void emptyJournal() {
        assertTrue(service().summaries().isEmpty());
    }

    @Test
    @DisplayName("tri : dernier run FAILED, puis PARTIAL, puis OK par nom")
    void failuresFirstThenName() {
        run("BOk", JobRunStatus.OK, Duration.ofHours(1));
        run("AOk", JobRunStatus.FAILED, Duration.ofHours(2));
        run("AOk", JobRunStatus.OK, Duration.ofHours(1));
        run("Partial", JobRunStatus.PARTIAL, Duration.ofHours(1));
        run("ZFailed", JobRunStatus.FAILED, Duration.ofHours(1));

        List<String> names = service().summaries().stream().map(JobRunSummaryService.JobSummary::jobName).toList();

        assertEquals(List.of("ZFailed", "Partial", "AOk", "BOk"), names);
    }

    @Test
    @DisplayName("20 dernières exécutions, compteurs 24 h et défauts 7 j")
    void recentRunsAndCounters() {
        for (int i = 0; i < 25; i++) {
            run("Recap", JobRunStatus.OK, Duration.ofMinutes(15L * i + 1));
        }
        run("Recap", JobRunStatus.PARTIAL, Duration.ofDays(2));
        run("Recap", JobRunStatus.FAILED, Duration.ofDays(8));

        JobRunSummaryService.JobSummary summary = service().summaries().getFirst();

        assertEquals(20, summary.recent().size());
        assertEquals(NOW.minus(Duration.ofMinutes(1)), summary.last().getStartedAt());
        assertEquals(25, summary.runs24h());
        assertEquals(1, summary.issues7d());
    }
}
