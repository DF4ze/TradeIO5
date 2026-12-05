package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Dimensionnement des ordres de switch")
class LiveSwitchSizingTest {

    private static final double CLOSE = 100.0;
    private final RainbowModulationControl limits = RainbowModulationControl.defaults(Instant.EPOCH, null);

    private LiveModulation modulation(ModulationSettings settings, double cash, double btc) {
        PortfolioReading reading = new PortfolioReading(cash, Map.of("BTC", btc), Instant.EPOCH, PortfolioStatus.OK, 1L);
        return new LiveModulation(settings, limits, ExposureLedger.of(reading, Map.of("BTC", CLOSE)));
    }

    @Test
    @DisplayName("Vente totale : toute la position tradable, même puissance réduite")
    void fullExitIgnoresPower() {
        LiveDemand demand = LiveDemand.fixed(0, 0, CLOSE, 1).withSwitch(true, 0);
        SizingCore.Decision d = SizingCore.decide("BTC", demand, 3.0, new CashLedger(0),
                modulation(new ModulationSettings(0, 100, 0.25, 0), 0, 3.0));
        assertEquals(RainbowLiveAction.SELL, d.action());
        assertEquals(3.0, d.quantity(), 1e-9);
    }

    @Test
    @DisplayName("Rachat : % du cash restant du wallet, montant de base du lien sans effet")
    void rebuyUsesRemainingCash() {
        CashLedger ledger = new CashLedger(1000);
        ledger.forceReserve(200);
        LiveDemand demand = LiveDemand.fixed(0, 0, CLOSE, 1).withSwitch(false, 25).withLinkBaseAmount(50.0);
        SizingCore.Decision d = SizingCore.decide("BTC", demand, 0, ledger, null);
        assertEquals(RainbowLiveAction.BUY, d.action());
        assertEquals(200.0, d.amountUsdc(), 1e-9);
        assertEquals(400.0, ledger.reserved(), 1e-9);
    }

    @Test
    @DisplayName("Rachat plafonné par l'exposition max de la bande")
    void rebuyCappedByBand() {
        LiveDemand demand = LiveDemand.fixed(0, 0, CLOSE, 1).withSwitch(false, 100);
        SizingCore.Decision d = SizingCore.decide("BTC", demand, 0, new CashLedger(1000),
                modulation(new ModulationSettings(0, 50, 1, 0), 1000, 0));
        assertEquals(RainbowLiveAction.BUY, d.action());
        assertEquals(500.0, d.amountUsdc(), 1e-6);
    }

    @Test
    @DisplayName("Rachat sans cash : bloqué")
    void rebuyWithoutCash() {
        LiveDemand demand = LiveDemand.fixed(0, 0, CLOSE, 1).withSwitch(false, 50);
        SizingCore.Decision d = SizingCore.decide("BTC", demand, 0, new CashLedger(0), null);
        assertEquals(LiveBlockReason.INSUFFICIENT_CASH, d.blockReason());
    }
}
