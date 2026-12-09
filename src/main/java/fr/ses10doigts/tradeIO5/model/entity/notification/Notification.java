package fr.ses10doigts.tradeIO5.model.entity.notification;

import fr.ses10doigts.tradeIO5.security.model.User;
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

/**
 * Notification persistée, propre à un destinataire. {@code dedupKey} identifie la condition : tant que {@code clearedAt} est nul
 * (condition toujours vraie), aucune autre notification n'est créée pour cette clé, lue ou non. La condition disparue, {@code clearedAt}
 * est posé et la notification reste consultable ; une réapparition crée une nouvelle notification.
 */
@Entity
@Table(name = "notification", indexes = {
        @Index(name = "ix_notification_user_read", columnList = "user_id,read_at"),
        @Index(name = "ix_notification_user_key", columnList = "user_id,dedup_key,cleared_at")})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {

    public static final int KEY_MAX = 200;
    public static final int TEXT_MAX = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private NotificationFlow flow;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private NotificationSeverity severity;

    @Column(nullable = false, length = KEY_MAX)
    private String dedupKey;

    @Column(length = TEXT_MAX)
    private String message;

    @Column(length = 16)
    private String assetSymbol;

    /** Provider (exchange) cité par la notification, quand il est connu. */
    @Column(length = 24)
    private String provider;

    @Column(nullable = false)
    private Instant createdAt;

    /** Nul tant que non lue. */
    private Instant readAt;

    /** Nul tant que la condition à l'origine de la notification dure. */
    private Instant clearedAt;
}
