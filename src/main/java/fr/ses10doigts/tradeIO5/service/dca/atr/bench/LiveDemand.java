package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.service.dca.atr.RebuyPlan;

import java.util.function.DoubleUnaryOperator;

/**
 * Ce que le signal d'un preset demande ce jour-là, avant tout plafond réel : achat voulu en USDC, vente voulue exprimée
 * en fonction de la position tradable du lien (fraction x position), et clôture.
 * Calculée une fois par preset (signal partagé), dimensionnée ensuite par lien ({@link LiveSizing}).
 */
public record LiveDemand(double buyAmount, DoubleUnaryOperator sellQtyOfTradable, double close, double baseAmount,
                         boolean fullExit, double buyCashPct, RebuyPlan rebuy) {

    /** Demande ordinaire (sans option de switch). */
    public LiveDemand(double buyAmount, DoubleUnaryOperator sellQtyOfTradable, double close, double baseAmount) {
        this(buyAmount, sellQtyOfTradable, close, baseAmount, false, 0.0, null);
    }

    /**
     * Ordres de switch du signal : {@code exit} = vente de toute la position tradable ; {@code cashPct} &gt; 0 = achat de ce
     * % du cash restant du wallet (le montant d'achat du signal est alors ignoré). Ni puissance ni biais ne s'y appliquent.
     */
    public LiveDemand withSwitch(boolean exit, double cashPct) {
        return new LiveDemand(cashPct > 0 ? 0.0 : buyAmount, sellQtyOfTradable, close, baseAmount, exit, cashPct, null);
    }

    /** Demande dont la vente ne dépend pas de la position tradable (quantité voulue donnée). */
    /** Comme {@link #withSwitch} avec le détail du rachat ; une part demandée nulle ne laisse aucun achat de remplacement. */
    public LiveDemand withRebuy(boolean exit, RebuyPlan plan) {
        if (plan == null) {
            return withSwitch(exit, 0.0);
        }
        return new LiveDemand(0.0, sellQtyOfTradable, close, baseAmount, exit, plan.demandedPct(), plan);
    }

    /** Un rachat au retour Bull est demandé (même ramené à 0 % par le score). */
    public boolean isRebuy() {
        return rebuy != null || buyCashPct > 0;
    }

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
                fullExit, buyCashPct, rebuy);
    }

    /** Quantité à vendre pour une position tradable donnée. */
    public double sellQty(double tradable) {
        return sellQtyOfTradable.applyAsDouble(tradable);
    }
}
