package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.AlertDto;
import fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmState;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import fr.ses10doigts.tradeIO5.repository.doctor.AlarmRepository;
import fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.preferences.UserAlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Flux USER : transforme les alertes dérivées de {@link UserAlertService} (état courant des actifs du user, types coupés exclus) en
 * notifications, à la transition. Chaque user, admin compris, n'est notifié que de ses propres actifs.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserNotificationService {

    private final UserAlertService alerts;
    private final NotificationService notifications;
    private final UserRepository users;
    private final AlarmRepository alarms;
    private final UserPreferencesService prefs;

    /** Contrôle du Docteur dont l'alarme WARN notifie le user concerné ({@code LinkSuspensionCheck}). */
    static final String LINK_CHECK_ID = "LINK_SUSPENDED";
    /** {@code lien#<id> <ACTIF> (user <id>)} : sujet de l'alarme d'un lien suspendu. */
    private static final Pattern LINK_SUBJECT = Pattern.compile("lien#(\\d+) (\\S+)");

    /** Évalue tous les users actifs ; l'échec d'un user n'arrête pas les autres. */
    public void syncAll() {
        for (User user : users.findByEnabledTrueAndArchivedAtIsNull()) {
            try {
                sync(user);
            } catch (RuntimeException e) {
                log.warn("Notifications : évaluation impossible pour {} : {}", user.getUsername(), e.toString());
            }
        }
    }

    public void sync(User user) {
        List<NotificationEvent> events = new ArrayList<>(events(alerts.alerts(user)));
        events.addAll(linkSuspensions(user));
        notifications.syncUserFlow(user, events);
    }

    /**
     * Liens suspendus du user dont l'alarme STRATEGY est passée WARN (seuil de persistance atteint, {@code AlarmService}) : une notification par lien,
     * clôturée quand l'alarme se résout. Un acquittement admin ne la touche pas ; un lien en simulation ou désactivé (alarme INFO) ne notifie jamais.
     */
    private List<NotificationEvent> linkSuspensions(User user) {
        if (prefs.alertsDisabled(user).contains(AlertType.LINK_SUSPENDED)) {
            return List.of();
        }
        List<NotificationEvent> out = new ArrayList<>();
        for (Alarm alarm : alarms.findByCheckIdAndOwnerUserIdAndStateNot(LINK_CHECK_ID, user.getId(), AlarmState.RESOLVED)) {
            if (alarm.getSeverity().severityRank() >= DoctorStatus.WARN.severityRank()) {
                out.add(linkEvent(alarm));
            }
        }
        return out;
    }

    static NotificationEvent linkEvent(Alarm alarm) {
        Matcher m = LINK_SUBJECT.matcher(alarm.getSubject() == null ? "" : alarm.getSubject());
        boolean found = m.find();
        String target = found ? m.group(1) : "alarm" + alarm.getId();
        return new NotificationEvent(NotificationFlow.USER, NotificationType.LINK_SUSPENDED, NotificationSeverity.WARNING,
                NotificationType.LINK_SUSPENDED + ":" + target, alarm.getMessage(), found ? m.group(2) : null);
    }

    static List<NotificationEvent> events(List<AlertDto> alerts) {
        Map<String, NotificationEvent> byKey = new LinkedHashMap<>();
        for (AlertDto a : alerts) {
            NotificationEvent event = toEvent(a);
            byKey.merge(event.dedupKey(), event, (x, y) -> y.severity().rank() > x.severity().rank() ? y : x);
        }
        return List.copyOf(byKey.values());
    }

    /** Clé : type + lien (sinon actif, sinon jour du plan) ; un plan en échec un nouveau jour est une nouvelle condition. */
    static NotificationEvent toEvent(AlertDto a) {
        NotificationType type = NotificationType.from(a.type());
        String target = a.bindingId() != null ? a.bindingId().toString() : a.assetSymbol() != null ? a.assetSymbol()
                : a.day() == null ? "" : a.day().toString();
        return new NotificationEvent(NotificationFlow.USER, type, NotificationSeverity.valueOf(a.severity()), type + ":" + target,
                a.message(), a.assetSymbol());
    }
}
