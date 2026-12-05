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
 * @param walletPeak         plus haute valeur atteinte par le wallet virtuel (cash + actif au cours du jour)
 */
public record RainbowAtrState(
        boolean buyArmed, boolean sellArmed, boolean buyLocked,
        double lowestSinceArmed, double highestSinceArmed,
        int buyArmedDays, int sellArmedDays, int cooldown,
        double reserveQty, RainbowMoon.State moon, int switchCooldown, double virtualCash, double walletPeak
) {

    public RainbowAtrState(boolean buyArmed, boolean sellArmed, boolean buyLocked, double lowestSinceArmed,
                           double highestSinceArmed, int buyArmedDays, int sellArmedDays, int cooldown, double reserveQty,
                           RainbowMoon.State moon) {
        this(buyArmed, sellArmed, buyLocked, lowestSinceArmed, highestSinceArmed, buyArmedDays, sellArmedDays, cooldown,
                reserveQty, moon, 0, 0.0, 0.0);
    }

    /**
     * Cash restant du wallet virtuel, base du rachat au switch : plus haute valeur atteinte par (cash + actif au cours du jour),
     * moins l'actif du jour. Jamais inférieur au cash virtuel.
     */
    public double remainingCash(double position, double price) {
        double asset = position * price;
        return Math.max(walletPeak, virtualCash + asset) - asset;
    }

    /**
     * État après les ordres du jour : le cash virtuel reçoit le produit des ventes et paie les achats (jamais négatif), le plus haut
     * du wallet virtuel est mis à jour au cours du jour.
     *
     * @param position position AVANT les ordres du jour
     */
    public RainbowAtrState settle(double position, double price, double saleProceeds, double buyAmount) {
        double asset = position * price;
        double cash = Math.max(0.0, virtualCash + saleProceeds - buyAmount);
        double peak = Math.max(Math.max(walletPeak, virtualCash + asset), cash + asset - saleProceeds + buyAmount);
        return new RainbowAtrState(buyArmed, sellArmed, buyLocked, lowestSinceArmed, highestSinceArmed,
                buyArmedDays, sellArmedDays, cooldown, reserveQty, moon, switchCooldown, cash, peak);
    }

    public static RainbowAtrState initial() {
        return new RainbowAtrState(false, false, false, Double.NaN, Double.NaN, 0, 0, 0, 0.0,
                RainbowMoon.State.INACTIVE);
    }

    public RainbowAtrState withMoon(RainbowMoon.State m) {
        return new RainbowAtrState(buyArmed, sellArmed, buyLocked, lowestSinceArmed, highestSinceArmed,
                buyArmedDays, sellArmedDays, cooldown, reserveQty, m, switchCooldown, virtualCash, walletPeak);
    }
}
