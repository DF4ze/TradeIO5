package fr.ses10doigts.tradeIO5.model.entity.notification;

import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;

/** Type de notification : les alertes user ({@link AlertType}), les événements sans bannière, le récap et les alarmes du flux admin. */
public enum NotificationType {
    BUY_BLOCKED, DATA_UNAVAILABLE, NOT_TRADABLE, CREDENTIAL_PROBLEM, PLAN_PROBLEM, PLAN_INCOMPLETE, ORDER_UNKNOWN, TRANSIT_STOCK, LINK_SUSPENDED,
    /** Événements sans bannière ({@code UserEventDetector}). */
    REGIME_SWITCH, BAND_LIMIT, ORDER_CLAMPED,
    /** Achat reporté (carry) sous le minimum du provider ; condition qui dure jusqu'à l'achat ({@code UserEventDetector}). */
    CARRY,
    /** Retour dans la bande terminé (exposition revenue dans la bande) ; annulé automatiquement (bande modifiée) ; signal du jour opposé à un retour appliqué. */
    RETURN_DONE, RETURN_CANCELLED, RETURN_SIGNAL_OPPOSITE,
    /** Autonomie de cash sous le seuil du user, tous wallets regroupés ; évalué une fois par jour ({@code CashAlertService}). */
    CASH_LOW,
    /** Récap quotidien des événements du jour (flux USER, INFO) ; ni alerte ni type coupable : voir {@code DailyRecapService}. */
    DAILY_RECAP,
    /** Alarme SYSTEM du Docteur (WARN / CRIT), flux ADMIN. */
    DOCTOR_ALARM,
    /** Proposition d'accueil d'un nouvel actif à valider (alarme STRATEGY NEW_ASSET_PROPOSAL), flux ADMIN. */
    ASSET_TO_VALIDATE;

    public static NotificationType from(AlertType type) {
        return valueOf(type.name());
    }
}
