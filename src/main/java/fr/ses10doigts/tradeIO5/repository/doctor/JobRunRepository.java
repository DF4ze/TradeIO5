package fr.ses10doigts.tradeIO5.repository.doctor;

import fr.ses10doigts.tradeIO5.model.entity.doctor.JobRun;
import fr.ses10doigts.tradeIO5.model.entity.doctor.JobRunStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface JobRunRepository extends JpaRepository<JobRun, Long> {

    Optional<JobRun> findFirstByJobNameOrderByStartedAtDesc(String jobName);

    Page<JobRun> findAllByOrderByStartedAtDesc(Pageable pageable);

    Page<JobRun> findByJobNameOrderByStartedAtDesc(String jobName, Pageable pageable);

    List<JobRun> findTop20ByJobNameOrderByStartedAtDesc(String jobName);

    long countByJobNameAndStartedAtAfter(String jobName, Instant since);

    long countByJobNameAndStatusNotAndStartedAtAfter(String jobName, JobRunStatus status, Instant since);

    @Query("select distinct r.jobName from JobRun r")
    List<String> findJobNames();

    long deleteByStartedAtBefore(Instant cutoff);
}
