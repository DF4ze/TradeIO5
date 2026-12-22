package fr.ses10doigts.tradeIO5.service.dca.atr;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fr.ses10doigts.tradeIO5.service.dca.ReentryMode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Paramètres "bornes + mécanisme" du Rainbow DCA ATR (pine {@code tools/pine/rainbow_dca_v4_atr_moon.pine},
 * source de vérité) : ce sont ceux qui peuvent changer selon le régime de Trend (cf.
 * {@link RainbowAtrEngine}, {@code tunings[régime]}). Les paramètres ATH/To the moon/multiplicateurs de
 * zone sont globaux, cf. {@link RainbowAtrGlobals}.
 *
 * @param smaPeriod                  période SMA centrale des bornes
 * @param atrPeriod                  période ATR (RMA de Pine)
 * @param atrMultDown2               borne EXTREME_BAS = SMA - ATR*mult
 * @param atrMultDown1               borne basse zone X2/X1
 * @param atrMultUp1                 borne haute X1/X0_5
 * @param atrMultUp2                 borne haute X0_5/NO_BUY
 * @param atrMultUp3                 borne EXTREME_HAUT
 * @param buyReentryMode             sortie de l'armement achat
 * @param sellReentryMode            sortie de l'armement vente
 * @param trailingStopBuyPct         rebond % depuis le plus bas (TRAILING_STOP achat)
 * @param trailingStopSellPct        repli % depuis le plus haut (TRAILING_STOP vente)
 * @param cooldownDays               cooldown posé après une vente
 * @param fixedDelayDays             délai FIXED_DELAY (partagé achat/vente)
 * @param sellFraction               fraction de la position vendue
 * @param allowSellDuringCooldown    autorise l'armement de vente pendant le cooldown (jamais l'achat)
 * @param cooldownAfterSellOn        si false, aucun cooldown posé après une vente (ni stop moon)
 * @param blockBuyAfterSellUntilDown2 après une vente, bloque les achats jusqu'à un nouveau franchissement sous DOWN2
 * @param sellAllOnBearSwitch        jeu Down : au switch Bull -> Bear, vend tout le bag (réserve moon comprise)
 * @param bearSwitchCooldownDays     jeu Down : jours sans achat après le switch Bull -> Bear (annulés par un switch inverse)
 * @param bullSwitchRebuyCashPct     jeu Up : au switch Bear -> Bull, achat de ce % du cash disponible (0 = désactivé)
 */
