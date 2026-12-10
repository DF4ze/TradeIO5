package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.service.notification.NotificationDigest;
import fr.ses10doigts.tradeIO5.service.notification.NotificationTexts;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.util.List;

/**
 * Contenu d'un mail de notification : <b>minimal</b> ({@link NotificationTexts} : type, gravité, actif ; jamais le message libre, aucun montant ni
 * solde), le détail se lit dans l'app via le lien. Version texte + HTML (gabarit Thymeleaf {@code templates/mail/notification.html}).
 */
@Component
public class MailMessageBuilder {

    /** Sujet, texte brut et HTML d'un mail. */
    public record Content(String subject, String text, String html) {
    }

    /** Lien de désinscription d'un type présent dans un digest. */
    public record UnsubscribeLink(String label, String url) {
    }

    /** Bloc d'un digest : un flux, ses lignes par type, ses récaps, sa page de l'app ({@code null} sans URL d'app). */
    public record DigestBlock(boolean admin, List<String> lines, List<String> recaps, String url) {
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
        String subject = "[TradeIO] " + body.lines().findFirst().orElse(""); // récap multi-ligne : titre seul en sujet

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

    /** Digest au réveil des heures calmes : même contenu minimal, un lien de désinscription par type. */
    public Content buildDigest(NotificationDigest digest, String appUrl, List<UnsubscribeLink> unsubscribeLinks) {
        boolean app = appUrl != null && !appUrl.isBlank();
        String settingsUrl = app ? appUrl + "/app/settings/user" : null;
        List<DigestBlock> blocks = digest.sections().stream()
                .map(s -> new DigestBlock(s.flow() == NotificationFlow.ADMIN, s.lines(), s.recaps(), app ? appUrl + s.path() : null)).toList();

        StringBuilder text = new StringBuilder("TradeIO — ").append(digest.title()).append("\n");
        for (DigestBlock block : blocks) {
            if (block.admin()) {
                text.append("\nAdministration");
            }
            block.lines().forEach(line -> text.append("\n- ").append(line));
            block.recaps().forEach(recap -> text.append("\n").append(recap));
            if (block.url() != null) {
                text.append("\nDétail dans l'application : ").append(block.url());
            }
            text.append("\n");
        }
        text.append("\nCet e-mail ne contient aucun montant ni solde.\n");
        unsubscribeLinks.forEach(l -> text.append("Ne plus recevoir « ").append(l.label()).append(" » : ").append(l.url()).append("\n"));
        if (settingsUrl != null) {
            text.append("Réglages des notifications : ").append(settingsUrl).append("\n");
        }

        Context ctx = new Context();
        ctx.setVariable("title", digest.title());
        ctx.setVariable("blocks", blocks);
        ctx.setVariable("unsubscribeLinks", unsubscribeLinks);
        ctx.setVariable("settingsUrl", settingsUrl);
        return new Content("[TradeIO] " + digest.title(), text.toString(), templates.process("mail/digest", ctx));
    }
}
