package fr.ses10doigts.tradeIO5.service.notification;

/** Constantes des notifications. */
public final class NotificationDefaults {

    /** Cadence du job d'évaluation du flux user (ms, défaut 5 min), comme le Docteur. */
    public static final String INTERVAL_MS = "${tradeio.notifications.interval-ms:300000}";
    public static final String INITIAL_DELAY_MS = "${tradeio.notifications.initial-delay-ms:90000}";
    /** Taille de page maximale de la liste. */
    public static final int PAGE_MAX = 100;

    private NotificationDefaults() {
    }
}
