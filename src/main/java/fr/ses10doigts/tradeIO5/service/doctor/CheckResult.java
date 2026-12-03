package fr.ses10doigts.tradeIO5.service.doctor;

import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;

import java.time.Instant;

/**
 * Verdict d'un contrôle pour un sujet donné (un job, un plan, un disque…).
 * <p>
 * {@code persistenceGated} : défaut de STRATEGY sur lien actif, émis en WARN mais retenu en INFO par {@code AlarmService} tant qu'il n'a pas duré
 * {@code tradeio.doctor.strategy-warn-after-days} jours. {@code persistingSince} : début connu du défaut (nul = première apparition de l'alarme).
 * {@code ownerUserId} : utilisateur concerné (nul = défaut global).
 */
public record CheckResult(String subject, DoctorStatus status, String message, boolean persistenceGated, Instant persistingSince, Long ownerUserId) {

    public CheckResult(String subject, DoctorStatus status, String message) {
        this(subject, status, message, false, null, null);
    }

    public static CheckResult ok(String subject, String message) {
        return new CheckResult(subject, DoctorStatus.OK, message);
    }

    public static CheckResult unknown(String subject, String message) {
        return new CheckResult(subject, DoctorStatus.UNKNOWN, message);
    }

    /** Alarme visible mais jamais comptée (ex. défaut de stratégie sur un lien en simulation). */
    public static CheckResult info(String subject, String message) {
        return new CheckResult(subject, DoctorStatus.INFO, message);
    }

    public static CheckResult warn(String subject, String message) {
        return new CheckResult(subject, DoctorStatus.WARN, message);
    }

    public static CheckResult crit(String subject, String message) {
        return new CheckResult(subject, DoctorStatus.CRIT, message);
    }

    /** Ce verdict WARN n'est effectif qu'après le seuil de persistance ; {@code since} = début du défaut s'il est connu (sinon première vue de l'alarme). */
    public CheckResult gated(Instant since) {
        return new CheckResult(subject, status, message, true, since, ownerUserId);
    }

    /** Rattache le verdict à un utilisateur. */
    public CheckResult forUser(Long userId) {
        return new CheckResult(subject, status, message, persistenceGated, persistingSince, userId);
    }
}
