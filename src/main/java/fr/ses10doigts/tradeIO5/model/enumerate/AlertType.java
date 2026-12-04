package fr.ses10doigts.tradeIO5.model.enumerate;

/** Types d'alertes utilisateur (bannières de l'app et notifications) ; réglables canal par canal ({@code NotificationCatalog}). */
public enum AlertType {
    /** Action du jour bloquée (cash insuffisant, bande atteinte). */
    BUY_BLOCKED,
    /** Soldes ou données illisibles : aucune action. */
    DATA_UNAVAILABLE,
    /** Actif non tradable sur l'exchange sans passer par une monnaie fiat. */
    NOT_TRADABLE,
    /** Clé rejetée ou lecture de solde impossible. */
    CREDENTIAL_PROBLEM,
    /** Dernier plan d'ordres bloqué ou en échec. */
    PLAN_PROBLEM,
    /** Dernier plan d'ordres partiel ou expiré : du réel reste inexécuté. */
    PLAN_INCOMPLETE,
    /** Ordre réel dont l'exchange n'a pas confirmé l'issue. */
    ORDER_UNKNOWN,
    /** Stock intermédiaire en transit (jambe 2 en attente). */
    TRANSIT_STOCK,
    /** Lien suspendu depuis plus que le seuil de persistance (paire retirée, provider déconnecté, liste noire) : alarme STRATEGY passée WARN. */
    LINK_SUSPENDED
}
