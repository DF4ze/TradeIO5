package fr.ses10doigts.tradeIO5.service.execution.run;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;

/**
 * Motif pour lequel l'exécuteur n'envoie pas (ou plus) d'ordre. {@code permanent} : le plan ne pourra jamais passer tel
 * quel (plafond, non tradable) => statut {@code BLOCKED} ; sinon le plan reste {@code PLANNED} (ré-exécutable tant qu'il n'est pas expiré).
 * {@code category} : nature de l'alarme du Docteur que ce motif justifie ({@link AlarmCategory#SYSTEM} : l'appli ne fait pas ce qu'elle doit ;
 * {@link AlarmCategory#STRATEGY} : elle le fait, la stratégie / le capital / les plafonds empêchent l'ordre). Obligatoire : un nouveau motif ne compile pas sans.
 */
public enum ExecutionBlockReason {
    MODE_NOT_LIVE(false, AlarmCategory.SYSTEM),
    /** Testeur d'ordre : {@code tradeio.execution.live-unlocked} non posé. */
    LIVE_LOCKED(false, AlarmCategory.SYSTEM),
    /** Testeur d'ordre : {@code TRADEIO_MASTER_KEY} absente (aucune clé Trade lisible). */
    MASTER_KEY_MISSING(false, AlarmCategory.SYSTEM),
    PORT_UNAVAILABLE(false, AlarmCategory.SYSTEM),
    KILL_SWITCH(false, AlarmCategory.SYSTEM),
    PLAN_EXPIRED(false, AlarmCategory.STRATEGY),
    PLAN_NOT_EXECUTABLE(false, AlarmCategory.SYSTEM),
    NO_BINDING(false, AlarmCategory.SYSTEM),
    BINDING_DISABLED(false, AlarmCategory.STRATEGY),
    NOT_TRADABLE(true, AlarmCategory.STRATEGY),
    /** Lien suspendu (paire / route retirée, provider déconnecté ou clé supprimée, actif en liste noire) : aucun ordre réel, le lien reste visible. */
    LINK_SUSPENDED(false, AlarmCategory.STRATEGY),
    /** Actif sans ligne de taux validée : simulation seule, aucun ordre réel avant validation. */
    PENDING_VALIDATION(false, AlarmCategory.STRATEGY),
    CREDENTIAL_INVALID(false, AlarmCategory.SYSTEM),
    FIRST_LIVE_NOT_VALIDATED(false, AlarmCategory.STRATEGY),
    NO_BASE_AMOUNT(false, AlarmCategory.STRATEGY),
    /** Achat DCA au-dessus du plafond calculé depuis la configuration jouée : anomalie. */
    CAP_COMPUTED(true, AlarmCategory.SYSTEM),
    CAP_ORDER(true, AlarmCategory.STRATEGY),
    CAP_DAY(true, AlarmCategory.STRATEGY),
    CAP_ABSOLUTE_ORDER(true, AlarmCategory.STRATEGY),
    /** Retour dans la bande : plafond journalier de retour atteint. */
    CAP_ABSOLUTE_DAY(true, AlarmCategory.STRATEGY);

    /** Suffixe des motifs « ordre limité au plafond » (<code>CAP_ORDER_CLAMPED</code>, <code>CAP_ABSOLUTE_ORDER_CLAMPED</code>) : pas un blocage. */
    public static final String CLAMPED_SUFFIX = "_CLAMPED";

    private final boolean permanent;
    private final AlarmCategory category;

    ExecutionBlockReason(boolean permanent, AlarmCategory category) {
        this.permanent = permanent;
        this.category = category;
    }

    public boolean permanent() {
        return permanent;
    }

    public AlarmCategory category() {
        return category;
    }

    /**
     * Catégorie d'alarme d'un motif texte (un plan en porte parfois plusieurs, ex. {@code ETH@1:CAP_ORDER_CLAMPED}) : STRATEGY seulement si
     * le texte cite au moins un motif STRATEGY et aucun motif SYSTEM ; sinon (vide, inconnu, mixte) SYSTEM — dans le doute, SYSTEM.
     */
    public static AlarmCategory categoryOf(String reason) {
        if (reason == null || reason.isBlank()) {
            return AlarmCategory.SYSTEM;
        }
        boolean strategy = false;
        for (ExecutionBlockReason r : values()) {
            if (reason.contains(r.name())) {
                if (r.category == AlarmCategory.SYSTEM) {
                    return AlarmCategory.SYSTEM;
                }
                strategy = true;
            }
        }
        return strategy ? AlarmCategory.STRATEGY : AlarmCategory.SYSTEM;
    }
}