public record RainbowAtrTuning(
        int smaPeriod, int atrPeriod,
        double atrMultDown2, double atrMultDown1, double atrMultUp1, double atrMultUp2, double atrMultUp3,
        ReentryMode buyReentryMode, ReentryMode sellReentryMode,
        double trailingStopBuyPct, double trailingStopSellPct,
        int cooldownDays, int fixedDelayDays, double sellFraction,
        boolean allowSellDuringCooldown, boolean cooldownAfterSellOn, boolean blockBuyAfterSellUntilDown2,
        boolean sellAllOnBearSwitch, int bearSwitchCooldownDays, double bullSwitchRebuyCashPct,
        boolean bullSwitchRebuyModulated, double bullSwitchRebuyVariationPct
) {

    /** Sans modulation du rachat au switch (rachat fixe). */
    public RainbowAtrTuning(int smaPeriod, int atrPeriod, double atrMultDown2, double atrMultDown1, double atrMultUp1,
                            double atrMultUp2, double atrMultUp3, ReentryMode buyReentryMode, ReentryMode sellReentryMode,
                            double trailingStopBuyPct, double trailingStopSellPct, int cooldownDays, int fixedDelayDays,
                            double sellFraction, boolean allowSellDuringCooldown, boolean cooldownAfterSellOn,
                            boolean blockBuyAfterSellUntilDown2, boolean sellAllOnBearSwitch, int bearSwitchCooldownDays,
                            double bullSwitchRebuyCashPct) {
        this(smaPeriod, atrPeriod, atrMultDown2, atrMultDown1, atrMultUp1, atrMultUp2, atrMultUp3, buyReentryMode,
                sellReentryMode, trailingStopBuyPct, trailingStopSellPct, cooldownDays, fixedDelayDays, sellFraction,
                allowSellDuringCooldown, cooldownAfterSellOn, blockBuyAfterSellUntilDown2, sellAllOnBearSwitch,
                bearSwitchCooldownDays, bullSwitchRebuyCashPct, false, 0.0);
    }

    /** Sans options de switch (comportement du pine). */
    public RainbowAtrTuning(int smaPeriod, int atrPeriod, double atrMultDown2, double atrMultDown1, double atrMultUp1,
                            double atrMultUp2, double atrMultUp3, ReentryMode buyReentryMode, ReentryMode sellReentryMode,
                            double trailingStopBuyPct, double trailingStopSellPct, int cooldownDays, int fixedDelayDays,
                            double sellFraction, boolean allowSellDuringCooldown, boolean cooldownAfterSellOn,
                            boolean blockBuyAfterSellUntilDown2) {
        this(smaPeriod, atrPeriod, atrMultDown2, atrMultDown1, atrMultUp1, atrMultUp2, atrMultUp3, buyReentryMode,
                sellReentryMode, trailingStopBuyPct, trailingStopSellPct, cooldownDays, fixedDelayDays, sellFraction,
                allowSellDuringCooldown, cooldownAfterSellOn, blockBuyAfterSellUntilDown2, false, 0, 0.0);
    }

    /**
     * Forme canonique du hash de config : options de switch toutes désactivées ⇒ chaîne identique à celle d'avant leur
     * ajout (les états moteur persistés restent valides).
     */
    public String hashForm() {
        return toString()
                .replaceAll(", bullSwitchRebuyModulated=false, bullSwitchRebuyVariationPct=[0-9.E]+", "")
                .replace(", sellAllOnBearSwitch=false, bearSwitchCooldownDays=0, bullSwitchRebuyCashPct=0.0", "");
    }

    /** Valeurs par défaut du mode CUSTOM du pine. */
    public static RainbowAtrTuning pineCustomDefault() {
        return new RainbowAtrTuning(36, 14, 2.0, 1.0, 0.0, 0.0, 2.5,
                ReentryMode.TRAILING_STOP, ReentryMode.TRAILING_STOP, 3.0, 5.0,
                10, 15, 0.20, false, true, true);
    }

    /** Preset "finalCandidate" du pine (ancien preset pine par régime, conservé comme référence du bench). */
    public static RainbowAtrTuning pineFinalCandidate() {
        return new RainbowAtrTuning(20, 14, 4.0, 2.0, 1.0, 2.0, 4.0,
                ReentryMode.FIXED_DELAY, ReentryMode.FIXED_DELAY, 3.0, 3.0,
                7, 15, 0.10, false, true, true);
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    /** Copie modifiable, pour dériver des variantes par nom de paramètre (bench). */
    public static final class Builder {
        private int smaPeriod, atrPeriod, cooldownDays, fixedDelayDays;
        private double down2, down1, up1, up2, up3, trailBuy, trailSell, sellFraction;
        private ReentryMode buyMode, sellMode;
        private boolean allowSell, cooldownOn, block, sellAll;
        private int switchCooldown;
        private double rebuyPct, rebuyVariation;
        private boolean rebuyModulated;

        private Builder(RainbowAtrTuning t) {
            smaPeriod = t.smaPeriod; atrPeriod = t.atrPeriod;
            down2 = t.atrMultDown2; down1 = t.atrMultDown1; up1 = t.atrMultUp1; up2 = t.atrMultUp2; up3 = t.atrMultUp3;
            buyMode = t.buyReentryMode; sellMode = t.sellReentryMode;
            trailBuy = t.trailingStopBuyPct; trailSell = t.trailingStopSellPct;
            cooldownDays = t.cooldownDays; fixedDelayDays = t.fixedDelayDays; sellFraction = t.sellFraction;
            allowSell = t.allowSellDuringCooldown; cooldownOn = t.cooldownAfterSellOn; block = t.blockBuyAfterSellUntilDown2;
            sellAll = t.sellAllOnBearSwitch; switchCooldown = t.bearSwitchCooldownDays; rebuyPct = t.bullSwitchRebuyCashPct;
            rebuyModulated = t.bullSwitchRebuyModulated; rebuyVariation = t.bullSwitchRebuyVariationPct;
        }

        public Builder set(String name, Object v) {
            switch (name) {
                case "smaPeriod" -> smaPeriod = (Integer) v;
                case "atrPeriod" -> atrPeriod = (Integer) v;
                case "atrMultDown2" -> down2 = (Double) v;
                case "atrMultDown1" -> down1 = (Double) v;
                case "atrMultUp1" -> up1 = (Double) v;
                case "atrMultUp2" -> up2 = (Double) v;
                case "atrMultUp3" -> up3 = (Double) v;
                case "buyReentryMode" -> buyMode = (ReentryMode) v;
                case "sellReentryMode" -> sellMode = (ReentryMode) v;
                case "trailingStopBuyPct" -> trailBuy = (Double) v;
                case "trailingStopSellPct" -> trailSell = (Double) v;
                case "cooldownDays" -> cooldownDays = (Integer) v;
                case "fixedDelayDays" -> fixedDelayDays = (Integer) v;
                case "sellFraction" -> sellFraction = (Double) v;
                case "allowSellDuringCooldown" -> allowSell = (Boolean) v;
                case "cooldownAfterSellOn" -> cooldownOn = (Boolean) v;
                case "blockBuyAfterSellUntilDown2" -> block = (Boolean) v;
                case "sellAllOnBearSwitch" -> sellAll = (Boolean) v;
                case "bearSwitchCooldownDays" -> switchCooldown = (Integer) v;
                case "bullSwitchRebuyCashPct" -> rebuyPct = (Double) v;
                case "bullSwitchRebuyModulated" -> rebuyModulated = (Boolean) v;
                case "bullSwitchRebuyVariationPct" -> rebuyVariation = (Double) v;
                default -> throw new IllegalArgumentException("Paramètre inconnu : " + name);
            }
            return this;
        }

        public RainbowAtrTuning build() {
            return new RainbowAtrTuning(smaPeriod, atrPeriod, down2, down1, up1, up2, up3, buyMode, sellMode,
                    trailBuy, trailSell, cooldownDays, fixedDelayDays, sellFraction, allowSell, cooldownOn, block,
                    sellAll, switchCooldown, rebuyPct, rebuyModulated, rebuyVariation);
        }
    }

    /** Monotonie des bornes (même règle que {@code RainbowDcaBacktestService#validate} en mode ATR). */
    @JsonIgnore
    public boolean isValid() {
        return violations().isEmpty();
    }

    /** Règles de {@link #isValid()} par paramètre : nom du paramètre -> message ; vide ⇒ valide. */
    public Map<String, String> violations() {
        Map<String, String> v = new LinkedHashMap<>();
        require(v, "smaPeriod", smaPeriod > 0, "période SMA > 0");
        require(v, "atrPeriod", atrPeriod > 0, "période ATR > 0");
        require(v, "fixedDelayDays", fixedDelayDays > 0, "délai > 0");
        require(v, "cooldownDays", cooldownDays >= 0, "cooldown ≥ 0");
        require(v, "sellFraction", sellFraction > 0 && sellFraction <= 1.0, "fraction vendue dans ]0, 1]");
        require(v, "bearSwitchCooldownDays", bearSwitchCooldownDays >= 0, "cooldown au switch ≥ 0");
        require(v, "bullSwitchRebuyCashPct", bullSwitchRebuyCashPct >= 0 && bullSwitchRebuyCashPct <= 100,
                "rachat au switch dans [0, 100] %");
        require(v, "bullSwitchRebuyVariationPct", bullSwitchRebuyVariationPct >= 0 && bullSwitchRebuyVariationPct <= 100,
                "variation du rachat dans [0, 100] %");
        require(v, "atrMultDown1", atrMultDown1 >= 0, "borne DOWN1 ≥ 0");
        require(v, "atrMultDown2", atrMultDown2 >= atrMultDown1, "borne DOWN2 ≥ DOWN1");
        require(v, "atrMultUp1", atrMultUp1 >= 0, "borne UP1 ≥ 0");
        require(v, "atrMultUp2", atrMultUp1 <= atrMultUp2, "borne UP2 ≥ UP1");
        require(v, "atrMultUp3", atrMultUp2 <= atrMultUp3, "borne UP3 ≥ UP2");
        return v;
    }

    private static void require(Map<String, String> violations, String field, boolean ok, String message) {
        if (!ok) {
            violations.put(field, message);
        }
    }
}
