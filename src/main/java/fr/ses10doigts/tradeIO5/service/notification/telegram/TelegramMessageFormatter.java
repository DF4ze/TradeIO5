package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;

/**
 * Texte Telegram : <b>contenu minimal</b>, construit à partir du type, de la gravité et de l'actif seulement. Jamais le {@code message} de la
 * notification (il peut citer des montants, soldes ou identifiants) : le détail se lit dans l'app, via le lien.
 */
final class TelegramMessageFormatter {

    private TelegramMessageFormatter() {
    }

    static String text(Notification n, String appUrl) {
        String icon = n.getSeverity() == NotificationSeverity.ERROR ? "🔴" : "🟠";
        String asset = n.getAssetSymbol() == null || n.getAssetSymbol().isBlank() ? "" : " (" + safe(n.getAssetSymbol()) + ")";
        String body;
        String path;
        if (n.getFlow() == NotificationFlow.ADMIN) {
            path = switch (n.getType()) {
                case ASSET_TO_VALIDATE -> "/admin#assets";
                default -> "/admin#doctor";
            };
            body = switch (n.getType()) {
                case ASSET_TO_VALIDATE -> "nouvel actif à valider" + asset;
                default -> "alarme SYSTEM " + (n.getSeverity() == NotificationSeverity.ERROR ? "CRIT" : "WARN") + " : " + checkId(n.getDedupKey());
            };
        } else {
            path = "/app";
            body = label(n) + asset;
        }
        String link = appUrl == null || appUrl.isBlank() ? "" : "\n" + appUrl + path;
        return icon + " TradeIO — " + body + link;
    }

    private static String label(Notification n) {
        return switch (n.getType()) {
            case BUY_BLOCKED -> "achat du jour bloqué";
            case DATA_UNAVAILABLE -> "données indisponibles";
            case NOT_TRADABLE -> "actif non tradable";
            case CREDENTIAL_PROBLEM -> "problème de clé d'exchange";
            case PLAN_PROBLEM -> "plan d'ordres en difficulté";
            case TRANSIT_STOCK -> "stock en transit";
            case DOCTOR_ALARM -> "alarme système";
            case ASSET_TO_VALIDATE -> "nouvel actif à valider";
        };
    }

    /** Identifiant du contrôle d'une clé {@code ALARM:<checkId>:<sujet>} (le sujet peut citer des lien / user : il reste dans l'app). */
    static String checkId(String dedupKey) {
        String key = dedupKey == null ? "" : dedupKey.startsWith("ALARM:") ? dedupKey.substring(6) : dedupKey;
        int colon = key.indexOf(':');
        return safe(colon < 0 ? key : key.substring(0, colon));
    }

    private static String safe(String value) {
        return value.replaceAll("[^A-Za-z0-9_\\-]", "");
    }
}
