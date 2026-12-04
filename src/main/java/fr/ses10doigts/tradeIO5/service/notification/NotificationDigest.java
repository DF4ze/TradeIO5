package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Synthèse des remises différées d'un destinataire sur un canal (digest au réveil). Contenu <b>minimal</b> ({@link NotificationTexts}) : nombre, une
 * ligne par type avec les actifs, récaps quotidiens repris avec leur texte (sans montant par construction).
 *
 * @param severity gravité la plus haute du groupe
 * @param sections une par flux présent, USER d'abord
 */
public record NotificationDigest(int total, NotificationSeverity severity, List<Section> sections) {

    /** Actifs cités par ligne au plus ; au-delà : « +n ». */
    static final int MAX_ASSETS = 5;
    private static final String USER_PATH = "/app?notifications=1";

    /** Lignes d'un flux, récaps éventuels et page de l'app où lire le détail. */
    public record Section(NotificationFlow flow, List<String> lines, List<String> recaps, String path) {
    }

    public static NotificationDigest of(List<Notification> notifications) {
        NotificationSeverity max = NotificationSeverity.INFO;
        for (Notification n : notifications) {
            if (n.getSeverity().rank() > max.rank()) {
                max = n.getSeverity();
            }
        }
        List<Section> sections = new ArrayList<>();
        for (NotificationFlow flow : List.of(NotificationFlow.USER, NotificationFlow.ADMIN)) {
            List<Notification> of = notifications.stream().filter(n -> n.getFlow() == flow).toList();
            if (!of.isEmpty()) {
                sections.add(section(flow, of));
            }
        }
        return new NotificationDigest(notifications.size(), max, sections);
    }

    /** Titre commun (« 3 notifications pendant les heures calmes »). */
    public String title() {
        return total + " notifications pendant les heures calmes";
    }

    private static Section section(NotificationFlow flow, List<Notification> notifications) {
        Map<NotificationType, List<Notification>> byType = new EnumMap<>(NotificationType.class);
        List<String> recaps = new ArrayList<>();
        for (Notification n : notifications) {
            if (n.getType() == NotificationType.DAILY_RECAP) {
                recaps.add(NotificationTexts.body(n));
            } else {
                byType.computeIfAbsent(n.getType(), t -> new ArrayList<>()).add(n);
            }
        }
        List<String> lines = new ArrayList<>();
        byType.forEach((type, list) -> lines.add(NotificationTexts.label(type) + " ×" + list.size() + assets(list)));
        String path = USER_PATH;
        if (flow == NotificationFlow.ADMIN) {
            path = notifications.stream().allMatch(n -> n.getType() == NotificationType.ASSET_TO_VALIDATE) ? "/admin#assets" : "/admin#doctor";
        }
        return new Section(flow, lines, recaps, path);
    }

    private static String assets(List<Notification> notifications) {
        Set<String> symbols = new LinkedHashSet<>();
        for (Notification n : notifications) {
            if (n.getAssetSymbol() != null && !n.getAssetSymbol().isBlank()) {
                symbols.add(NotificationTexts.safe(n.getAssetSymbol()));
            }
        }
        if (symbols.isEmpty()) {
            return "";
        }
        String shown = String.join(", ", symbols.stream().limit(MAX_ASSETS).toList());
        return " (" + shown + (symbols.size() > MAX_ASSETS ? ", +" + (symbols.size() - MAX_ASSETS) : "") + ")";
    }
}
