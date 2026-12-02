package fr.ses10doigts.tradeIO5.model.entity.notification;

/** Rôle d'un bot Telegram : SYSTEM = alarmes du Docteur (flux ADMIN, admins seuls) ; USER = événements du user (flux USER). */
public enum TelegramBotRole {
    SYSTEM, USER;

    /** Bot qui porte un flux de notifications. */
    public static TelegramBotRole of(NotificationFlow flow) {
        return flow == NotificationFlow.ADMIN ? SYSTEM : USER;
    }
}
