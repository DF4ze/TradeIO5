package fr.ses10doigts.tradeIO5.model.entity.notification;

import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;

/** Type de notification : les alertes user ({@link AlertType}) et l'alarme SYSTEM du Docteur (flux admin). */
public enum NotificationType {
    BUY_BLOCKED, DATA_UNAVAILABLE, NOT_TRADABLE, CREDENTIAL_PROBLEM, PLAN_PROBLEM, TRANSIT_STOCK, LINK_SUSPENDED,
    /** Récap quotidien des événements du jour (flux USER, INFO) ; ni alerte ni type coupable : voir {@code DailyRecapService}. */
    DAILY_RECAP,
    /** Alarme SYSTEM du Docteur (WARN / CRIT), flux ADMIN. */
    DOCTOR_ALARM,
    /** Proposition d'accueil d'un nouvel actif à valider (alarme STRATEGY NEW_ASSET_PROPOSAL), flux ADMIN. */
    ASSET_TO_VALIDATE;

    /** Vrai pour les types que le user peut couper ou choisir par canal (les {@link AlertType}) ; faux pour le récap et les types admin. */
    public boolean isAlert() {
        try {
            AlertType.valueOf(name());
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static NotificationType from(AlertType type) {
        return valueOf(type.name());
    }
}
