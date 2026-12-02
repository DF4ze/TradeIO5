package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;

/** Canal de remise différée (Telegram, plus tard Mail) : appelé à la création d'une notification, pour créer la remise PENDING si le destinataire est éligible. */
public interface NotificationChannelEnqueuer {

    void enqueue(Notification notification);
}
