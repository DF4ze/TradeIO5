package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.service.notification.NotificationTexts;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * Contenu d'un mail de notification : <b>minimal</b> ({@link NotificationTexts} : type, gravité, actif ; jamais le message libre, aucun montant ni
 * solde), le détail se lit dans l'app via le lien. Version texte + HTML (gabarit Thymeleaf {@code templates/mail/notification.html}).
 */
@Component
public class MailMessageBuilder {

    /** Sujet, texte brut et HTML d'un mail. */
    public record Content(String subject, String text, String html) {
    }

    private final SpringTemplateEngine templates;

    public MailMessageBuilder(SpringTemplateEngine templates) {
        this.templates = templates;
    }

    public Content build(Notification n, String appUrl, String unsubscribeUrl) {
        String body = NotificationTexts.body(n);
        boolean critical = n.getSeverity() == NotificationSeverity.ERROR;
        String detailUrl = appUrl == null || appUrl.isBlank() ? null : appUrl + NotificationTexts.path(n);
        String settingsUrl = appUrl == null || appUrl.isBlank() ? null : appUrl + "/app/settings/user";
        String subject = "[TradeIO] " + body;

        StringBuilder text = new StringBuilder("TradeIO — ").append(critical ? "critique : " : n.getSeverity() == NotificationSeverity.INFO ? "" : "avertissement : ").append(body).append("\n");
        if (detailUrl != null) {
            text.append("\nDétail dans l'application : ").append(detailUrl).append("\n");
        }
        text.append("\nCet e-mail ne contient aucun montant ni solde.\n");
        if (unsubscribeUrl != null) {
            text.append("Ne plus recevoir ce type d'e-mail : ").append(unsubscribeUrl).append("\n");
        }
        if (settingsUrl != null) {
            text.append("Réglages des notifications : ").append(settingsUrl).append("\n");
        }

        Context ctx = new Context();
        ctx.setVariable("body", body);
        ctx.setVariable("critical", critical);
        ctx.setVariable("detailUrl", detailUrl);
        ctx.setVariable("unsubscribeUrl", unsubscribeUrl);
        ctx.setVariable("settingsUrl", settingsUrl);
        return new Content(subject, text.toString(), templates.process("mail/notification", ctx));
    }
}
