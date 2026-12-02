package fr.ses10doigts.tradeIO5.model.entity.notification;

/** Canal de remise d'une notification. Lot A : ON_APP seul ; MAIL et TELEGRAM arrivent aux lots C et B. */
public enum DeliveryChannel {
    ON_APP, MAIL, TELEGRAM
}
