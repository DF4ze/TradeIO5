package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("DeliveryRetryPolicy : backoff, Retry-After, péremption")
class DeliveryRetryPolicyTest {

    private static final Instant T0 = Instant.parse("2026-12-02T10:00:00Z");

    @Test
    @DisplayName("backoff 1, 5, 15 min puis dernier palier")
    void backoff() {
        assertEquals(Duration.ofMinutes(1), DeliveryRetryPolicy.waitAfter(1, null));
        assertEquals(Duration.ofMinutes(5), DeliveryRetryPolicy.waitAfter(2, null));
        assertEquals(Duration.ofMinutes(15), DeliveryRetryPolicy.waitAfter(3, null));
        assertEquals(Duration.ofMinutes(15), DeliveryRetryPolicy.waitAfter(9, null));
    }

    @Test
    @DisplayName("Retry-After plus long que le backoff l'emporte, plus court est ignoré")
    void retryAfter() {
        assertEquals(Duration.ofSeconds(120), DeliveryRetryPolicy.waitAfter(1, 120));
        assertEquals(Duration.ofMinutes(1), DeliveryRetryPolicy.waitAfter(1, 5));
    }

    @Test
    @DisplayName("obsolète si clôturée ou plus vieille que STALE_AFTER")
    void obsolete() {
        Notification fresh = Notification.builder().createdAt(T0).build();
        assertFalse(DeliveryRetryPolicy.isObsolete(fresh, T0.plus(Duration.ofMinutes(59))));
        assertTrue(DeliveryRetryPolicy.isObsolete(fresh, T0.plus(Duration.ofMinutes(61))));
        Notification cleared = Notification.builder().createdAt(T0).clearedAt(T0).build();
        assertTrue(DeliveryRetryPolicy.isObsolete(cleared, T0));
    }

    @Test
    @DisplayName("remise différée : la péremption se mesure depuis la fin des heures calmes, pas depuis la création")
    void obsolescenceFromDeferral() {
        Notification n = Notification.builder().createdAt(T0).build();
        Instant end = T0.plus(Duration.ofHours(8));
        assertTrue(DeliveryRetryPolicy.isObsolete(n, T0.plus(Duration.ofHours(8))));
        assertFalse(DeliveryRetryPolicy.isObsolete(n, end, end.plus(Duration.ofMinutes(30))));
        assertTrue(DeliveryRetryPolicy.isObsolete(n, end, end.plus(Duration.ofMinutes(61))));
        Notification cleared = Notification.builder().createdAt(T0).clearedAt(T0.plus(Duration.ofHours(2))).build();
        assertTrue(DeliveryRetryPolicy.isObsolete(cleared, end, end), "condition disparue pendant les heures calmes");
    }
}
