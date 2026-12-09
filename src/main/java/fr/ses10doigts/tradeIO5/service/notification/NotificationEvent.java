package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;

/** Événement à notifier (non persisté). {@code dedupKey} identifie la condition : un même événement ne notifie qu'une fois tant qu'il dure. */
public record NotificationEvent(NotificationFlow flow, NotificationType type, NotificationSeverity severity, String dedupKey,
                                String message, String assetSymbol, String provider) {

    /** Sans provider. */
    public NotificationEvent(NotificationFlow flow, NotificationType type, NotificationSeverity severity, String dedupKey, String message,
                             String assetSymbol) {
        this(flow, type, severity, dedupKey, message, assetSymbol, null);
    }
}
