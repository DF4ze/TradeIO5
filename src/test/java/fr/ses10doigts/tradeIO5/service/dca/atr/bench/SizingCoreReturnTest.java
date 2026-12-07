package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("SizingCore + retour dans la bande")
class SizingCoreReturnTest {

    private static final double DELTA = 1e-9;
    private static final RainbowModulationControl LIMITS = RainbowModulationControl.defaults(Instant.EPOCH, null);

    private static LiveModulation modulation(double assets, double total) {
        return new LiveModulation(ModulationSettings.neutral(), LIMITS, ExposureLedger.ofValues(assets, total));
    }

    private static ReturnCore.LinkOrder order(ReturnDirection direction, double usd) {
        return new ReturnCore.LinkOrder(direction, usd, Map.of("gapUsd", 100.0));
    }

    private static Map<?, ?> returnBlock(SizingCore.Decision decision) {
        return (Map<?, ?>) decision.journal().get(SizingCore.RETURN_KEY);
    }

    @Test
    @DisplayName("Sans ordre de retour : décision strictement identique à l'ancienne signature")
    void noReturnIsIdentical() {
        LiveDemand demand = LiveDemand.fixed(50, 0, 100, 10);
        SizingCore.Decision old = SizingCore.decide("BTC", demand, 5, new CashLedger(1000), modulation(500, 1000));
        SizingCore.Decision same = SizingCore.decide("BTC", demand, 5, new CashLedger(1000), modulation(500, 1000), null);
        assertEquals(old.action(), same.action());
        assertEquals(old.amountUsdc(), same.amountUsdc());
        assertEquals(old.journalJson(), same.journalJson());
        assertFalse(same.fromReturn());
        assertFalse(old.journal().containsKey(SizingCore.RETURN_KEY));
    }

    @Test
    @DisplayName("Retour vente prioritaire sur un signal d'achat : le signal n'est pas appliqué (cash libre), signal inverse noté")
    void sellReturnOverridesBuySignal() {
        CashLedger ledger = new CashLedger(1000);
        LiveModulation modulation = modulation(500, 1000);
        SizingCore.Decision d = SizingCore.decide("BTC", LiveDemand.fixed(50, 0, 100, 10), 5, ledger, modulation,
                order(ReturnDirection.SELL, 80));
        assertEquals(RainbowLiveAction.SELL, d.action());
        assertEquals(80.0, d.amountUsdc(), DELTA);
        assertEquals(0.8, d.quantity(), DELTA);
        assertTrue(d.fromReturn());
        assertEquals(true, returnBlock(d).get("signalOpposite"));
        assertEquals(0.0, ledger.reserved(), DELTA);
        assertEquals(42.0, modulation.exposure().exposurePct(), DELTA);
        assertTrue(d.journalJson().contains("\"return\""));
    }

    @Test
    @DisplayName("Même sens : le plus grand des deux sans cumul (signal plus grand => signal, retour noté non appliqué)")
    void sameDirectionMaxWithoutCumulation() {
        SizingCore.Decision signalBigger = SizingCore.decide("BTC", LiveDemand.fixed(0, 1.0, 100, 10), 5, new CashLedger(0),
                modulation(500, 1000), order(ReturnDirection.SELL, 40));
        assertEquals(RainbowLiveAction.SELL, signalBigger.action());
        assertEquals(100.0, signalBigger.amountUsdc(), DELTA);
        assertFalse(signalBigger.fromReturn());
        assertEquals(false, returnBlock(signalBigger).get("applied"));

        SizingCore.Decision returnBigger = SizingCore.decide("BTC", LiveDemand.fixed(0, 0.2, 100, 10), 5, new CashLedger(0),
                modulation(500, 1000), order(ReturnDirection.SELL, 60));
        assertEquals(60.0, returnBigger.amountUsdc(), DELTA);
        assertTrue(returnBigger.fromReturn());
    }

    @Test
    @DisplayName("Retour achat : cash réservé, exposition mise à jour ; sans cash => BLOCKED INSUFFICIENT_CASH")
    void buyReturn() {
        CashLedger ledger = new CashLedger(1000);
        LiveModulation modulation = modulation(100, 1000);
        SizingCore.Decision d = SizingCore.decide("BTC", LiveDemand.fixed(0, 0, 100, 10), 1, ledger, modulation,
                order(ReturnDirection.BUY, 60));
        assertEquals(RainbowLiveAction.BUY, d.action());
        assertEquals(60.0, d.amountUsdc(), DELTA);
        assertEquals(60.0, ledger.reserved(), DELTA);
        assertEquals(16.0, modulation.exposure().exposurePct(), DELTA);

        SizingCore.Decision blocked = SizingCore.decide("BTC", LiveDemand.fixed(0, 0, 100, 10), 1, new CashLedger(10),
                modulation(100, 1000), order(ReturnDirection.BUY, 60));
        assertEquals(RainbowLiveAction.BLOCKED, blocked.action());
        assertEquals(LiveBlockReason.INSUFFICIENT_CASH, blocked.blockReason());
    }

    @Test
    @DisplayName("Vente de retour bornée à la position tradable ; position nulle => retour ignoré, décision du signal")
    void sellBoundedByTradable() {
        SizingCore.Decision d = SizingCore.decide("BTC", LiveDemand.fixed(0, 0, 100, 10), 0.5, new CashLedger(0), modulation(50, 1000),
                order(ReturnDirection.SELL, 80));
        assertEquals(50.0, d.amountUsdc(), DELTA);
        SizingCore.Decision none = SizingCore.decide("BTC", LiveDemand.fixed(0, 0, 100, 10), 0.0, new CashLedger(0), modulation(0, 1000),
                order(ReturnDirection.SELL, 80));
        assertEquals(RainbowLiveAction.NONE, none.action());
        assertNull(none.amountUsdc());
        assertEquals(false, returnBlock(none).get("applied"));
    }

    @Test
    @DisplayName("Ordre de switch (vente totale) prioritaire : le retour est ignoré, aucun bloc return")
    void switchOrderWins() {
        LiveDemand exit = LiveDemand.fixed(0, 0, 100, 10).withSwitch(true, 0);
        SizingCore.Decision d = SizingCore.decide("BTC", exit, 2, new CashLedger(0), modulation(200, 1000), order(ReturnDirection.SELL, 50));
        assertEquals(200.0, d.amountUsdc(), DELTA);
        assertFalse(d.journal().containsKey(SizingCore.RETURN_KEY));
    }

    @Test
    @DisplayName("returnAppliedIn (cause RETURN du parity) : vrai seulement si le journal sérialisé porte un retour appliqué")
    void returnAppliedInDetectsJournal() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper m = new com.fasterxml.jackson.databind.ObjectMapper();
        SizingCore.Decision sell = SizingCore.decide("BTC", LiveDemand.fixed(0, 0, 100, 10), 2, new CashLedger(0), modulation(200, 1000),
                order(ReturnDirection.SELL, 80));
        assertTrue(SizingCore.returnAppliedIn(m.writeValueAsString(sell.journal())));
        SizingCore.Decision none = SizingCore.decide("BTC", LiveDemand.fixed(0, 0, 100, 10), 2, new CashLedger(0), modulation(200, 1000),
                order(ReturnDirection.SELL, 0));
        assertFalse(SizingCore.returnAppliedIn(m.writeValueAsString(none.journal())));
        assertFalse(SizingCore.returnAppliedIn(null));
        assertFalse(SizingCore.returnAppliedIn("{\"exposureStatus\":\"OK\"}"));
    }
}
