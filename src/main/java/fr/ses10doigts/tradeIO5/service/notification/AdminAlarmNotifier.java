package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.service.admin.NewAssetProposalAdminService;
import fr.ses10doigts.tradeIO5.service.doctor.check.BuyCeilingCheck;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmState;
import fr.ses10doigts.tradeIO5.repository.doctor.AlarmRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.EnumSet;

/**
 * Flux ADMIN : notifie les admins des alarmes <b>SYSTEM</b> en WARN / CRIT, des alarmes STRATEGY « actif à valider » et « plafond d'achat dépassable » (CRIT) (seules exceptions : les autres
 * STRATEGY et INFO restent consultatives, cf. decisions/notifications.md). Appelé par {@code AlarmService} ; best-effort, un échec est loggé et n'affecte jamais l'alarme.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminAlarmNotifier {

    private static final String KEY_PREFIX = "ALARM:";

    private final NotificationService notifications;
    private final AlarmRepository alarms;

    /** Alarme ouverte, rouverte ou mise à jour : notifie si SYSTEM WARN / CRIT (sans doublon ; une escalade renotifie), sinon clôt. */
    public void onAlarm(Alarm alarm) {
        try {
            boolean assetToValidate = NewAssetProposalAdminService.ALARM_CHECK.equals(alarm.getCheckId());
            boolean overCeiling = BuyCeilingCheck.ID.equals(alarm.getCheckId()) && alarm.getSeverity() == DoctorStatus.CRIT;
            boolean notifiable = alarm.getCategory() == AlarmCategory.SYSTEM || assetToValidate || overCeiling;
            if (notifiable && (alarm.getSeverity() == DoctorStatus.WARN || alarm.getSeverity() == DoctorStatus.CRIT)) {
                NotificationSeverity severity = alarm.getSeverity() == DoctorStatus.CRIT ? NotificationSeverity.ERROR : NotificationSeverity.WARNING;
                notifications.publishToAdmins(assetToValidate
                        ? new NotificationEvent(NotificationFlow.ADMIN, NotificationType.ASSET_TO_VALIDATE, severity, KEY_PREFIX + alarm.getAlarmKey(),
                                alarm.getMessage(), alarm.getSubject())
                        : new NotificationEvent(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, severity, KEY_PREFIX + alarm.getAlarmKey(),
                                alarm.getSubject() + " : " + alarm.getMessage(), null));
            } else {
                notifications.clearForAdmins(KEY_PREFIX + alarm.getAlarmKey());
            }
        } catch (RuntimeException e) {
            log.warn("Notification admin impossible pour l'alarme {} : {}", alarm.getAlarmKey(), e.toString());
        }
    }

    /**
     * Rattrapage : repasse toutes les alarmes ouvertes (ACTIVE ou ACKED) dans {@link #onAlarm}. Couvre les alarmes levées hors passe du Docteur
     * ({@code raise} ne touche pas une alarme déjà ouverte) ou antérieures au déploiement ; sans effet si la notification existe déjà.
     */
    public void syncOpenAlarms() {
        for (Alarm alarm : alarms.findByStateInOrderByLastSeenDesc(EnumSet.of(AlarmState.ACTIVE, AlarmState.ACKED))) {
            onAlarm(alarm);
        }
    }

    /** Alarme résolue : clôt la notification des admins. */
    public void onResolved(String alarmKey) {
        try {
            notifications.clearForAdmins(KEY_PREFIX + alarmKey);
        } catch (RuntimeException e) {
            log.warn("Clôture de la notification admin impossible pour l'alarme {} : {}", alarmKey, e.toString());
        }
    }
}
