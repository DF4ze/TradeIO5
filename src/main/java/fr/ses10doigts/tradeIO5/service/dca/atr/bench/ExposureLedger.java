package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import java.util.HashMap;
import java.util.Map;

/**
 * Exposition <b>globale</b> d'un utilisateur (tous wallets) pour une passe : {@code P} = valeur des actifs liés (quantité x clôture
 * D1), {@code V} = {@code P} + cash USDC, constant pendant la passe (un achat déplace du cash vers les actifs, une vente l'inverse).
 * Chaque action acceptée met à jour {@code P} pour le lien suivant. Le cash disponible reste local à chaque wallet
 * ({@link CashLedger}). {@link #unknown()} : aucune modulation de bande ; {@link #buysBlocked()} : achats bloqués, ventes libres.
 * Non thread-safe.
 */
public final class ExposureLedger {

    private static final ExposureLedger UNKNOWN = new ExposureLedger(0.0, 0.0, false, false);
    private static final ExposureLedger BUYS_BLOCKED = new ExposureLedger(0.0, 0.0, false, true);

    private double assetsValue;
    private final Map<String, Double> byAsset = new HashMap<>();
    private final double totalValue;
    private final boolean known;
    private final boolean buysBlocked;

    private ExposureLedger(double assetsValue, double totalValue, boolean known, boolean buysBlocked) {
        this.assetsValue = assetsValue;
        this.totalValue = totalValue;
        this.known = known;
        this.buysBlocked = buysBlocked;
    }

    public static ExposureLedger unknown() {
        return UNKNOWN;
    }

    /** Valorise la lecture avec les clôtures de la passe ; inconnue si un actif détenu n'a pas de prix ou si {@code V = 0}. */
    /** Exposition globale incalculable (wallet illisible, prix manquant) : achats bloqués, ventes libres. */
    public static ExposureLedger buysBlocked() {
        return BUYS_BLOCKED;
    }

    public boolean isBuyBlocked() {
        return buysBlocked;
    }

    public static ExposureLedger of(PortfolioReading reading, Map<String, Double> closes) {
        double assets = 0.0;
        for (Map.Entry<String, Double> position : reading.positions().entrySet()) {
            if (position.getValue() <= 0.0) {
                continue;
            }
            Double close = closes.get(position.getKey());
            if (close == null || !(close > 0.0)) {
                return UNKNOWN;
            }
            assets += position.getValue() * close;
        }
        double total = assets + reading.cash();
        return total > 0.0 ? new ExposureLedger(assets, total, true, false) : UNKNOWN;
    }

    /** Exposition connue à partir de valeurs déjà calculées (simulation) ; inconnue si {@code totalValue <= 0}. */
    public static ExposureLedger ofValues(double assetsValue, double totalValue) {
        return totalValue > 0.0 ? new ExposureLedger(Math.max(0.0, assetsValue), totalValue, true, false) : UNKNOWN;
    }

    /** Idem avec la valeur détenue par actif (plafonds par actif). */
    public static ExposureLedger ofValues(double assetsValue, double totalValue, Map<String, Double> byAsset) {
        ExposureLedger ledger = ofValues(assetsValue, totalValue);
        if (ledger.known) {
            ledger.byAsset.putAll(byAsset);
        }
        return ledger;
    }

    public double assetValue(String asset) {
        return byAsset.getOrDefault(asset, 0.0);
    }

    public void applyBuy(String asset, double usd) {
        if (known) {
            applyBuy(usd);
            byAsset.merge(asset, usd, Double::sum);
        }
    }

    public void applySell(String asset, double usd) {
        if (known) {
            applySell(usd);
            byAsset.merge(asset, -usd, (held, sold) -> Math.max(0.0, held + sold));
        }
    }

    public boolean isKnown() {
        return known;
    }

    public double assetsValue() {
        return assetsValue;
    }

    public double totalValue() {
        return totalValue;
    }

    /** Exposition en % de la valeur du portefeuille. */
    public double exposurePct() {
        return assetsValue / totalValue * 100.0;
    }

    public void applyBuy(double usd) {
        if (known) {
            assetsValue += usd;
        }
    }

    public void applySell(double usd) {
        if (known) {
            assetsValue = Math.max(0.0, assetsValue - usd);
        }
    }
}
