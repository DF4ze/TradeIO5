package fr.ses10doigts.tradeIO5.model.entity.notification;

/** Gravité d'une notification (mêmes libellés que {@code AlertDto.severity} : WARNING, ERROR). */
public enum NotificationSeverity {
    INFO, WARNING, ERROR;

    public int rank() {
        return ordinal();
    }
}
