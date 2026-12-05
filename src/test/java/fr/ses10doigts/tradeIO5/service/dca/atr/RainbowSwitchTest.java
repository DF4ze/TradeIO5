package fr.ses10doigts.tradeIO5.service.dca.atr;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowAtrConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Options de switch Bull / Bear")
class RainbowSwitchTest {

    private static final RainbowAtrGlobals G = RainbowAtrGlobals.pineDefault().toBuilder()
            .set("athOn", false).set("moonOn", false).build();

    private static RainbowAtrTuning tuning(boolean sellAll, int cooldown, double rebuyPct) {
        return RainbowAtrTuning.pineCustomDefault().toBuilder()
                .set("sellAllOnBearSwitch", sellAll).set("bearSwitchCooldownDays", cooldown)
                .set("bullSwitchRebuyCashPct", rebuyPct).build();
    }

    /** Bougie en zone d'achat X1 (sans option de switch, un achat). */
    private static RainbowAtrStrategy.StepResult step(RainbowAtrState state, double position, RainbowAtrTuning t, RainbowSwitch sw) {
        RainbowAtrBand band = RainbowAtrBand.of(99.5, 100.0, 1.0, t);
        return RainbowAtrStrategy.step(state, band, 100.0, AthReference.NONE, position, t, G, true, null, sw);
    }

    @Test
    @DisplayName("Options désactivées : le switch ne change rien")
    void disabledOptionsChangeNothing() {
        RainbowAtrTuning t = tuning(false, 0, 0);
        for (RainbowSwitch sw : RainbowSwitch.values()) {
            assertEquals(step(RainbowAtrState.initial(), 2.0, t, RainbowSwitch.NONE).signal(),
                    step(RainbowAtrState.initial(), 2.0, t, sw).signal());
        }
    }

    @Test
    @DisplayName("Vers Bear : vente totale (même position virtuelle nulle), sans achat le jour même")
    void sellAll() {
        RainbowAtrTuning t = tuning(true, 0, 0);
        for (double position : new double[]{2.0, 0.0}) {
            RainbowSignal s = step(RainbowAtrState.initial(), position, t, RainbowSwitch.TO_BEAR).signal();
            assertTrue(s.switchSell());
            assertEquals(RainbowSignal.SellKind.SELL, s.sellKind());
            assertEquals(1.0, s.sellFraction());
            assertEquals(RainbowSignal.BuyKind.NONE, s.buyKind());
        }
    }

    @Test
    @DisplayName("Cooldown : N jours sans achat après le switch, puis achats")
    void cooldownDays() {
        RainbowAtrTuning t = tuning(false, 2, 0);
        RainbowAtrStrategy.StepResult r = step(RainbowAtrState.initial(), 1.0, t, RainbowSwitch.TO_BEAR);
        assertEquals(RainbowSignal.BuyKind.NONE, r.signal().buyKind());
        for (int day = 1; day <= 2; day++) {
            r = step(r.state(), 1.0, t, RainbowSwitch.NONE);
            assertEquals(RainbowSignal.BuyKind.NONE, r.signal().buyKind());
        }
        r = step(r.state(), 1.0, t, RainbowSwitch.NONE);
        assertNotEquals(RainbowSignal.BuyKind.NONE, r.signal().buyKind());
    }

    @Test
    @DisplayName("Switch inverse : le cooldown s'arrête et le rachat s'exécute")
    void reverseSwitchEndsCooldown() {
        RainbowAtrState cooling = step(RainbowAtrState.initial(), 1.0, tuning(false, 30, 0), RainbowSwitch.TO_BEAR).state();
        RainbowAtrStrategy.StepResult plain = step(cooling, 1.0, tuning(false, 30, 0), RainbowSwitch.TO_BULL);
        assertEquals(0, plain.state().switchCooldown());
        assertNotEquals(RainbowSignal.BuyKind.NONE, plain.signal().buyKind());
        RainbowSignal rebuy = step(cooling, 1.0, tuning(false, 30, 25), RainbowSwitch.TO_BULL).signal();
        assertEquals(25.0, rebuy.switchRebuyPct());
        assertFalse(rebuy.switchSell());
    }

    @Test
    @DisplayName("Rejeu virtuel : le rachat porte sur le cash restant = plus haut du wallet - actif du jour")
    void remainingCashFundsRebuy() {
        RainbowSignal s = step(RainbowAtrState.initial(), 1.0, tuning(false, 0, 50), RainbowSwitch.TO_BULL).signal();
        Sizer.Order order = new ReferenceSizer(java.math.BigDecimal.ONE)
                .size(s, java.math.BigDecimal.TEN, java.math.BigDecimal.ZERO, 200.0);
        assertEquals(100.0, order.buyAmount().doubleValue(), 1e-9);
        // achat 100 au cours 1, vente totale, rachat total (cash virtuel 0), puis cours divisé par 2 : le plus haut (100) reste
        RainbowAtrState st = RainbowAtrState.initial().settle(0, 1, 0, 100).settle(100, 1, 100, 0);
        assertEquals(100.0, st.remainingCash(0, 1), 1e-9);
        st = st.settle(0, 1, 0, 100);
        assertEquals(0.0, st.virtualCash(), 1e-9);
        assertEquals(0.0, st.remainingCash(100, 1), 1e-9);
        assertEquals(50.0, st.remainingCash(100, 0.5), 1e-9);
        // la hausse du cours relève le plus haut
        assertEquals(300.0, st.settle(100, 3, 0, 0).remainingCash(0, 3), 1e-9);
    }

    @Test
    @DisplayName("Switch déduit des jeux par bougie (barres inactives comprises)")
    void switchFromSets() {
        int[] sets = {RainbowAtrReplay.inactive(0), 1, 1, 0};
        assertEquals(RainbowSwitch.NONE, RainbowSwitch.at(sets, 0));
        assertEquals(RainbowSwitch.TO_BULL, RainbowSwitch.at(sets, 1));
        assertEquals(RainbowSwitch.NONE, RainbowSwitch.at(sets, 2));
        assertEquals(RainbowSwitch.TO_BEAR, RainbowSwitch.at(sets, 3));
    }

    @Test
    @DisplayName("Hash de config inchangé tant que les options sont désactivées")
    void hashStableWhenDisabled() {
        RainbowAtrTuning off = tuning(false, 0, 0);
        assertTrue(off.hashForm().endsWith("blockBuyAfterSellUntilDown2=true]"));
        assertNotEquals(RainbowAtrConfig.of(off, G).hash(), RainbowAtrConfig.of(tuning(true, 0, 0), G).hash());
    }
}
