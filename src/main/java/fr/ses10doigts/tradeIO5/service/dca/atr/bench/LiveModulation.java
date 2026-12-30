package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.service.modulation.ModulationDefaults;
import fr.ses10doigts.tradeIO5.service.modulation.MacroInfluence;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import fr.ses10doigts.tradeIO5.service.modulation.ExposureModulator;
import fr.ses10doigts.tradeIO5.service.modulation.ExposureModulator.Band;
import fr.ses10doigts.tradeIO5.service.modulation.ExposureModulator.Factors;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Modulation des quantités d'un lien par l'utilisateur et l'admin : réglages effectifs de l'utilisateur (bande, puissance,
 * biais), paramètres admin et {@link ExposureLedger} du wallet (null ou inconnu ⇒ pas de modulation de bande, puissance et biais
 * restent appliqués). Chaîne : {@code signal x puissance·(1 ± biais) x facteur de bande}, produit plafonné à
 * {@code modulationProductMax}, puis plafond dur de bande. Ne crée jamais d'action : le Rainbow reste seul à acheter et vendre,
 * ce calcul ne fait que moduler la quantité demandée. Produit le journal JSON de ce que chaque terme a valu.
 */
public final class LiveModulation {

    static final String STATUS_OK = "OK";
    static final String STATUS_UNKNOWN = "UNKNOWN";
    private static final double ROUNDING = 1e6;

    /** Quantités modulées (avant plafonds cash/position) et journal à compléter puis sérialiser. */
    public record Outcome(double buyAmount, double sellQty, Map<String, Object> journal) {
    }

    private final ModulationSettings settings;
    private final RainbowModulationControl limits;
    private final ExposureLedger exposure;

    private final Double macroScore;
    private final boolean macroApplied;
    private final Map<String, LocalDate> macroInputs;

    public LiveModulation(ModulationSettings settings, RainbowModulationControl limits, ExposureLedger exposure) {
        this(settings, limits, exposure, null, false);
    }

    /**
     * @param macroScore   score macro du jour (-1..+1), nul si indisponible (aucun effet)
     * @param macroApplied faux = observation : les facteurs sont journalisés mais n'agissent pas
     */
    public LiveModulation(ModulationSettings settings, RainbowModulationControl limits, ExposureLedger exposure,
                          Double macroScore, boolean macroApplied) {
        this(settings, limits, exposure, macroScore, macroApplied, Map.of());
    }

    /** @param macroInputs date de cotation de chaque indicateur macro utilisable (journal) */
    public LiveModulation(ModulationSettings settings, RainbowModulationControl limits, ExposureLedger exposure,
                          Double macroScore, boolean macroApplied, Map<String, LocalDate> macroInputs) {
        this.macroInputs = macroInputs;
        this.macroScore = macroScore;
        this.macroApplied = macroApplied;
        this.settings = settings;
        this.limits = limits;
        this.exposure = exposure;
    }

    /** Marge de régulation effective : celle choisie par l'utilisateur, sinon le défaut admin (partagée avec le retour dans la bande). */
    public static double marginPct(ModulationSettings settings, RainbowModulationControl limits) {
        return settings.regulationMarginPct() != null ? settings.regulationMarginPct() : limits.getRegulationMarginPct().doubleValue();
    }

    public ExposureLedger exposure() {
        return exposure;
    }

    /** Frein : achat borné au cash restant du wallet / N ({@code cashBrakeDivisor}, 0 = coupé). Sans cash : inchangé. */
    public double brakeBuy(double amountUsd, double walletCashLeft) {
        double divisor = limits.effectiveCashBrakeDivisor();
        return divisor > 0.0 && walletCashLeft > 0.0 ? Math.min(amountUsd, walletCashLeft / divisor) : amountUsd;
    }

    /** Achat borné à la place restante sous le plafond de l'actif (% de l'expo max x total global) ; sans plafond : inchangé. */
    public double capBuyToAsset(String asset, double amountUsd) {
        Double pct = settings.assetCaps().get(asset);
        if (pct == null || exposure == null || !exposure.isKnown()) {
            return amountUsd;
        }
        double cap = pct / ModulationDefaults.PERCENT * settings.exposureMax() / ModulationDefaults.PERCENT * exposure.totalValue();
        return Math.max(0.0, Math.min(amountUsd, cap - exposure.assetValue(asset)));
    }

