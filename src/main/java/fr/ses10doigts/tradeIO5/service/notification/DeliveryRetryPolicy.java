package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Politique commune des canaux à remise différée (Telegram, Mail) : lot par passe, nombre d'essais, backoff, péremption. Un canal ne redéfinit pas ces
 * valeurs.
 */
public final class DeliveryRetryPolicy {

    /** Remises traitées au plus par passe. */
    public static final int BATCH = 20;
    /** Au {@code MAX_ATTEMPTS}-ième échec retryable, la remise passe {@code FAILED}. */
    public static final int MAX_ATTEMPTS = 4;
    /** Une notification plus ancienne n'est plus envoyée ({@code SKIPPED}). */
    public static final Duration STALE_AFTER = Duration.ofHours(1);
    /** Délai avant l'essai n+1 (après l'échec n), au-delà : dernier palier. */
    private static final List<Duration> BACKOFF = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));

    private DeliveryRetryPolicy() {
    }

    /** Notification clôturée entre-temps, ou trop ancienne pour être encore utile. */
    public static boolean isObsolete(Notification n, Instant now) {
        return isObsolete(n, null, now);
    }

    /**
     * Idem, la péremption se mesurant depuis la fin des heures calmes ({@code deferUntil}) quand la remise a été différée : une remise qui a dormi
     * toute la nuit reste valable à l'ouverture de la plage, pas {@link #STALE_AFTER} après sa création.
     */
    public static boolean isObsolete(Notification n, Instant deferUntil, Instant now) {
        Instant from = deferUntil != null && deferUntil.isAfter(n.getCreatedAt()) ? deferUntil : n.getCreatedAt();
        return n.getClearedAt() != null || now.isAfter(from.plus(STALE_AFTER));
    }

    /** Délai avant le prochain essai après {@code attempts} essais ; un {@code Retry-After} du service, s'il est plus long, l'emporte. */
    public static Duration waitAfter(int attempts, Integer retryAfterSeconds) {
        Duration wait = BACKOFF.get(Math.min(Math.max(attempts, 1), BACKOFF.size()) - 1);
        if (retryAfterSeconds != null && Duration.ofSeconds(retryAfterSeconds).compareTo(wait) > 0) {
            wait = Duration.ofSeconds(retryAfterSeconds);
        }
        return wait;
    }
}
