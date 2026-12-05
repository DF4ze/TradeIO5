package fr.ses10doigts.tradeIO5.service.dca.atr;

/**
 * État de la machine du Rainbow ATR entre deux bougies (L2). Immuable ; à persister par (utilisateur, actif)
 * pour l'exécution quotidienne. {@code reserveQty} est une QUANTITÉ (réserve To the moon, posée sur la position
 * de l'utilisateur à l'entrée) ; les NaN signifient « sans objet ».
 *
 * @param lowestSinceArmed   plus bas depuis l'armement achat
 * @param highestSinceArmed  plus haut depuis l'armement vente
 * @param moon               automate To the moon ({@link RainbowMoon})
 * @param switchCooldown     jours sans achat restants après un switch Bull -> Bear
 * @param virtualCash        produit des ventes VIRTUELLES non réinvesti : base du rachat au switch quand aucun wallet n'existe
 */
public record RainbowAtrState(
        boolean buyArmed, boolean sellArmed, boolean buyLocked,
        double lowestSinceArmed, double highestSinceArmed,
        int buyArmedDays, int sellArmedDays, int cooldown,
        double reserveQty, RainbowMoon.State moon, int switchCooldown, double virtualCash
) {

    public RainbowAtrState(boolean buyArmed, boolean sellArmed, boolean buyLocked, double lowestSinceArmed,
                           double highestSinceArmed, int buyArmedDays, int sellArmedDays, int cooldown, double reserveQty,
                           RainbowMoon.State moon) {
        this(buyArmed, sellArmed, buyLocked, lowestSinceArmed, highestSinceArmed, buyArmedDays, sellArmedDays, cooldown,
                reserveQty, moon, 0, 0.0);
    }

    /** État après les ordres du jour : le cash virtuel reçoit le produit des ventes et paie les achats (jamais négatif). */
    public RainbowAtrState settle(double saleProceeds, double buyAmount) {
        return new RainbowAtrState(buyArmed, sellArmed, buyLocked, lowestSinceArmed, highestSinceArmed,
                buyArmedDays, sellArmedDays, cooldown, reserveQty, moon, switchCooldown,
                Math.max(0.0, virtualCash + saleProceeds - buyAmount));
    }

    public static RainbowAtrState initial() {
        return new RainbowAtrState(false, false, false, Double.NaN, Double.NaN, 0, 0, 0, 0.0,
                RainbowMoon.State.INACTIVE);
    }

    public RainbowAtrState withMoon(RainbowMoon.State m) {
        return new RainbowAtrState(buyArmed, sellArmed, buyLocked, lowestSinceArmed, highestSinceArmed,
                buyArmedDays, sellArmedDays, cooldown, reserveQty, m, switchCooldown, virtualCash);
    }
}
