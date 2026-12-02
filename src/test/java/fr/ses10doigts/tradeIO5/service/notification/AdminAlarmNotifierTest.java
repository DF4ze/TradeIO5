package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@DisplayName("AdminAlarmNotifier : alarmes SYSTEM WARN / CRIT, et actif à valider")
class AdminAlarmNotifierTest {

    private final NotificationService notifications = mock(NotificationService.class);
    private final fr.ses10doigts.tradeIO5.repository.doctor.AlarmRepository alarms = mock(fr.ses10doigts.tradeIO5.repository.doctor.AlarmRepository.class);
    private final AdminAlarmNotifier notifier = new AdminAlarmNotifier(notifications, alarms);

    private static Alarm alarm(AlarmCategory category, DoctorStatus severity) {
        return Alarm.builder().alarmKey("DATABASE:db").subject("db").category(category).severity(severity).message("lente").build();
    }

    @Test
    @DisplayName("SYSTEM CRIT : notifie les admins en ERROR")
    void systemCrit() {
        notifier.onAlarm(alarm(AlarmCategory.SYSTEM, DoctorStatus.CRIT));
        ArgumentCaptor<NotificationEvent> captor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(notifications).publishToAdmins(captor.capture());
        assertEquals(NotificationSeverity.ERROR, captor.getValue().severity());
        assertEquals("ALARM:DATABASE:db", captor.getValue().dedupKey());
    }

    @Test
    @DisplayName("STRATEGY ou INFO : aucune notification, la notification éventuelle est clôturée")
    void strategyAndInfoDoNotNotify() {
        notifier.onAlarm(alarm(AlarmCategory.STRATEGY, DoctorStatus.CRIT));
        notifier.onAlarm(alarm(AlarmCategory.SYSTEM, DoctorStatus.INFO));
        verify(notifications, never()).publishToAdmins(any());
        verify(notifications, org.mockito.Mockito.times(2)).clearForAdmins("ALARM:DATABASE:db");
    }

    @Test
    @DisplayName("alarme résolue : notification clôturée ; un échec n'est jamais propagé")
    void resolvedAndBestEffort() {
        notifier.onResolved("DATABASE:db");
        verify(notifications).clearForAdmins("ALARM:DATABASE:db");
        doThrow(new IllegalStateException("db")).when(notifications).publishToAdmins(any());
        notifier.onAlarm(alarm(AlarmCategory.SYSTEM, DoctorStatus.WARN));
    }

    @Test
    @DisplayName("actif à valider (STRATEGY CRIT) : notifie les admins, type ASSET_TO_VALIDATE avec l'actif")
    void assetToValidate() {
        Alarm a = Alarm.builder().alarmKey("NEW_ASSET_PROPOSAL:SOL").checkId("NEW_ASSET_PROPOSAL").subject("SOL").category(AlarmCategory.STRATEGY)
                .severity(DoctorStatus.CRIT).message("Proposition SOL à valider").build();
        notifier.onAlarm(a);
        ArgumentCaptor<NotificationEvent> captor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(notifications).publishToAdmins(captor.capture());
        assertEquals(fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType.ASSET_TO_VALIDATE, captor.getValue().type());
        assertEquals("SOL", captor.getValue().assetSymbol());
        assertEquals("ALARM:NEW_ASSET_PROPOSAL:SOL", captor.getValue().dedupKey());
    }

    @Test
    @DisplayName("rattrapage : les alarmes déjà ouvertes (actif à valider levé avant) sont notifiées")
    void syncOpenAlarms() {
        Alarm a = Alarm.builder().alarmKey("NEW_ASSET_PROPOSAL:SOL").checkId("NEW_ASSET_PROPOSAL").subject("SOL").category(AlarmCategory.STRATEGY)
                .severity(DoctorStatus.CRIT).message("à valider").build();
        org.mockito.Mockito.when(alarms.findByStateInOrderByLastSeenDesc(any())).thenReturn(java.util.List.of(a, alarm(AlarmCategory.STRATEGY, DoctorStatus.WARN)));
        notifier.syncOpenAlarms();
        verify(notifications).publishToAdmins(any());
        verify(notifications).clearForAdmins("ALARM:DATABASE:db");
    }
}
