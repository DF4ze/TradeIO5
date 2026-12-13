package fr.ses10doigts.tradeIO5.service.scheduler;

import fr.ses10doigts.tradeIO5.model.entity.doctor.JobTrigger;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.doctor.JobRunRecorder;
import fr.ses10doigts.tradeIO5.service.macro.insight.MarketReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Rapport journalier de marché, après la dernière extraction vidéo du soir. */
@Component
@RequiredArgsConstructor
public class MarketReportJob {

    private final MarketReportService reportService;
    private final JobRunRecorder recorder;

    @Scheduled(cron = "${tradeio.macro.report-cron:0 15 22 * * *}")
    public void scheduled() {
        run(JobTrigger.CRON);
    }

    public void run(JobTrigger trigger) {
        recorder.runOutcome(DoctorDefaults.JOB_MARKET_REPORT, trigger, reportService::record);
    }
}
