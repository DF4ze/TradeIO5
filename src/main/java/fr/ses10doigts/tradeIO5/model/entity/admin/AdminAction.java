package fr.ses10doigts.tradeIO5.model.entity.admin;

/** Actions mutantes de l'administration d'exécution tracées au journal {@link AdminActionLog}. */
public enum AdminAction {
    KILL_SWITCH,
    ORDER_VALIDATE,
    /** Envoi d'un ordre RÉEL depuis le testeur d'ordre. */
    ORDER_SEND,
    /** Relecture (lecture seule) d'un ordre du testeur. */
    ORDER_READ,
    ARM_BINDING,
    PLAN,
    RUN,
    RECONCILE,
    CREDENTIAL_STORED,
    CREDENTIAL_ENABLED,
    AUTO_REENGAGE,
    /** Modification des paramètres admin de la modulation Rainbow. */
    MODULATION,
    /** Modification des plafonds de dépense et des seuils Fee Test. */
    LIMITS,
    /** Déclaration ou modification d'un provider (nom, URL, activation). */
    PROVIDER,
    /** Une ligne par lot d'actions groupées de la Console (cible {@code batch:<id>}). */
    BULK,
    /** Acquittement ou mise en sommeil d'une alarme du Docteur (cible {@code alarm:<id>}). */
    DOCTOR,
    /** Modification par un admin d'un preset SYSTEM de l'Espace Expert (cible {@code trend-preset:<id>} / {@code rainbow-preset:<id>}). */
    PRESET,
    /** Accès VPS (tunnel SSH) d'un utilisateur : création, clé, (dés)activation, suppression (cible {@code user:<login>}). */
    SSH_ACCESS,
    /** Adresse e-mail d'un utilisateur : modification, envoi du lien de vérification (cible {@code user:<login>}). */
    USER_EMAIL,
    /** Case à cocher de redirection des e-mails vers la boîte de test (cible {@code mail-redirect}). */
    MAIL_REDIRECT
}
