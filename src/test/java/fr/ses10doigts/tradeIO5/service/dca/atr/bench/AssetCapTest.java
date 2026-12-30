package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.service.AssetCaps;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

/** Total 1000, expo max 30 %, BTC 60 % => 180 $ ; ETH sans plafond. */
class AssetCapTest {

    private final ExposureLedger ledger = ExposureLedger.ofValues(100.0, 1000.0, Map.of("BTC", 100.0));
    private final LiveModulation modulation = new LiveModulation(new ModulationSettings(0, 30, 1, 0).withAssetCaps(Map.of("BTC", 60.0)),
            mock(RainbowModulationControl.class), ledger);

    @Test
    void achatBorneALaPlaceRestante() {
        assertEquals(80.0, modulation.capBuyToAsset("BTC", 200.0), 1e-9);
        ledger.applyBuy("BTC", 80.0);
        assertEquals(0.0, modulation.capBuyToAsset("BTC", 10.0), 1e-9);
        ledger.applySell("BTC", 50.0);
        assertEquals(50.0, modulation.capBuyToAsset("BTC", 200.0), 1e-9);
    }

    @Test
    void actifSansPlafondLibre() {
        assertEquals(200.0, modulation.capBuyToAsset("ETH", 200.0), 1e-9);
    }

    @Test
    void formatStocke() {
        assertEquals(Map.of("BTC", 60.0, "ETH", 40.0), AssetCaps.parse(AssetCaps.format(Map.of("BTC", 60.0, "ETH", 40.0))));
        assertNull(AssetCaps.format(Map.of()));
        assertThrows(IllegalArgumentException.class, () -> AssetCaps.format(Map.of("BTC", 101.0)));
    }
}
