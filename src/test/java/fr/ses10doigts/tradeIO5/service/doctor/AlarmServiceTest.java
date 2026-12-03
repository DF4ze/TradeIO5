package fr.ses10doigts.tradeIO5.service.doctor;

import fr.ses10doigts.tradeIO5.model.entity.doctor.Alarm;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmState;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.repository.doctor.AlarmRepository;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest
@DisplayName("AlarmService")
class AlarmServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-06T10:00:00Z");

    @Autowired
    private AlarmRepository repository;

    private FixedDomainClock clock;
    private AlarmService service;

    @BeforeEach
    void setUp() {
        clock = new FixedDomainClock(T0);
        service = new AlarmService(repository, clock, org.mockito.Mockito.mock(fr.ses10doigts.tradeIO5.service.notification.AdminAlarmNotifier.class));
    }

    private DoctorReport.Entry entry(String check, String subject, DoctorStatus status, String message) {
        return new DoctorReport.Entry(check, "label", DoctorFamily.PLANNING, DoctorImpact.EXECUTION, AlarmCategory.SYSTEM, subject, status, message);
    }

    private void pass(Set<String> evaluated, DoctorReport.Entry... entries) {
        service.reconcile(new DoctorReport(clock.now(), DoctorStatus.OK, List.of(entries)), evaluated);
    }

    private List<Alarm> all() {
        return repository.findAllByOrderByLastSeenDesc();
    }

    @Test
    @DisplayName("un défaut ouvre une alarme unique, une 2e passe la met à jour sans doublon")
    void opensThenUpdates() {
        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m1"));
        clock.advance(Duration.ofMinutes(5));
        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m2"));

        assertEquals(1, all().size());
        Alarm a = all().getFirst();
        assertEquals(AlarmState.ACTIVE, a.getState());
        assertEquals(2, a.getOccurrences());
        assertEquals("m2", a.getMessage());
        assertEquals(T0, a.getFirstSeen());
        assertEquals(T0.plus(Duration.ofMinutes(5)), a.getLastSeen());
    }

    @Test
    @DisplayName("acquittée : reste acquittée à gravité égale, se rouvre si la gravité monte")
    void ackThenEscalation() {
        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m"));
        Long id = all().getFirst().getId();
        service.acknowledge(id, "clem", "vu");

        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m"));
        assertEquals(AlarmState.ACKED, repository.findById(id).orElseThrow().getState());
        assertEquals("clem", repository.findById(id).orElseThrow().getAckedBy());

        pass(Set.of("C"), entry("C", "s", DoctorStatus.CRIT, "pire"));
        Alarm a = repository.findById(id).orElseThrow();
        assertEquals(AlarmState.ACTIVE, a.getState());
        assertEquals(DoctorStatus.CRIT, a.getSeverity());
    }

    @Test
    @DisplayName("retour à OK : résolue ; une récidive < 24 h rouvre la MÊME alarme (pas de doublon)")
    void recurrenceWithinWindowReopensSameAlarm() {
        pass(Set.of("C"), entry("C", "s", DoctorStatus.CRIT, "m"));
        Long first = all().getFirst().getId();
        pass(Set.of("C"), entry("C", "s", DoctorStatus.OK, "ok"));
        assertEquals(AlarmState.RESOLVED, repository.findById(first).orElseThrow().getState());

        clock.advance(Duration.ofHours(3));
        pass(Set.of("C"), entry("C", "s", DoctorStatus.CRIT, "encore"));

        assertEquals(1, all().size());
        Alarm reopened = all().getFirst();
        assertEquals(first, reopened.getId());
        assertEquals(AlarmState.ACTIVE, reopened.getState());
        assertNull(reopened.getResolvedAt());
        assertEquals(2, reopened.getOccurrences());
        assertEquals("encore", reopened.getMessage());
        assertEquals(T0, reopened.getFirstSeen());
    }

    @Test
    @DisplayName("une récidive plus de 24 h après la résolution ouvre une NOUVELLE alarme")
    void recurrenceAfterWindowOpensNewAlarm() {
        pass(Set.of("C"), entry("C", "s", DoctorStatus.CRIT, "m"));
        Long first = all().getFirst().getId();
        pass(Set.of("C"), entry("C", "s", DoctorStatus.OK, "ok"));

        clock.advance(Duration.ofHours(DoctorDefaults.ALARM_REOPEN_WINDOW_HOURS + 1));
        pass(Set.of("C"), entry("C", "s", DoctorStatus.CRIT, "encore"));

        assertEquals(2, all().size());
        Alarm open = repository.findFirstByAlarmKeyAndStateNotOrderByIdDesc("C:s", AlarmState.RESOLVED).orElseThrow();
        assertNotEquals(first, open.getId());
    }

    @Test
    @DisplayName("UNKNOWN ne crée ni ne résout rien")
    void unknownTouchesNothing() {
        pass(Set.of("C"), entry("C", "s", DoctorStatus.UNKNOWN, "?"));
        assertEquals(0, all().size());

        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m"));
        pass(Set.of("C"), entry("C", "s", DoctorStatus.UNKNOWN, "?"));
        assertEquals(AlarmState.ACTIVE, all().getFirst().getState());
    }

    @Test
    @DisplayName("sujet disparu : alarme résolue si le contrôle a été évalué, laissée si le contrôle a planté")
    void disappearedSubject() {
        pass(Set.of("C"), entry("C", "plan#1", DoctorStatus.WARN, "m"));

        pass(Set.of());
        assertEquals(AlarmState.ACTIVE, all().getFirst().getState());

        pass(Set.of("C"));
        assertEquals(AlarmState.RESOLVED, all().getFirst().getState());
    }

    @Test
    @DisplayName("sommeil : masque jusqu'à l'échéance puis rouvre si le défaut persiste")
    void snoozeExpires() {
        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m"));
        Long id = all().getFirst().getId();
        service.snooze(id, "clem", 2, "connu");
        assertEquals(T0.plus(Duration.ofHours(2)), repository.findById(id).orElseThrow().getSnoozeUntil());

        clock.advance(Duration.ofHours(1));
        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m"));
        assertEquals(AlarmState.ACKED, repository.findById(id).orElseThrow().getState());

        clock.advance(Duration.ofHours(2));
        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m"));
        Alarm a = repository.findById(id).orElseThrow();
        assertEquals(AlarmState.ACTIVE, a.getState());
        assertNull(a.getSnoozeUntil());
    }

    @Test
    @DisplayName("garde-fous : durée de sommeil bornée, alarme inconnue ou résolue refusée")
    void guards() {
        pass(Set.of("C"), entry("C", "s", DoctorStatus.WARN, "m"));
        Long id = all().getFirst().getId();
        assertThrows(IllegalArgumentException.class, () -> service.snooze(id, "clem", 0, null));
        assertThrows(IllegalArgumentException.class, () -> service.snooze(id, "clem", DoctorDefaults.SNOOZE_MAX_HOURS + 1, null));
        assertThrows(IllegalArgumentException.class, () -> service.acknowledge(999_999L, "clem", null));

        pass(Set.of("C"), entry("C", "s", DoctorStatus.OK, "ok"));
        assertThrows(IllegalArgumentException.class, () -> service.acknowledge(id, "clem", null));
    }

    @Test
    @DisplayName("countActiveByCheckId : compte les alarmes ACTIVE du contrôle, pas les acquittées ni celles d'un autre contrôle")
    void countsActiveByCheck() {
        pass(Set.of("C", "D"), entry("C", "s1", DoctorStatus.WARN, "m"), entry("C", "s2", DoctorStatus.WARN, "m"), entry("D", "s3", DoctorStatus.WARN, "m"));
        assertEquals(2, service.countActiveByCheckId("C"));
        service.acknowledge(all().stream().filter(a -> a.getSubject().equals("s1")).findFirst().orElseThrow().getId(), "root", "vu");
        assertEquals(1, service.countActiveByCheckId("C"));
        assertEquals(1, service.countActiveByCheckId("D"));
        assertEquals(0, service.countActiveByCheckId("X"));
    }

    private DoctorReport.Entry strategy(String check, String subject, DoctorStatus status) {
        return new DoctorReport.Entry(check, "label", DoctorFamily.EXECUTION, DoctorImpact.QUALITY, AlarmCategory.STRATEGY, subject, status, "m");
    }

    @Test
    @DisplayName("catégorie : persistée par l'émetteur, filtre de liste par catégorie, compteurs par gravité ET catégorie")
    void categoryFilterAndCounts() {
        pass(Set.of("C", "S"), entry("C", "sys", DoctorStatus.WARN, "m"), strategy("S", "strat-warn", DoctorStatus.WARN),
                strategy("S", "strat-info", DoctorStatus.INFO), strategy("S", "strat-crit", DoctorStatus.CRIT));

        assertEquals(4, service.list(Set.of(AlarmState.ACTIVE), null).size());
        assertEquals(1, service.list(Set.of(AlarmState.ACTIVE), AlarmCategory.SYSTEM).size());
        assertEquals(3, service.list(Set.of(AlarmState.ACTIVE), AlarmCategory.STRATEGY).size());
        assertEquals(1, service.countOpenBySeverity(DoctorStatus.WARN, AlarmCategory.SYSTEM));
        assertEquals(1, service.countOpenBySeverity(DoctorStatus.WARN, AlarmCategory.STRATEGY));
        assertEquals(1, service.countOpenBySeverity(DoctorStatus.INFO, AlarmCategory.STRATEGY));
        assertEquals(0, service.countOpenBySeverity(DoctorStatus.INFO, AlarmCategory.SYSTEM));
    }

    @Test
    @DisplayName("INFO : alarme créée mais jamais comptée WARN / CRIT ; INFO -> WARN rouvre une alarme acquittée, WARN -> INFO la laisse acquittée")
    void infoNeverCountedAndEscalates() {
        pass(Set.of("S"), strategy("S", "lien", DoctorStatus.INFO));
        Alarm a = all().getFirst();
        assertEquals(DoctorStatus.INFO, a.getSeverity());
        assertEquals(0, service.countOpenBySeverity(DoctorStatus.WARN, AlarmCategory.STRATEGY) + service.countOpenBySeverity(DoctorStatus.CRIT, AlarmCategory.STRATEGY));

        service.acknowledge(a.getId(), "clem", null);
        pass(Set.of("S"), strategy("S", "lien", DoctorStatus.INFO));
        assertEquals(AlarmState.ACKED, all().getFirst().getState());

        pass(Set.of("S"), strategy("S", "lien", DoctorStatus.WARN));
        assertEquals(AlarmState.ACTIVE, all().getFirst().getState(), "INFO -> WARN = gravité en hausse");

        service.acknowledge(a.getId(), "clem", null);
        pass(Set.of("S"), strategy("S", "lien", DoctorStatus.INFO));
        assertEquals(AlarmState.ACKED, all().getFirst().getState(), "WARN -> INFO ne désacquitte pas");
        assertEquals(DoctorStatus.INFO, all().getFirst().getSeverity());
    }

    private DoctorReport.Entry gated(String subject, Instant since, Long owner) {
        return new DoctorReport.Entry("L", "label", DoctorFamily.DATA, DoctorImpact.EXECUTION, AlarmCategory.STRATEGY, subject, DoctorStatus.WARN, "lien suspendu",
                true, since, owner);
    }

    @Test
    @DisplayName("seuil de persistance : WARN « gated » reste INFO avant N jours (depuis la 1re vue), puis passe WARN ; l'alarme acquittée se rouvre")
    void persistenceGateWithFirstSeen() {
        service.setStrategyWarnAfterDays(3);
        pass(Set.of("L"), gated("lien#1", null, 7L));
        Alarm a = all().getFirst();
        assertEquals(DoctorStatus.INFO, a.getSeverity());
        assertEquals(7L, a.getOwnerUserId());
        assertEquals(true, a.getMessage().contains("suivi INFO"));
        service.acknowledge(a.getId(), "root", "vu");

        clock.advance(Duration.ofDays(2));
        pass(Set.of("L"), gated("lien#1", null, 7L));
        assertEquals(DoctorStatus.INFO, all().getFirst().getSeverity());
        assertEquals(AlarmState.ACKED, all().getFirst().getState());

        clock.advance(Duration.ofDays(1));
        pass(Set.of("L"), gated("lien#1", null, 7L));
        assertEquals(1, all().size());
        assertEquals(DoctorStatus.WARN, all().getFirst().getSeverity());
        assertEquals(AlarmState.ACTIVE, all().getFirst().getState(), "INFO -> WARN rouvre l'alarme acquittée");
        assertEquals(false, all().getFirst().getMessage().contains("suivi INFO"));
    }

    @Test
    @DisplayName("seuil de persistance : début du défaut fourni par l'émetteur (série de plans) ; CRIT et verdicts non gated jamais retenus")
    void persistenceGateWithSince() {
        service.setStrategyWarnAfterDays(3);
        pass(Set.of("L"), gated("s-old", T0.minus(Duration.ofDays(4)), null), gated("s-new", T0.minus(Duration.ofDays(1)), null));
        assertEquals(DoctorStatus.WARN, all().stream().filter(x -> x.getSubject().equals("s-old")).findFirst().orElseThrow().getSeverity());
        assertEquals(DoctorStatus.INFO, all().stream().filter(x -> x.getSubject().equals("s-new")).findFirst().orElseThrow().getSeverity());

        DoctorReport.Entry crit = new DoctorReport.Entry("L", "label", DoctorFamily.DATA, DoctorImpact.EXECUTION, AlarmCategory.STRATEGY, "crit", DoctorStatus.CRIT, "m",
                true, null, null);
        pass(Set.of("L"), crit, strategy("L", "plain", DoctorStatus.WARN));
        assertEquals(DoctorStatus.CRIT, all().stream().filter(x -> x.getSubject().equals("crit")).findFirst().orElseThrow().getSeverity());
        assertEquals(DoctorStatus.WARN, all().stream().filter(x -> x.getSubject().equals("plain")).findFirst().orElseThrow().getSeverity());
    }
}
