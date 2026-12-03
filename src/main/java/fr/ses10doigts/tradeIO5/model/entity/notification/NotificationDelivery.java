package fr.ses10doigts.tradeIO5.model.entity.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Remise d'une notification sur un canal (une ligne par notification et par canal). ON_APP : SENT dès la création. */
@Entity
@Table(name = "notification_delivery", indexes = {@Index(name = "ix_delivery_notification", columnList = "notification_id"),
        @Index(name = "ix_delivery_due", columnList = "channel,status,next_attempt_at")},
        uniqueConstraints = @jakarta.persistence.UniqueConstraint(name = "uq_delivery_notification_channel", columnNames = {"notification_id", "channel"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false)
    private Notification notification;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DeliveryChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private DeliveryStatus status;

    @Column(nullable = false)
    private int attempts;

    private Instant sentAt;

    /** Prochain essai d'une remise PENDING (Telegram) ; nul = tout de suite. */
    private Instant nextAttemptAt;

    /** Fin des heures calmes pour lesquelles la remise a été différée (nul = non différée) ; la péremption se mesure depuis cet instant. */
    private Instant deferUntil;

    @Column(length = Notification.TEXT_MAX)
    private String error;
}
