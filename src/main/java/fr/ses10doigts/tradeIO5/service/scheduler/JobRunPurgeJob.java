package fr.ses10doigts.tradeIO5.service.scheduler;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmState;
import fr.ses10doigts.tradeIO5.repository.doctor.AlarmRepository;
import fr.ses10doigts.tradeIO5.repository.doctor.JobRunRepository;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationDeliveryRepository;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationRepository;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Purge quotidienne du journal des jobs, des alarmes résolues et des notifications clôturées au-delà de {@link DoctorDefaults#JOB_RUN_RETENTION_DAYS} jours. */
@Slf4j
@Component
@RequiredArgsConstructor
public class JobRunPurgeJob {

    private final JobRunRepository repository;
    private final AlarmRepository alarms;
    private final NotificationRepository notifications;
    private final NotificationDeliveryRepository deliveries;
    private final DomainClock clock;
    private final fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramLinkService telegramLinks;
    private final fr.ses10doigts.tradeIO5.service.user.email.EmailVerificationService emailVerification;
    private final fr.ses10doigts.tradeIO5.service.user.password.PasswordResetService passwordReset;

    @Scheduled(cron = DoctorDefaults.PURGE_CRON)
    @Transactional
    public void purge() {
        Instant cutoff = clock.now().minus(DoctorDefaults.JOB_RUN_RETENTION_DAYS, ChronoUnit.DAYS);
        long deleted = repository.deleteByStartedAtBefore(cutoff);
        long resolved = alarms.deleteByStateAndResolvedAtBefore(AlarmState.RESOLVED, cutoff);
        deliveries.purgeOfNotificationsClearedBefore(cutoff);
        int cleared = notifications.purgeClearedBefore(cutoff);
        telegramLinks.purgeTokens();
        emailVerification.purge();
        passwordReset.purge();
        log.info("JobRunPurgeJob : {} trace(s) de job, {} alarme(s) résolue(s) et {} notification(s) clôturée(s) supprimée(s)", deleted, resolved, cleared);
    }
}
