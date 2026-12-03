package fr.ses10doigts.tradeIO5.service.doctor;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;

import java.time.Instant;
import java.util.List;

/**
 * Photo d'une passe du Docteur. {@code worst} = pire statut parmi les verdicts SYSTEM ({@code UNKNOWN} ignoré s'il y a mieux à dire ;
 * les verdicts STRATEGY n'y entrent pas : le statut du Diagnostic ne parle que du fonctionnement).
 */
public record DoctorReport(Instant runAt, DoctorStatus worst, List<Entry> results) {

    /** Verdict d'un contrôle pour un sujet, enrichi des métadonnées du contrôle. */
    public record Entry(String checkId, String label, DoctorFamily family, DoctorImpact impact, AlarmCategory category,
                        String subject, DoctorStatus status, String message, boolean persistenceGated, Instant persistingSince, Long ownerUserId) {

        public Entry(String checkId, String label, DoctorFamily family, DoctorImpact impact, AlarmCategory category, String subject, DoctorStatus status,
                     String message) {
            this(checkId, label, family, impact, category, subject, status, message, false, null, null);
        }

        public String alarmKey() {
            return checkId + ":" + subject;
        }
    }
}
