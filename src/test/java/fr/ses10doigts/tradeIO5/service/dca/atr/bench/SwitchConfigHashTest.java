package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrParamSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Empreinte de config effective et options de switch")
class SwitchConfigHashTest {

    @Test
    @DisplayName("Options désactivées : absentes de l'empreinte ; activées : présentes")
    void switchOptionsOnlyHashedWhenEnabled() {
        RainbowLiveTrendConfigs.Resolved d = RainbowLiveTrendConfigs.defaults("BTC");
        assertFalse(RainbowLiveTrendConfigs.toHashJson(RainbowLiveTrendConfigs.toDto(d)).contains("Switch"));

        RainbowAtrParamSet bull = new RainbowAtrParamSet(d.bull().name(),
                d.bull().tuning().toBuilder().set("bullSwitchRebuyCashPct", 20.0).build(), d.bull().globals());
        RainbowLiveTrendConfigs.Resolved on = new RainbowLiveTrendConfigs.Resolved(d.trend(), d.range(), d.bear(), bull);
        assertTrue(RainbowLiveTrendConfigs.toHashJson(RainbowLiveTrendConfigs.toDto(on)).contains("\"bullSwitchRebuyCashPct\":20.0"));
    }
}
