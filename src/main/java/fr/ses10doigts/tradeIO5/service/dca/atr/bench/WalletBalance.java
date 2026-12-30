package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;

/**
 * Soldes d'un wallet pour l'exposition globale (lecture seule, hors lien). {@code empty} : réponse sans aucun solde d'actif lié ni
 * de cash USD, à confronter au dernier instantané (réponse suspecte ou wallet réellement vide).
 */
record WalletBalance(Wallet wallet, PortfolioReading reading, boolean empty) {
}
