package fr.ses10doigts.tradeIO5.service.modulation;

import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.model.enumerate.MacroMode;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveModulation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MacroInfluenceTest {

    private static final double EPS = 1e-9;

    private static void check(MacroMode mode, Double score, double buy, double sell) {
        MacroInfluence.Factors f = new MacroInfluence(mode, 0.5).factors(score);
        assertEquals(buy, f.buyFactor(), EPS);
        assertEquals(sell, f.sellFactor(), EPS);
    }

    @Test
    @DisplayName("A / B n'agissent que sur une macro défavorable, C dans les deux sens ; score absent = neutre")
    void factors() {
        check(MacroMode.OFF, -1.0, 1, 1);
        check(MacroMode.BRAKE, -0.6, 0.7, 1);
        check(MacroMode.BRAKE, 0.6, 1, 1);
        check(MacroMode.BRAKE_SELL, -0.6, 0.7, 1.3);
        check(MacroMode.BRAKE_SELL, 0.6, 1, 1);
        check(MacroMode.SYMMETRIC, -0.6, 0.7, 1.3);
        check(MacroMode.SYMMETRIC, 0.6, 1.3, 0.7);
        check(MacroMode.SYMMETRIC, null, 1, 1);
        check(MacroMode.CEILING, -0.6, 1, 1);
        check(MacroMode.CEILING_SELL_SMOOTH, -0.6, 1, 1);
        org.junit.jupiter.api.Assertions.assertTrue(MacroMode.CEILING_SMOOTH.smoothed() && !MacroMode.CEILING_SMOOTH.sellsSurplus());
        org.junit.jupiter.api.Assertions.assertTrue(MacroMode.CEILING_SELL_SMOOTH.smoothed() && MacroMode.CEILING_SELL_SMOOTH.sellsSurplus());
        org.junit.jupiter.api.Assertions.assertEquals(70.0, new MacroInfluence(MacroMode.CEILING_SELL, 0.5).ceilingPct(0, 100, -0.6, 100), 1e-9);
        org.junit.jupiter.api.Assertions.assertEquals(100.0, new MacroInfluence(MacroMode.CEILING, 0.5).ceilingPct(0, 100, 0.6, 100), 1e-9);
        org.junit.jupiter.api.Assertions.assertEquals(78.0, new MacroInfluence(MacroMode.CEILING, 0.5).ceilingPct(0, 60, 0.6, 100), 1e-9);
        check(MacroMode.CONTRARIAN, -0.6, 1.3, 0.7);
        check(MacroMode.CONTRARIAN, 0.6, 0.7, 1.3);
    }

    @Test
    @DisplayName("modulation : appliquée en actif, seulement journalisée en observation")
    void appliedOrObserved() {
        ModulationSettings settings = new ModulationSettings(0, 100, 1, 0, null, new MacroInfluence(MacroMode.BRAKE, 0.5));
        RainbowModulationControl limits = RainbowModulationControl.defaults(Instant.EPOCH, null);

        var active = new LiveModulation(settings, limits, null, -1.0, true).modulate(100, 1, 10);
        var observed = new LiveModulation(settings, limits, null, -1.0, false).modulate(100, 1, 10);

        assertEquals(50, active.buyAmount(), EPS);
        assertEquals(100, observed.buyAmount(), EPS);
        assertEquals(0.5, (Double) observed.journal().get("macroBuy"), EPS);
        assertFalse((Boolean) observed.journal().get("macroApplied"));
    }

    @Test
    @DisplayName("l'intensité est ramenée au plafond admin")
    void cappedByAdmin() {
        ModulationSettings stored = new ModulationSettings(0, 100, 1, 0, null, new MacroInfluence(MacroMode.SYMMETRIC, 0.9));

        ModulationSettings effective = UserTradingSettingsService.clamp(stored,
                RainbowModulationControl.defaults(Instant.EPOCH, null));

        assertEquals(0.5, effective.macro().intensity(), EPS);
    }
}
