package fr.ses10doigts.tradeIO5.model.entity.doctor;

/**
 * Nature d'une alarme du Docteur. {@link #SYSTEM} : l'application ne fait pas ce qu'elle doit (infra, code, provider, état moteur,
 * issue d'ordre inconnue) ; se corrige par une intervention technique. {@link #STRATEGY} : l'application fait ce qu'elle doit mais le
 * résultat diffère de ce que veut la stratégie (solde, plafond, simulation, lien suspendu, actif à valider) ; se corrige par une décision,
 * un réglage ou du capital. Dans le doute : SYSTEM. Posée par l'émetteur (un contrôle = une catégorie), jamais déduite du message.
 */
public enum AlarmCategory {
    SYSTEM, STRATEGY
}
