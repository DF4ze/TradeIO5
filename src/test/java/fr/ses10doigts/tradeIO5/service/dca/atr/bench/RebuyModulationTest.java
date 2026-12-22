package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrTuning;
import fr.ses10doigts.tradeIO5.service.dca.atr.RebuyPlan;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rachat au retour Bull modulé par le score Trend : part demandée, repli, dimensionnement et journal. */
class RebuyModulationTest {

    private static RainbowAtrTuning tuning(boolean modulated, double variation) {
        return RainbowAtrTuning.pineCustomDefault().toBuilder()
                .set("bullSwitchRebuyCashPct", 20.0)
                .set("bullSwitchRebuyModulated", modulated)
                .set("bullSwitchRebuyVariationPct", variation).build();
    }

    private static LiveDemand demand(RebuyPlan plan) {
        return new LiveDemand(5.0, tradable -> 0.0, 100.0, 5.0).withRebuy(false, plan);
    }

    @Test
    void demandedPctFollowsTheSignedScore() {
        RainbowAtrTuning t = tuning(true, 50);
        assertEquals(10.0, RebuyPlan.of(20, t, -1).demandedPct(), 1e-9);
        assertEquals(20.0, RebuyPlan.of(20, t, 0).demandedPct(), 1e-9);
        assertEquals(25.0, RebuyPlan.of(20, t, 0.5).demandedPct(), 1e-9);
        assertEquals(30.0, RebuyPlan.of(20, t, 1).demandedPct(), 1e-9);
        assertEquals(30.0, RebuyPlan.of(20, t, 7).demandedPct(), 1e-9);
        assertEquals(100.0, RebuyPlan.of(90, t, 1).demandedPct(), 1e-9);
        assertEquals(20.0, RebuyPlan.of(20, tuning(false, 50), 1).demandedPct(), 1e-9);
        assertEquals(20.0, RebuyPlan.of(20, tuning(true, 0), 1).demandedPct(), 1e-9);
        assertNull(RebuyPlan.of(0, t, 1));
        RebuyPlan missing = RebuyPlan.of(20, t, Double.NaN);
        assertEquals(20.0, missing.demandedPct(), 1e-9);
        assertTrue(missing.scoreFallback());
    }

    @Test
    void sizingUsesTheAdjustedPctOnceAndJournalsIt() {
        SizingCore.Decision d = SizingCore.decide("ETH", demand(RebuyPlan.of(20, tuning(true, 50), 0.5)), 0.0,
                new CashLedger(1000), null);

        assertEquals(RainbowLiveAction.BUY, d.action());
        assertEquals(250.0, d.amountUsdc(), 1e-9);
        Map<?, ?> rebuy = (Map<?, ?>) d.journal().get("rebuy");
        assertEquals(25.0, (Double) rebuy.get("demandedPct"), 1e-9);
        assertEquals("TREND_SCORE", rebuy.get("mode"));
    }

    @Test
    void zeroPctLeavesNoReplacementBuy() {
        LiveDemand demand = demand(RebuyPlan.of(20, tuning(true, 100), -1));
        SizingCore.Decision d = SizingCore.decide("ETH", demand, 0.0, new CashLedger(1000), null);

        assertEquals(0.0, demand.buyAmount());
        assertEquals(RainbowLiveAction.NONE, d.action());
        assertNull(d.amountUsdc());
    }

    @Test
    void defaultRebuyFieldsKeepTheHistoricalHash() {
        assertFalse(tuning(false, 50).hashForm().contains("Modulated"));
        assertTrue(tuning(true, 50).hashForm().contains("bullSwitchRebuyModulated=true"));
    }
}