    /** Achat borné par le seul plafond dur de la bande d'exposition (exposition inconnue : montant inchangé). */
    public double capBuyToBand(double amountUsd) {
        if (exposure != null && exposure.isBuyBlocked()) {
            return 0.0;
        }
        if (exposure == null || !exposure.isKnown()) {
            return amountUsd;
        }
        double marginPct = marginPct(settings, limits);
        Band band = new Band(settings.exposureMin(), settings.exposureMax(), marginPct, limits.getSellBoostMax().doubleValue());
        return Math.max(0.0, Math.min(amountUsd, ExposureModulator.buyCapUsd(exposure.assetsValue(), exposure.totalValue(), band)));
    }

    public Outcome modulate(double signalBuyUsd, double signalSellQty, double close) {
        boolean known = exposure != null && exposure.isKnown();
        // marge choisie par l'utilisateur, sinon défaut admin
        double marginPct = marginPct(settings, limits);
        Band band = new Band(settings.exposureMin(), settings.exposureMax(), marginPct,
                limits.getSellBoostMax().doubleValue());
        Factors factors = known ? ExposureModulator.factors(exposure.exposurePct(), band) : new Factors(1.0, 1.0, 0.0, 0.0);
        MacroInfluence.Factors macro = settings.macro().factors(macroScore);
        boolean applyMacro = macroApplied && macroScore != null;
        double sideBuy = settings.power() * (1.0 + settings.bias()) * (applyMacro ? macro.buyFactor() : 1.0);
        double sideSell = settings.power() * (1.0 - settings.bias()) * (applyMacro ? macro.sellFactor() : 1.0);
        double productMax = limits.getModulationProductMax().doubleValue();
        double productBuy = Math.min(sideBuy * factors.buyFactor(), productMax);
        double productSell = Math.min(sideSell * factors.sellFactor(), productMax);
        double buy = signalBuyUsd * productBuy;
        double sell = signalSellQty * productSell;
        boolean hardCap = false;
        if (exposure != null && exposure.isBuyBlocked()) {
            buy = 0.0;
        }
        if (known) {
            double buyCap = ExposureModulator.buyCapUsd(exposure.assetsValue(), exposure.totalValue(), band);
            double sellCap = ExposureModulator.sellCapUsd(exposure.assetsValue(), exposure.totalValue(), band) / close;
            hardCap = buy > buyCap || sell > sellCap;
            buy = Math.min(buy, buyCap);
            sell = Math.min(sell, sellCap);
        }
        Map<String, Object> journal = new LinkedHashMap<>();
        journal.put("signalBuyUsd", round(signalBuyUsd));
        journal.put("signalSellQty", round(signalSellQty));
        journal.put("power", round(settings.power()));
        journal.put("bias", round(settings.bias()));
        if (settings.macro().active()) {
            journal.put("macroMode", settings.macro().mode().name());
            journal.put("macroIntensity", round(settings.macro().intensity()));
            if (macroScore != null) {
                journal.put("macroScore", round(macroScore));
            }
            if (!macroInputs.isEmpty()) {
                Map<String, String> dates = new LinkedHashMap<>();
                macroInputs.forEach((code, day) -> dates.put(code, day.toString()));
                journal.put("macroInputs", dates);
            }
            journal.put("macroBuy", round(macro.buyFactor()));
            journal.put("macroSell", round(macro.sellFactor()));
            journal.put("macroApplied", applyMacro);
        }
        journal.put("sideBuy", round(sideBuy));
        journal.put("sideSell", round(sideSell));
        journal.put("bandMin", round(settings.exposureMin()));
        journal.put("bandMax", round(settings.exposureMax()));
        journal.put("exposureStatus", known ? STATUS_OK : STATUS_UNKNOWN);
        if (known) {
            journal.put("exposureBefore", round(exposure.exposurePct()));
        }
        journal.put("lHigh", round(factors.highL()));
        journal.put("lLow", round(factors.lowL()));
        journal.put("bandBuy", round(factors.buyFactor()));
        journal.put("bandSell", round(factors.sellFactor()));
        journal.put("productBuy", round(productBuy));
        journal.put("productSell", round(productSell));
        journal.put("productCapped", sideBuy * factors.buyFactor() > productMax || sideSell * factors.sellFactor() > productMax);
        journal.put("hardCap", hardCap);
        journal.put("marginPct", round(band.marginPct()));
        journal.put("sellBoostMax", round(band.boost()));
        journal.put("productMax", round(productMax));
        journal.put("modulatedBuyUsd", round(buy));
        journal.put("modulatedSellQty", round(sell));
        return new Outcome(buy, sell, journal);
    }

    private static double round(double value) {
        return Math.round(value * ROUNDING) / ROUNDING;
    }
}
