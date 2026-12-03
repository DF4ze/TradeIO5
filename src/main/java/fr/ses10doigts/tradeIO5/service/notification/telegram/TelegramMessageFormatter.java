package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.service.notification.NotificationTexts;

/** Texte Telegram : contenu minimal ({@link NotificationTexts}), jamais le message libre ; le détail se lit dans l'app, via le lien. */
final class TelegramMessageFormatter {

    private TelegramMessageFormatter() {
    }

    static String text(Notification n, String appUrl) {
        String icon = n.getSeverity() == NotificationSeverity.ERROR ? "🔴" : n.getSeverity() == NotificationSeverity.INFO ? "📋" : "🟠";
        String link = appUrl == null || appUrl.isBlank() ? "" : "\n" + appUrl + NotificationTexts.path(n);
        return icon + " TradeIO — " + NotificationTexts.body(n) + link;
    }
}
