package fr.ses10doigts.tradeIO5.service.scheduler;

import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.doctor.JobRunRecorder;
import fr.ses10doigts.tradeIO5.model.entity.doctor.JobTrigger;
import fr.ses10doigts.tradeIO5.service.macro.MacroOwnHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Relève les valeurs macro du jour (toutes les 6 h, une ligne par jour : un passage manqué est rattrapé par le suivant). */
@Component
@RequiredArgsConstructor
public class MacroHistorizationJob {

    private final MacroOwnHistoryService historyService;
    private final JobRunRecorder recorder;

    @Scheduled(cron = "${tradeio.macro.historization-cron:0 30 */6 * * *}")
    public void recordToday() {
        recorder.runOutcome(DoctorDefaults.JOB_MACRO, JobTrigger.CRON, historyService::record);
    }
}
