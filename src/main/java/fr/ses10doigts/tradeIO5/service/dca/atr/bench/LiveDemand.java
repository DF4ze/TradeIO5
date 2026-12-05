package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import java.util.function.DoubleUnaryOperator;

/**
 * Ce que le signal d'un preset demande ce jour-là, avant tout plafond réel : achat voulu en USDC, vente voulue exprimée
 * en fonction de la position tradable du lien (fraction x position), et clôture.
 * Calculée une fois par preset (signal partagé), dimensionnée ensuite par lien ({@link LiveSizing}).
 */
public record LiveDemand(double buyAmount, DoubleUnaryOperator sellQtyOfTradable, double close, double baseAmount,
                         boolean fullExit, double buyCashPct) {

    /** Demande ordinaire (sans option de switch). */
    public LiveDemand(double buyAmount, DoubleUnaryOperator sellQtyOfTradable, double close, double baseAmount) {
        this(buyAmount, sellQtyOfTradable, close, baseAmount, false, 0.0);
    }

    /**
     * Ordres de switch du signal : {@code exit} = vente de toute la position tradable ; {@code cashPct} &gt; 0 = achat de ce
     * % du cash restant du wallet (le montant d'achat du signal est alors ignoré). Ni puissance ni biais ne s'y appliquent.
     */
    public LiveDemand withSwitch(boolean exit, double cashPct) {
        return new LiveDemand(cashPct > 0 ? 0.0 : buyAmount, sellQtyOfTradable, close, baseAmount, exit, cashPct);
    }

    /** Demande dont la vente ne dépend pas de la position tradable (quantité voulue donnée). */
    public static LiveDemand fixed(double buyAmount, double sellQty, double close, double baseAmount) {
        return new LiveDemand(buyAmount, tradable -> sellQty, close, baseAmount);
    }

    /**
     * Demande redimensionnée au montant de base propre au lien : l'achat est proportionnel au montant de base, la vente
     * (fraction de la position) n'en dépend pas. {@code linkBaseAmount} nul ou invalide => demande inchangée.
     */
    public LiveDemand withLinkBaseAmount(Double linkBaseAmount) {
        if (linkBaseAmount == null || linkBaseAmount <= 0 || baseAmount <= 0) {
            return this;
        }
        return new LiveDemand(buyAmount * linkBaseAmount / baseAmount, sellQtyOfTradable, close, linkBaseAmount,
                fullExit, buyCashPct);
    }

    /** Quantité à vendre pour une position tradable donnée. */
    public double sellQty(double tradable) {
        return sellQtyOfTradable.applyAsDouble(tradable);
    }
}
