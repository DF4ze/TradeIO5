package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.service.notification.NotificationDigest;
import fr.ses10doigts.tradeIO5.service.notification.NotificationTexts;

/** Texte Telegram : contenu minimal ({@link NotificationTexts}), jamais le message libre ; le détail se lit dans l'app, via le lien. */
final class TelegramMessageFormatter {

    private static final String RECAP_ICON = "📊";

    private TelegramMessageFormatter() {
    }

    static String text(Notification n, String appUrl) {
        if (n.getType() == NotificationType.DAILY_RECAP) {
            // Récap multi-ligne (sections + puces, cf. DailyRecapService) : aéré, lien détaché en pied de message.
            return RECAP_ICON + " TradeIO — " + NotificationTexts.body(n) + footerLink(appUrl, NotificationTexts.path(n));
        }
        return icon(n.getSeverity()) + " TradeIO — " + NotificationTexts.body(n) + link(appUrl, NotificationTexts.path(n));
    }

    /** Digest au réveil : titre, une ligne par type, récaps, lien vers l'app. */
    static String digest(NotificationDigest digest, String appUrl) {
        StringBuilder text = new StringBuilder(icon(digest.severity())).append(" TradeIO — ").append(digest.title());
        for (NotificationDigest.Section section : digest.sections()) {
            section.lines().forEach(line -> text.append("\n• ").append(line));
            section.recaps().forEach(recap -> text.append("\n\n").append(RECAP_ICON).append(" ").append(recap));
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

    private static String footerLink(String appUrl, String path) {
        return appUrl == null || appUrl.isBlank() ? "" : "\n\n👉 " + appUrl + path;
    }
}
