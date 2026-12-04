package fr.ses10doigts.tradeIO5.service.user.email;

/** Issue d'un envoi de lien de vérification. */
public enum LinkSendStatus {
    SENT, SMTP_UNAVAILABLE, APP_URL_MISSING, RATE_LIMITED, FAILED
}
