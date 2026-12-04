package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.model.dto.admin.DoctorDtos;
import fr.ses10doigts.tradeIO5.model.entity.admin.AdminAction;
import fr.ses10doigts.tradeIO5.model.entity.admin.AdminActionOutcome;
import fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmState;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.NewAssetProposalStatus;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.repository.dca.bench.NewAssetProposalRepository;
import fr.ses10doigts.tradeIO5.repository.doctor.JobRunRepository;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.admin.AdminActionLogService;
import fr.ses10doigts.tradeIO5.service.admin.NewAssetProposalAdminService;
import fr.ses10doigts.tradeIO5.service.doctor.AlarmService;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorReport;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorService;
import fr.ses10doigts.tradeIO5.service.doctor.JobRunSummaryService;
import fr.ses10doigts.tradeIO5.service.market.instrument.ExecutionDefaults;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Docteur (Administration) : rapport des contrôles, relance d'une passe, alarmes (liste, acquittement, mise en sommeil) et
 * journal des jobs. Observateur : aucune route n'agit sur le système ; acquitter / endormir est tracé au journal admin.
 */
@RestController
@RequestMapping("/api/admin/doctor")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class DoctorAdminController {

    /** Pagination du journal des jobs : taille maximale acceptée. */
    private static final int MAX_PAGE_SIZE = 100;

    private final DoctorService doctor;
    private final AlarmService alarms;
    private final JobRunRepository jobRuns;
    private final JobRunSummaryService jobSummaries;
    private final AdminActionLogService journal;
    private final NewAssetProposalRepository proposals;
    private final IAuthenticationFacade authenticationFacade;

    @GetMapping
    public DoctorDtos.Report report() {
        return toDto(doctor.report());
    }

    /** Relance une passe immédiate (lecture seule) et rend le nouveau rapport. */
    @PostMapping("/run")
    public DoctorDtos.Report run() {
        return toDto(doctor.runAll());
    }

    /**
     * Alarmes ; {@code state} absent = ouvertes (ACTIVE + ACKED), {@code ALL} = historique complet ; {@code category} ({@code SYSTEM} ou
     * {@code STRATEGY}) absent = toutes (le Diagnostic demande SYSTEM, l'onglet Stratégie STRATEGY).
     */
    @GetMapping("/alarms")
    public List<DoctorDtos.AlarmView> alarms(@RequestParam(required = false) String state, @RequestParam(required = false) String category) {
        Set<AlarmState> states;
        if (state == null || state.isBlank()) {
            states = EnumSet.of(AlarmState.ACTIVE, AlarmState.ACKED);
        } else if ("ALL".equalsIgnoreCase(state)) {
            states = Set.of();
        } else {
            states = EnumSet.of(AlarmState.valueOf(state.toUpperCase()));
        }
        AlarmCategory cat = category == null || category.isBlank() ? null : AlarmCategory.valueOf(category.toUpperCase());
        return alarms.list(states, cat).stream().map(DoctorDtos.AlarmView::of).toList();
    }

    @PostMapping("/alarms/{id}/ack")
    public DoctorDtos.AlarmView ack(@PathVariable Long id, @RequestBody(required = false) DoctorDtos.AckRequest request) {
        String comment = request == null ? null : request.comment();
        Alarm alarm = alarms.acknowledge(id, actor(), comment);
        journal.record(actor(), AdminAction.DOCTOR, "alarm:" + id,
                AdminActionLogService.payload("action", "ack", "key", alarm.getAlarmKey()), AdminActionOutcome.OK);
        return DoctorDtos.AlarmView.of(alarm);
    }

    @PostMapping("/alarms/{id}/snooze")
    public DoctorDtos.AlarmView snooze(@PathVariable Long id, @RequestBody DoctorDtos.SnoozeRequest request) {
        Alarm alarm = alarms.snooze(id, actor(), request.hours(), request.comment());
        journal.record(actor(), AdminAction.DOCTOR, "alarm:" + id,
                AdminActionLogService.payload("action", "snooze", "hours", request.hours(), "key", alarm.getAlarmKey()),
                AdminActionOutcome.OK);
        return DoctorDtos.AlarmView.of(alarm);
    }

    /** Journal agrégé : une entrée par job, les jobs en défaut d'abord. */
    @GetMapping("/jobs/summary")
    public List<DoctorDtos.JobSummaryView> jobSummary() {
        return jobSummaries.summaries().stream().map(DoctorDtos.JobSummaryView::of).toList();
    }

    /** Journal des exécutions de jobs, plus récentes d'abord ; {@code job} absent = tous. */
    @GetMapping("/jobs")
    public DoctorDtos.JobRunPage jobs(@RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "" + ExecutionDefaults.DEFAULT_PAGE_SIZE) int size,
                                      @RequestParam(required = false) String job) {
        PageRequest request = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE));
        return DoctorDtos.JobRunPage.of(job == null || job.isBlank()
                ? jobRuns.findAllByOrderByStartedAtDesc(request)
                : jobRuns.findByJobNameOrderByStartedAtDesc(job, request));
    }

    private DoctorDtos.Report toDto(DoctorReport report) {
        long crit = alarms.countOpenBySeverity(DoctorStatus.CRIT, AlarmCategory.SYSTEM);
        long warn = alarms.countOpenBySeverity(DoctorStatus.WARN, AlarmCategory.SYSTEM);
        long strategyCrit = alarms.countOpenBySeverity(DoctorStatus.CRIT, AlarmCategory.STRATEGY);
        long strategyWarn = alarms.countOpenBySeverity(DoctorStatus.WARN, AlarmCategory.STRATEGY);
        long strategyInfo = alarms.countOpenBySeverity(DoctorStatus.INFO, AlarmCategory.STRATEGY);
        long pendingAssets = proposals.findByStatusOrderByCreatedAtAsc(NewAssetProposalStatus.PROPOSE).size();
        long proposalAlarms = alarms.countActiveByCheckId(NewAssetProposalAdminService.ALARM_CHECK);
        // Pastille du menu : alarmes SYSTEM + STRATEGY en WARN / CRIT (INFO jamais comptée). Une proposition à valider = 1 point : son alarme
        // (si ouverte, STRATEGY CRIT) est retirée du compte avant d'ajouter les propositions.
        long menuCount = Math.max(0, crit + warn + strategyCrit + strategyWarn - proposalAlarms) + pendingAssets;
        return new DoctorDtos.Report(report.runAt(), report.worst(), crit, warn, strategyCrit, strategyWarn, strategyInfo, pendingAssets, menuCount,
                report.results());
    }

    private String actor() {
        return authenticationFacade.getConnectedUser().getUsername();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<RainbowLiveControllerAdvice.ErrorResponse> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new RainbowLiveControllerAdvice.ErrorResponse(e.getMessage()));
    }
}
