package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationDelivery;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Regroupement des remises différées dues d'un canal : un groupe = un message (digest). */
public final class DeferredGroups {

    private DeferredGroups() {
    }

    /** Identifiants des remises par destination, au plus {@link DeliveryRetryPolicy#BATCH} groupes, les plus anciens d'abord ; groupes complets. */
    public static List<List<Long>> of(List<NotificationDelivery> due, Function<Notification, String> destination) {
        Map<String, List<Long>> groups = new LinkedHashMap<>();
        for (NotificationDelivery d : due) {
            groups.computeIfAbsent(destination.apply(d.getNotification()), k -> new ArrayList<>()).add(d.getId());
        }
        return groups.values().stream().limit(DeliveryRetryPolicy.BATCH).toList();
    }
}
