package fr.ses10doigts.tradeIO5.service.scheduler;

import fr.ses10doigts.tradeIO5.model.entity.doctor.JobTrigger;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.doctor.JobRunRecorder;
import fr.ses10doigts.tradeIO5.service.notification.DailyRecapService;
import fr.ses10doigts.tradeIO5.service.notification.NotificationDefaults;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Récap quotidien : passe toutes les 15 min (heure de Paris, {@code tradeio.notifications.recap-cron}) et traite les users dont l'heure choisie est
 * passée. Tracé dans {@code job_run} ({@code DailyRecapJob}), attendu par le Docteur ({@code JOB_SCHEDULE}).
 */
@Component
@RequiredArgsConstructor
public class DailyRecapJob {

    private final DailyRecapService service;
    private final JobRunRecorder recorder;

    @Scheduled(cron = NotificationDefaults.RECAP_CRON, zone = NotificationDefaults.ZONE_ID)
    public void run() {
        recorder.runOutcome(DoctorDefaults.JOB_DAILY_RECAP, JobTrigger.CRON, service::runDue);
    }
}
