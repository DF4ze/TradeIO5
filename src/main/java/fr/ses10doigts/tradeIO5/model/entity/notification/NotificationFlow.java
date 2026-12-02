package fr.ses10doigts.tradeIO5.model.entity.notification;

/** Flux d'une notification : événements métier du user (ses propres actifs) ou alarmes SYSTEM du Docteur (admins seulement). */
public enum NotificationFlow {
    USER, ADMIN
}
