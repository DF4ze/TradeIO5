package fr.ses10doigts.tradeIO5.service.doctor;

import fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmState;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.repository.doctor.AlarmRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.AdminAlarmNotifier;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Cycle de vie des alarmes. {@link #reconcile} compare chaque passe du Docteur à l'état persistant : un défaut ouvre ou met à
 * jour l'alarme, un retour à OK la résout ; {@code UNKNOWN} ne touche à rien (pas de donnée pour juger). L'acquittement et la
 * mise en sommeil masquent sans résoudre ; l'alarme se rouvre si la gravité monte ou si le sommeil expire. Un défaut qui revient moins de {@link DoctorDefaults#ALARM_REOPEN_WINDOW_HOURS} h après sa résolution rouvre la même ligne (pas de doublon).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlarmService {

    private final AlarmRepository alarms;
    private final DomainClock clock;
    private final AdminAlarmNotifier notifier;

    /** Jours pendant lesquels un défaut STRATEGY « gated » (lien actif) reste INFO avant WARN ({@link DoctorDefaults#STRATEGY_WARN_AFTER_DAYS}). */
    @Value(DoctorDefaults.STRATEGY_WARN_AFTER_DAYS)
    @Setter
    private int strategyWarnAfterDays = DoctorDefaults.STRATEGY_WARN_AFTER_DAYS_DEFAULT;

    /**
     * @param report           verdicts de la passe
     * @param evaluatedChecks  contrôles exécutés sans exception (les alarmes des autres sont laissées telles quelles)
     */
    @Transactional
    public void reconcile(DoctorReport report, Set<String> evaluatedChecks) {
        Instant now = report.runAt();
        Set<String> seenKeys = new HashSet<>();
        for (DoctorReport.Entry entry : report.results()) {
            seenKeys.add(entry.alarmKey());
            switch (entry.status()) {
                case OK -> resolveIfOpen(entry.alarmKey(), now, "contrôle revenu OK");
                case UNKNOWN -> {
                    // pas de donnée : on ne crée ni ne résout rien
                }
                default -> upsert(entry, now);
            }
        }
        for (String checkId : evaluatedChecks) {
            for (Alarm alarm : alarms.findByCheckIdAndStateNot(checkId, AlarmState.RESOLVED)) {
                if (!seenKeys.contains(alarm.getAlarmKey())) {
                    close(alarm, now, "sujet disparu");
                }
            }
        }
    }

    /**
     * Alarme levée explicitement (hors passe du Docteur, ex. « actif à valider ») : ouvre l'alarme si aucune n'est ouverte pour cette clé
     * (ou rouvre celle résolue depuis moins de {@link DoctorDefaults#ALARM_REOPEN_WINDOW_HOURS} h), sinon ne change RIEN : un second appel
     * ne crée ni doublon ni occurrence, et ne désacquitte pas. Fermée par {@link #resolve}.
     */
    @Transactional
    public void raise(DoctorReport.Entry entry) {
        if (alarms.findFirstByAlarmKeyAndStateNotOrderByIdDesc(entry.alarmKey(), AlarmState.RESOLVED).isPresent()) {
            return;
        }
        upsert(entry, clock.now());
    }

    /** Clôt l'alarme ouverte portant cette clé (sans effet s'il n'y en a pas). */
    @Transactional
    public void resolve(String alarmKey, String why) {
        resolveIfOpen(alarmKey, clock.now(), why);
    }

    /**
     * Seuil de persistance : un WARN « gated » (défaut STRATEGY sur lien actif) reste INFO tant que le défaut n'a pas duré
     * {@code strategyWarnAfterDays} jours. Début du défaut = {@code persistingSince} de l'émetteur, sinon première vue de l'alarme ({@code knownFirstSeen},
     * ou maintenant si elle est nouvelle). CRIT et verdicts non « gated » : inchangés.
     */
    DoctorReport.Entry gate(DoctorReport.Entry entry, Instant knownFirstSeen, Instant now) {
        if (!entry.persistenceGated() || entry.status() != DoctorStatus.WARN) {
            return entry;
        }
        Instant since = entry.persistingSince() != null ? entry.persistingSince() : knownFirstSeen != null ? knownFirstSeen : now;
        Duration threshold = Duration.ofDays(strategyWarnAfterDays);
        if (!since.plus(threshold).isAfter(now)) {
            return entry;
        }
        return new DoctorReport.Entry(entry.checkId(), entry.label(), entry.family(), entry.impact(), entry.category(), entry.subject(),
                DoctorStatus.INFO, entry.message() + " (suivi INFO : WARN si le défaut persiste " + strategyWarnAfterDays + " j, depuis " + since + ")",
                true, entry.persistingSince(), entry.ownerUserId());
    }

    private void upsert(DoctorReport.Entry raw, Instant now) {
        Optional<Alarm> existing = alarms.findFirstByAlarmKeyAndStateNotOrderByIdDesc(raw.alarmKey(), AlarmState.RESOLVED);
        Optional<Alarm> recent = existing.isPresent() ? Optional.empty() : alarms.findFirstByAlarmKeyAndStateAndResolvedAtAfterOrderByIdDesc(raw.alarmKey(),
                AlarmState.RESOLVED, now.minus(Duration.ofHours(DoctorDefaults.ALARM_REOPEN_WINDOW_HOURS)));
        DoctorReport.Entry entry = gate(raw, existing.or(() -> recent).map(Alarm::getFirstSeen).orElse(null), now);
        if (existing.isEmpty()) {
            if (recent.isPresent()) {
                // Défaut revenu peu après sa résolution (ex. tampon de logs vidé au redémarrage) : même ligne, pas de doublon.
                Alarm alarm = recent.get();
                alarm.setState(AlarmState.ACTIVE);
                alarm.setResolvedAt(null);
                alarm.setSnoozeUntil(null);
                alarm.setSeverity(entry.status());
                alarm.setCategory(entry.category());
                alarm.setOwnerUserId(entry.ownerUserId());
                alarm.setMessage(cut(entry.message()));
                alarm.setLastSeen(now);
                alarm.setOccurrences(alarm.getOccurrences() + 1);
                alarms.save(alarm);
                notifier.onAlarm(alarm);
                log.info("Docteur : alarme rouverte {} (résolue depuis < {} h)", alarm.getAlarmKey(), DoctorDefaults.ALARM_REOPEN_WINDOW_HOURS);
                return;
            }
            Alarm created = alarms.save(Alarm.builder().alarmKey(entry.alarmKey()).checkId(entry.checkId()).subject(entry.subject())
                    .category(entry.category()).family(entry.family()).impact(entry.impact()).severity(entry.status()).state(AlarmState.ACTIVE)
                    .message(cut(entry.message())).firstSeen(now).lastSeen(now).occurrences(1).ownerUserId(entry.ownerUserId()).build());
            notifier.onAlarm(created);
            log.info("Docteur : alarme ouverte {} [{}] {}", entry.alarmKey(), entry.status(), entry.message());
            return;
        }
        Alarm alarm = existing.get();
        boolean escalated = entry.status().severityRank() > alarm.getSeverity().severityRank();
        boolean sleepOver = alarm.getSnoozeUntil() != null && now.isAfter(alarm.getSnoozeUntil());
        if (alarm.getState() == AlarmState.ACKED && (escalated || sleepOver)) {
            alarm.setState(AlarmState.ACTIVE);
            alarm.setSnoozeUntil(null);
            log.info("Docteur : alarme rouverte {} ({})", alarm.getAlarmKey(), escalated ? "gravité en hausse" : "sommeil terminé");
        }
        alarm.setSeverity(entry.status());
        alarm.setCategory(entry.category());
        alarm.setOwnerUserId(entry.ownerUserId());
        alarm.setMessage(cut(entry.message()));
        alarm.setLastSeen(now);
        alarm.setOccurrences(alarm.getOccurrences() + 1);
        alarms.save(alarm);
        notifier.onAlarm(alarm);
    }

    private void resolveIfOpen(String key, Instant now, String why) {
        alarms.findFirstByAlarmKeyAndStateNotOrderByIdDesc(key, AlarmState.RESOLVED).ifPresent(a -> close(a, now, why));
    }

    private void close(Alarm alarm, Instant now, String why) {
        alarm.setState(AlarmState.RESOLVED);
        alarm.setResolvedAt(now);
        alarms.save(alarm);
        notifier.onResolved(alarm.getAlarmKey());
        log.info("Docteur : alarme résolue {} ({})", alarm.getAlarmKey(), why);
    }

    /** Acquitte (vue, sans échéance). {@link IllegalArgumentException} si inconnue ou déjà résolue. */
    @Transactional
    public Alarm acknowledge(Long id, String actor, String comment) {
        Alarm alarm = open(id);
        mark(alarm, actor, comment);
        alarm.setSnoozeUntil(null);
        log.info("Docteur : alarme {} acquittée par {}", alarm.getAlarmKey(), actor);
        return alarms.save(alarm);
    }

    /** Acquitte et met en sommeil {@code hours} heures (1 à {@link DoctorDefaults#SNOOZE_MAX_HOURS}). */
    @Transactional
    public Alarm snooze(Long id, String actor, int hours, String comment) {
        if (hours < 1 || hours > DoctorDefaults.SNOOZE_MAX_HOURS) {
            throw new IllegalArgumentException("durée de sommeil hors bornes (1 à " + DoctorDefaults.SNOOZE_MAX_HOURS + " h)");
        }
        Alarm alarm = open(id);
        mark(alarm, actor, comment);
        alarm.setSnoozeUntil(clock.now().plus(Duration.ofHours(hours)));
        log.info("Docteur : alarme {} en sommeil {} h par {}", alarm.getAlarmKey(), hours, actor);
        return alarms.save(alarm);
    }

    /** Alarmes dans ces états ({@code null} ou vide : tous), d'une catégorie ({@code null} : toutes), plus récemment vues d'abord. */
    @Transactional(readOnly = true)
    public List<Alarm> list(Set<AlarmState> states, AlarmCategory category) {
        List<Alarm> list = states == null || states.isEmpty() ? alarms.findAllByOrderByLastSeenDesc()
                : alarms.findByStateInOrderByLastSeenDesc(EnumSet.copyOf(states));
        return category == null ? list : list.stream().filter(a -> a.getCategory() == category).toList();
    }

    /** Alarmes ouvertes non acquittées (ACTIVE) de cette gravité et de cette catégorie (INFO comprise : le compteur du menu ne l'additionne pas). */
    @Transactional(readOnly = true)
    public long countOpenBySeverity(DoctorStatus severity, AlarmCategory category) {
        return alarms.findByStateInOrderByLastSeenDesc(EnumSet.of(AlarmState.ACTIVE)).stream()
                .filter(a -> a.getSeverity() == severity && a.getCategory() == category).count();
    }

    /** Alarmes ouvertes non acquittées (ACTIVE) d'un contrôle : celles que compte la pastille du menu admin. */
    @Transactional(readOnly = true)
    public long countActiveByCheckId(String checkId) {
        return alarms.findByCheckIdAndStateNot(checkId, AlarmState.RESOLVED).stream().filter(a -> a.getState() == AlarmState.ACTIVE).count();
    }

    private Alarm open(Long id) {
        Alarm alarm = alarms.findById(id).orElseThrow(() -> new IllegalArgumentException("alarme introuvable : " + id));
        if (alarm.getState() == AlarmState.RESOLVED) {
            throw new IllegalArgumentException("alarme déjà résolue : " + id);
        }
        return alarm;
    }

    private void mark(Alarm alarm, String actor, String comment) {
        alarm.setState(AlarmState.ACKED);
        alarm.setAckedBy(cut(actor, 64));
        alarm.setAckedAt(clock.now());
        alarm.setAckComment(cut(comment, 300));
    }

    private static String cut(String value) {
        return cut(value, Alarm.TEXT_MAX);
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
