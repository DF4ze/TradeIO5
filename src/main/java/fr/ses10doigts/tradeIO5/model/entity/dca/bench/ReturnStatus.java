package fr.ses10doigts.tradeIO5.model.entity.dca.bench;

/** Statut d'une demande de retour : une seule {@code ACTIVE} par (utilisateur, wallet) ; {@code DONE} = exposition revenue dans la bande. */
public enum ReturnStatus {
    ACTIVE,
    DONE,
    CANCELLED
}
