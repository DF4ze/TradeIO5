package fr.ses10doigts.tradeIO5.service.notification;

/** Constantes des notifications. */
public final class NotificationDefaults {

    /** Cadence du job d'évaluation du flux user (ms, défaut 5 min), comme le Docteur. */
    public static final String INTERVAL_MS = "${tradeio.notifications.interval-ms:300000}";
    public static final String INITIAL_DELAY_MS = "${tradeio.notifications.initial-delay-ms:90000}";
    /** Fuseau par défaut d'un user (heures calmes, récap) et fuseau de planification du job récap. */
    public static final String DEFAULT_ZONE_ID = "Europe/Paris";
    public static final java.time.ZoneId DEFAULT_ZONE = java.time.ZoneId.of(DEFAULT_ZONE_ID);
    /** Heure du récap quotidien par défaut (minutes depuis minuit, heure du user) : 10:00. */
    public static final int DEFAULT_RECAP_MINUTE = 10 * 60;
    /** Pas de choix de l'heure du récap (minutes) = cadence du job. */
    public static final int RECAP_STEP_MINUTES = 15;
    public static final String RECAP_CRON_PROPERTY = "tradeio.notifications.recap-cron";
    public static final String RECAP_CRON_DEFAULT = "0 */15 * * * *";
    /** Cron du {@code DailyRecapJob} (toutes les 15 min). */
    public static final String RECAP_CRON = "${" + RECAP_CRON_PROPERTY + ":" + RECAP_CRON_DEFAULT + "}";
    /** Fenêtre d'observation de la borne d'exposition atteinte (jours). */
    public static final int BAND_LIMIT_WINDOW_DAYS = 7;
    /** Un retour dans la bande terminé ou annulé automatiquement reste notifié (condition ouverte) pendant ce nombre de jours. */
    public static final int RETURN_END_WINDOW_DAYS = 2;
    /** Messages de RETURN_CANCELLED selon le motif de fin ({@code ReturnRequest#endReason}) ; défaut : bande modifiée. */
    public static final String RETURN_CANCELLED_BAND_CHANGED = "Retour dans la bande annulé : la bande a changé";
    public static final String RETURN_CANCELLED_NO_ELIGIBLE_LINK = "Retour dans la bande annulé : aucun lien éligible (valeur tradable sous le seuil des petits montants), aucun ordre ne peut être passé";
    /** Durée au bout de laquelle un événement ponctuel (switch de régime) est clos (jours). */
    public static final int ONE_SHOT_TTL_DAYS = 7;
    /** Taille de page maximale de la liste. */
    public static final int PAGE_MAX = 100;

    private NotificationDefaults() {
    }
    /** Paliers d'autonomie (jours) de l'alerte cash bas tant que l'admin n'en a pas réglé. */
    public static final int CASH_ALERT_EARLY_DAYS = 30;
    public static final int CASH_ALERT_MID_DAYS = 14;
    public static final int CASH_ALERT_URGENT_DAYS = 7;
    public static final int CASH_ALERT_DAYS_MAX = 365;
    /** Marge de sortie de l'alerte (jours au-dessus du palier), contre le clignotement. */
    public static final int CASH_ALERT_MARGIN_DAYS = 1;
    public static final int CASH_ALERT_REMINDER_DAYS = 7;

}
