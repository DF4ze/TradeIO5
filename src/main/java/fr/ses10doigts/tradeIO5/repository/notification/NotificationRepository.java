package fr.ses10doigts.tradeIO5.repository.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Optional<Notification> findFirstByUserAndDedupKeyAndClearedAtIsNullOrderByIdDesc(User user, String dedupKey);

    List<Notification> findByUserAndFlowAndClearedAtIsNull(User user, NotificationFlow flow);

    List<Notification> findByFlowAndDedupKeyAndClearedAtIsNull(NotificationFlow flow, String dedupKey);

    /** Condition SQL : la notification a une remise On App (sinon elle n'existe que pour les autres canaux ou le récap). */
    String ON_APP = " and exists (select 1 from NotificationDelivery d where d.notification = n"
            + " and d.channel = fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel.ON_APP)";

    /** Liste On App, de la plus récente à la plus ancienne. */
    @Query("select n from Notification n where n.user = :user and n.flow in :flows and (:unreadOnly = false or n.readAt is null)" + ON_APP
            + " order by n.id desc")
    Page<Notification> findOnApp(@Param("user") User user, @Param("flows") Collection<NotificationFlow> flows,
            @Param("unreadOnly") boolean unreadOnly, Pageable pageable);

    /** Notifications créées dans {@code [from, to)} pour un flux, hors un type (récap quotidien : événements du jour). */
    List<Notification> findByUserAndFlowAndTypeNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(User user, NotificationFlow flow,
            fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType excluded, Instant from, Instant to);

    @Query("select count(n) from Notification n where n.user = :user and n.flow = :flow and n.readAt is null" + ON_APP)
    long countUnreadOnApp(@Param("user") User user, @Param("flow") NotificationFlow flow);

    Optional<Notification> findByIdAndUser(Long id, User user);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.user = :user and n.flow in :flows and n.readAt is null" + ON_APP)
    int markAllRead(@Param("user") User user, @Param("flows") Collection<NotificationFlow> flows, @Param("now") Instant now);

    /** Purge des notifications dont la condition a disparu avant {@code cutoff} (les remises partent en cascade, FK). */
    @Modifying
    @Query("delete from Notification n where n.clearedAt is not null and n.clearedAt < :cutoff")
    int purgeClearedBefore(@Param("cutoff") Instant cutoff);
}
