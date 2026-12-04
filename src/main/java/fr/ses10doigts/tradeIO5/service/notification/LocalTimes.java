package fr.ses10doigts.tradeIO5.service.notification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.zone.ZoneRules;
import java.util.List;

/** Conversion « heure locale d'un user → instant », changements d'heure compris (heures calmes et récap). */
final class LocalTimes {

    private LocalTimes() {
    }

    /**
     * Instant où l'horloge locale marque {@code minute} (minutes depuis minuit) le jour {@code date}. Heure inexistante (passage à l'heure d'été) :
     * l'instant du saut. Heure doublée (passage à l'heure d'hiver) : la 1re occurrence, ou la 2e si la 1re précède {@code notBefore}
     * ({@code null} = toujours la 1re).
     */
    static Instant at(LocalDate date, int minute, ZoneId zone, Instant notBefore) {
        LocalDateTime local = LocalDateTime.of(date, LocalTime.of(minute / 60, minute % 60));
        ZoneRules rules = zone.getRules();
        List<ZoneOffset> offsets = rules.getValidOffsets(local);
        if (offsets.isEmpty()) {
            return rules.getTransition(local).getInstant();
        }
        Instant first = local.toInstant(offsets.getFirst());
        return notBefore != null && first.isBefore(notBefore) ? local.toInstant(offsets.getLast()) : first;
    }
}
