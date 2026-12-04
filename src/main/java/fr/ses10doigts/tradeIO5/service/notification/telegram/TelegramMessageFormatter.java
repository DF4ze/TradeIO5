package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.service.notification.NotificationDigest;
import fr.ses10doigts.tradeIO5.service.notification.NotificationTexts;

/** Texte Telegram : contenu minimal ({@link NotificationTexts}), jamais le message libre ; le détail se lit dans l'app, via le lien. */
final class TelegramMessageFormatter {

    private TelegramMessageFormatter() {
    }

    static String text(Notification n, String appUrl) {
        return icon(n.getSeverity()) + " TradeIO — " + NotificationTexts.body(n) + link(appUrl, NotificationTexts.path(n));
    }

    /** Digest au réveil : titre, une ligne par type, récaps, lien vers l'app. */
    static String digest(NotificationDigest digest, String appUrl) {
        StringBuilder text = new StringBuilder(icon(digest.severity())).append(" TradeIO — ").append(digest.title());
        for (NotificationDigest.Section section : digest.sections()) {
            section.lines().forEach(line -> text.append("\n• ").append(line));
            section.recaps().forEach(recap -> text.append("\n📋 ").append(recap));
            text.append(link(appUrl, section.path()));
        }
        return text.toString();
    }

    private static String icon(NotificationSeverity severity) {
        return severity == NotificationSeverity.ERROR ? "🔴" : severity == NotificationSeverity.INFO ? "📋" : "🟠";
    }

    private static String link(String appUrl, String path) {
        return appUrl == null || appUrl.isBlank() ? "" : "\n" + appUrl + path;
    }
}
