package fr.ses10doigts.tradeIO5.service.notification.mail;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Seul point d'accès de TradeIO au SMTP. Le relais (Gmail dédié, Brevo, Scaleway…) se change par propriétés ({@code spring.mail.*}) sans toucher au
 * code. {@code spring.mail.host} absent ⇒ pas de {@link JavaMailSender} ⇒ {@link #available()} faux : le canal se désactive proprement.
 * {@code tradeio.mail.redirect-to} (tests) réécrit tout destinataire vers une boîte unique.
 */
@Component
public class MailGateway {

    private final ObjectProvider<JavaMailSender> sender;
    private final String from;
    private final String fromName;
    private final String appUrl;
    private final String redirectTo;

    public MailGateway(ObjectProvider<JavaMailSender> sender,
                       @Value("${tradeio.mail.from:}") String from,
                       @Value("${tradeio.mail.from-name:TradeIO}") String fromName,
                       @Value("${tradeio.mail.app-url:}") String appUrl,
                       @Value("${tradeio.mail.redirect-to:}") String redirectTo) {
        this.sender = sender;
        this.from = from == null ? "" : from.trim();
        this.fromName = fromName == null || fromName.isBlank() ? "TradeIO" : fromName.trim();
        this.appUrl = appUrl == null ? "" : appUrl.trim().replaceAll("/+$", "");
        this.redirectTo = redirectTo == null ? "" : redirectTo.trim();
    }

    /** Relais configuré et expéditeur défini. Ne présume pas que les identifiants soient acceptés (voir le contrôle du Docteur). */
    public boolean available() {
        return !from.isEmpty() && sender.getIfAvailable() != null;
    }

    /** URL publique de l'app (sans « / » final), vide si non configurée : les mails n'ont alors pas de lien. */
    public String appUrl() {
        return appUrl;
    }

    /** Boîte de redirection des tests, si définie. */
    public Optional<String> redirectTo() {
        return redirectTo.isEmpty() ? Optional.empty() : Optional.of(redirectTo);
    }

    /**
     * Envoie un mail (texte + HTML si fourni). {@code unsubscribeUrl} non nul ⇒ en-têtes {@code List-Unsubscribe} (one-click).
     *
     * @throws MailTransportException échec classé ; aucune donnée du mail dans le message
     */
    public void send(String to, String subject, String text, String html, String unsubscribeUrl) {
        JavaMailSender mailSender = sender.getIfAvailable();
        if (mailSender == null) {
            throw new MailTransportException(MailSendErrorReason.UNAVAILABLE, null);
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from, fromName);
            helper.setTo(to);
            helper.setSubject(subject);
            if (html == null) {
                helper.setText(text, false);
            } else {
                helper.setText(text, html);
            }
            if (unsubscribeUrl != null) {
                message.setHeader("List-Unsubscribe", "<" + unsubscribeUrl + ">");
                message.setHeader("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
            }
            mailSender.send(message);
        } catch (MailException e) {
            throw new MailTransportException(classify(e), e);
        } catch (MessagingException | UnsupportedEncodingException | IllegalArgumentException e) {
            throw new MailTransportException(MailSendErrorReason.REJECTED, e);
        }
    }

    /** Connexion + authentification au relais, sans envoyer de mail (contrôle du Docteur). Sans effet si le sender n'est pas un {@link JavaMailSenderImpl}. */
    public void testConnection() {
        JavaMailSender mailSender = sender.getIfAvailable();
        if (mailSender == null) {
            throw new MailTransportException(MailSendErrorReason.UNAVAILABLE, null);
        }
        if (mailSender instanceof JavaMailSenderImpl impl) {
            try {
                impl.testConnection();
            } catch (MessagingException e) {
                throw new MailTransportException(e instanceof AuthenticationFailedException ? MailSendErrorReason.AUTH : MailSendErrorReason.UNAVAILABLE, e);
            }
        }
    }

    static MailSendErrorReason classify(MailException e) {
        if (e instanceof MailAuthenticationException) {
            return MailSendErrorReason.AUTH;
        }
        List<Throwable> causes = new ArrayList<>();
        for (Throwable t = e; t != null && causes.size() < 10; t = t.getCause()) {
            causes.add(t);
        }
        if (e instanceof MailSendException mse) {
            mse.getFailedMessages().values().forEach(causes::add);
        }
        for (Throwable t : causes) {
            if (t instanceof AuthenticationFailedException) {
                return MailSendErrorReason.AUTH;
            }
            if (t instanceof SendFailedException sfe && sfe.getInvalidAddresses() != null && sfe.getInvalidAddresses().length > 0) {
                return MailSendErrorReason.REJECTED;
            }
        }
        return MailSendErrorReason.UNAVAILABLE;
    }
}
