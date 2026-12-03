package fr.ses10doigts.tradeIO5.service.notification;

/** Constantes des notifications. */
public final class NotificationDefaults {

    /** Cadence du job d'évaluation du flux user (ms, défaut 5 min), comme le Docteur. */
    public static final String INTERVAL_MS = "${tradeio.notifications.interval-ms:300000}";
    public static final String INITIAL_DELAY_MS = "${tradeio.notifications.initial-delay-ms:90000}";
    /** Fuseau des heures de récap et des heures calmes : fixe, pas de fuseau par user. */
    public static final String ZONE_ID = "Europe/Paris";
    public static final java.time.ZoneId ZONE = java.time.ZoneId.of(ZONE_ID);
    /** Heure du récap quotidien par défaut (minutes depuis minuit, heure de Paris) : 10:00. */
    public static final int DEFAULT_RECAP_MINUTE = 10 * 60;
    /** Pas de choix de l'heure du récap (minutes) = cadence du job. */
    public static final int RECAP_STEP_MINUTES = 15;
    public static final String RECAP_CRON_PROPERTY = "tradeio.notifications.recap-cron";
    public static final String RECAP_CRON_DEFAULT = "0 */15 * * * *";
    /** Cron du {@code DailyRecapJob} (toutes les 15 min, heure de Paris). */
    public static final String RECAP_CRON = "${" + RECAP_CRON_PROPERTY + ":" + RECAP_CRON_DEFAULT + "}";
    /** Taille de page maximale de la liste. */
    public static final int PAGE_MAX = 100;

    private NotificationDefaults() {
    }
}
