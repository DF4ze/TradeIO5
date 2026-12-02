package fr.ses10doigts.tradeIO5.repository.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {

    /** Remises des notifications clôturées avant {@code cutoff} : à purger AVANT les notifications. */
    @Modifying
    @Query("delete from NotificationDelivery d where d.notification.id in "
            + "(select n.id from Notification n where n.clearedAt is not null and n.clearedAt < :cutoff)")
    int purgeOfNotificationsClearedBefore(@Param("cutoff") Instant cutoff);
}
