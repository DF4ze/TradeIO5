package fr.ses10doigts.tradeIO5.service.notification.mail;

/** Échec d'envoi ou de sonde SMTP, classé par {@link MailSendErrorReason}. Le message ne contient ni identifiant ni contenu du mail. */
public class MailTransportException extends RuntimeException {

    private final MailSendErrorReason reason;

    public MailTransportException(MailSendErrorReason reason, Throwable cause) {
        super(reason.name(), cause);
        this.reason = reason;
    }

    public MailSendErrorReason getReason() {
        return reason;
    }
}
