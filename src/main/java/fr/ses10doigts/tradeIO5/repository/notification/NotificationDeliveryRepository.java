package fr.ses10doigts.tradeIO5.repository.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryStatus;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {

    /** Remises des notifications clôturées avant {@code cutoff} : à purger AVANT les notifications. */
    @Modifying
    @Query("delete from NotificationDelivery d where d.notification.id in "
            + "(select n.id from Notification n where n.clearedAt is not null and n.clearedAt < :cutoff)")
    int purgeOfNotificationsClearedBefore(@Param("cutoff") Instant cutoff);

    /** Remises non différées d'un canal à traiter : PENDING dont l'heure d'essai est passée (ou non fixée), les plus anciennes d'abord. */
    @Query("select d from NotificationDelivery d join fetch d.notification n join fetch n.user where d.channel = :channel and d.status = :status "
            + "and d.deferUntil is null and (d.nextAttemptAt is null or d.nextAttemptAt <= :now) order by d.id")
    List<NotificationDelivery> findDue(@Param("channel") DeliveryChannel channel, @Param("status") DeliveryStatus status,
                                       @Param("now") Instant now, Pageable page);

    /** Idem pour les remises différées par les heures calmes, sans limite : un groupe de digest ne doit pas être coupé par un lot. */
    @Query("select d from NotificationDelivery d join fetch d.notification n join fetch n.user where d.channel = :channel and d.status = :status "
            + "and d.deferUntil is not null and (d.nextAttemptAt is null or d.nextAttemptAt <= :now) order by d.id")
    List<NotificationDelivery> findDueDeferred(@Param("channel") DeliveryChannel channel, @Param("status") DeliveryStatus status,
                                               @Param("now") Instant now);

    /** Messages non partis (notifications créées depuis {@code since}) : échec terminal, ou abandon après essai d'une notification encore ouverte. */
    @Query("select d from NotificationDelivery d join fetch d.notification n where n.createdAt >= :since "
            + "and (d.status = :failed or (d.status = :skipped and d.attempts > 0 and n.clearedAt is null)) order by d.id")
    List<NotificationDelivery> findUndelivered(@Param("since") Instant since, @Param("failed") DeliveryStatus failed,
                                               @Param("skipped") DeliveryStatus skipped);
}
