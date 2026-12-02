package fr.ses10doigts.tradeIO5.service.notification.mail;

/** Cause d'un échec d'envoi SMTP. AUTH et REJECTED sont terminaux (réessayer ne change rien) ; UNAVAILABLE (réseau, 4xx) est retentée. */
public enum MailSendErrorReason {
    /** Identifiants SMTP refusés (mot de passe d'application révoqué ou erroné). */
    AUTH(false),
    /** Message ou destinataire refusé définitivement. */
    REJECTED(false),
    /** Serveur injoignable ou erreur temporaire. */
    UNAVAILABLE(true);

    private final boolean retryable;

    MailSendErrorReason(boolean retryable) {
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
