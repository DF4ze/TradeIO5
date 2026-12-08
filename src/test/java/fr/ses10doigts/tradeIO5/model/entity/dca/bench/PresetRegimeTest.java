package fr.ses10doigts.tradeIO5.model.entity.dca.bench;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PresetRegimeTest {

    private static RainbowPreset preset(PresetRegime regime) {
        return RainbowPreset.builder().id(1L).name("P").regime(regime).build();
    }

    @Test
    void presetTagueRefuseSurLAutreEmplacement() {
        assertThrows(IllegalArgumentException.class, () -> PresetRegime.requireSlot(preset(PresetRegime.DOWN), PresetRegime.UP, "Rainbow UP"));
        assertThrows(IllegalArgumentException.class, () -> PresetRegime.requireSlot(preset(PresetRegime.UP), PresetRegime.DOWN, "Rainbow DOWN"));
    }

    @Test
    void presetBonRegimeOuNonTagueAccepte() {
        assertDoesNotThrow(() -> PresetRegime.requireSlot(preset(PresetRegime.UP), PresetRegime.UP, "Rainbow UP"));
        assertDoesNotThrow(() -> PresetRegime.requireSlot(preset(null), PresetRegime.UP, "Rainbow UP"));
        assertDoesNotThrow(() -> PresetRegime.requireSlot(preset(null), PresetRegime.DOWN, "Rainbow DOWN"));
    }

    @Test
    void parseEtBase() {
        assertNull(PresetRegime.parse(null));
        assertNull(PresetRegime.parse(" "));
        assertEquals(PresetRegime.UP, PresetRegime.parse("up"));
        assertThrows(IllegalArgumentException.class, () -> PresetRegime.parse("RANGE"));
        assertEquals(PresetRegime.UP, PresetRegime.ofBase(BasePresetRole.RAINBOW_BULL));
        assertEquals(PresetRegime.DOWN, PresetRegime.ofBase(BasePresetRole.RAINBOW_BEAR));
        assertNull(PresetRegime.ofBase(BasePresetRole.TREND));
    }
}
