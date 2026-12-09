package fr.ses10doigts.tradeIO5.model.dto;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;

import java.time.Instant;
import java.util.List;

/** DTO du canal On App. {@code active} : la condition à l'origine de la notification dure encore. */
public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationDto(Long id, NotificationFlow flow, NotificationType type, NotificationSeverity severity, String message,
                                  String assetSymbol, String provider, Instant createdAt, Instant readAt, boolean active) {
    }

    public record NotificationPageDto(List<NotificationDto> items, long total, int page, int size) {
    }

    /** Non-lus par flux ; {@code admin} vaut 0 pour un non-admin. */
    public record UnreadCountDto(long user, long admin, long total) {
    }
}
