package fr.ses10doigts.tradeIO5.service.expert.simulation;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrDataset;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrParamSet;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrPresets;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector.RangeMapping;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveSlot;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendMixCalculator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Rejeu multi-liens : cash et exposition communs")
class MultiLinkReplayEngineTest {

    private static final LocalDate START = LocalDate.parse("2024-06-10");
    /** Frein cash coupé : ces tests portent sur le cash réel. */
    private static final RainbowModulationControl LIMITS = noBrake();

    private static RainbowModulationControl noBrake() {
        RainbowModulationControl limits = RainbowModulationControl.defaults(Instant.EPOCH, null);
        limits.setCashBrakeDivisor(java.math.BigDecimal.ZERO);
        return limits;
    }

    private final List<MarketData> candles = SimulationFixtures.csv("BTC");
    private final RainbowAtrDataset ds = RainbowAtrDataset.fromMarketData(candles);
    private final RainbowAtrParamSet[] sets = RainbowAtrPresets.bearBull("BTC").toArray(new RainbowAtrParamSet[0]);
    private int startIdx;

    MultiLinkReplayEngineTest() throws IOException {
        while (candles.get(startIdx).getTimestamp().atZone(ZoneOffset.UTC).toLocalDate().isBefore(START)) {
            startIdx++;
        }
    }

    private MultiLinkReplayEngine.Link link(long id, String asset, int priority) {
        return link(id, asset, priority, null);
    }

    private MultiLinkReplayEngine.Link link(long id, String asset, int priority, Double linkBaseAmount) {
        LinkSignalReplay.Config cfg = new LinkSignalReplay.Config(ds, candles, TrendMixCalculator.Params.defaults(),
                RangeMapping.KEEP_PREVIOUS, sets, startIdx, startIdx, candles.size() - 1, linkBaseAmount, Map.of(), Map.of(),
                java.util.Set.of(), 6);
        return new MultiLinkReplayEngine.Link(new LiveSlot(id, id, asset, 1L, priority, 100.0, null), cfg, 0.0);
    }

    private MultiLinkReplayEngine.Result run(double cash0, List<MultiLinkReplayEngine.Link> links) {
        return MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(links, cash0, ModulationSettings.neutral(), LIMITS,
                Map.of(), Map.of(), Map.of(), Map.of()));
    }

    @Test
    @DisplayName("Cash commun : un seul achat couvert par jour, le lien suivant est bloqué ; l'ordre suit la priorité")
    void sharedCashBlocksLaterLink() {
        // cash juste suffisant pour ~un achat par jour : le lien de priorité 1 passe, celui de priorité 2 est bloqué
        MultiLinkReplayEngine.Result r = run(2.5, List.of(link(2, "ETH", 2), link(1, "BTC", 1)));
        assertTrue(r.linkDays().stream().anyMatch(d -> d.asset().equals("ETH") && d.blockReason() == LiveBlockReason.INSUFFICIENT_CASH));
        for (MultiLinkReplayEngine.LinkDay btc : r.linkDays().stream().filter(d -> d.asset().equals("BTC")).toList()) {
            MultiLinkReplayEngine.LinkDay eth = r.linkDays().stream()
                    .filter(d -> d.asset().equals("ETH") && d.day().equals(btc.day())).findFirst().orElseThrow();
            if (btc.action() == RainbowLiveAction.BLOCKED) {
                assertEquals(RainbowLiveAction.BLOCKED == eth.action() || eth.action() == RainbowLiveAction.NONE
                        || eth.action() == RainbowLiveAction.SELL, true, "le lien servi après ne peut pas acheter");
            }
        }
        assertTrue(r.walletDays().stream().allMatch(w -> w.cash() >= -1e-9));
    }

    @Test
    @DisplayName("Cash illimité : chaque lien se comporte comme un rejeu mono-lien")
    void unlimitedCashEqualsMono() {
        MultiLinkReplayEngine.Result r = run(1e12, List.of(link(1, "BTC", 1), link(2, "ETH", 2)));
        FullReplayEngine.Result mono = FullReplayEngine.run(new FullReplayEngine.Input(ds, candles,
                TrendMixCalculator.Params.defaults(), RangeMapping.KEEP_PREVIOUS, sets, startIdx, startIdx, candles.size() - 1, 1e12,
                0.0, null, 100.0, ModulationSettings.neutral(), LIMITS, Map.of(), Map.of(), Map.of(), Map.of(), java.util.Set.of(), 6));
        List<MultiLinkReplayEngine.LinkDay> btc = r.linkDays().stream().filter(d -> d.asset().equals("BTC")).toList();
        assertEquals(mono.days().size(), btc.size());
        for (int i = 0; i < btc.size(); i++) {
            assertEquals(mono.days().get(i).action(), btc.get(i).action(), "jour " + i);
            assertEquals(mono.days().get(i).amountUsdc(), btc.get(i).amountUsdc(), "jour " + i);
        }
        assertFalse(r.linkDays().isEmpty());
    }

    @Test
    @DisplayName("Achat voulu (libellé « bloqué » / « sous minimum ») : au montant de base du lien, pas du preset")
    void wantedBuyUsesLinkBaseAmount() {
        List<MultiLinkReplayEngine.LinkDay> five = run(1e12, List.of(link(1, "BTC", 1, 5.0))).linkDays();
        List<MultiLinkReplayEngine.LinkDay> ten = run(1e12, List.of(link(1, "BTC", 1, 10.0))).linkDays();
        assertTrue(five.stream().anyMatch(d -> d.wantedAction() == RainbowLiveAction.BUY && d.wantedAmountUsdc() > 0));
        for (int i = 0; i < five.size(); i++) {
            if (five.get(i).wantedAction() == RainbowLiveAction.BUY) {
                assertEquals(2 * five.get(i).wantedAmountUsdc(), ten.get(i).wantedAmountUsdc(), 1e-6, "jour " + i);
            }
        }
    }

    @Test
    @DisplayName("Wallet recalé : cash, quantités et cash déjà réservé imposés")
    void pinnedWallet() {
        MultiLinkReplayEngine.Result free = run(1000.0, List.of(link(1, "BTC", 1), link(2, "ETH", 2)));
        LocalDate day = free.walletDays().get(free.walletDays().size() / 2).day();
        MultiLinkReplayEngine.Result pinned = MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(
                List.of(link(1, "BTC", 1), link(2, "ETH", 2)), 1000.0, ModulationSettings.neutral(), LIMITS, Map.of(),
                Map.of(day, new MultiLinkReplayEngine.Pin(42.0, Map.of("BTC", 1.5, "ETH", 3.0), Map.of(2L, 10.0))), Map.of(), Map.of()));
        MultiLinkReplayEngine.LinkDay eth = pinned.linkDays().stream()
                .filter(d -> d.asset().equals("ETH") && d.day().equals(day)).findFirst().orElseThrow();
        assertEquals(42.0, eth.cashBefore(), 1e-9);
        assertEquals(3.0, eth.qtyBefore(), 1e-9);
        assertTrue(eth.cashReservedBefore() >= 10.0 - 1e-9);
    }

    @Test
    @DisplayName("Avec coûts : cash débité = ce qui est exécuté, quantité nette de frais, frais cumulés ; DCA fixe avec les mêmes frais")
    void withCosts() {
        java.util.Map<String, OrderReplay.Quote> quotes = java.util.Map.of("BTC-USDC",
                new OrderReplay.Quote(new java.math.BigDecimal("0.5"), new java.math.BigDecimal("0.05"), java.math.BigDecimal.ZERO));
        OrderReplay orders = new OrderReplay(new OrderReplay.Schedule(java.util.List.of(new fr.ses10doigts.tradeIO5.model.dto.execution.InstrumentInfo(
                "BTC-USDC", "BTC", "USDC", new java.math.BigDecimal("0.00001"), new java.math.BigDecimal("0.00001"), new java.math.BigDecimal("0.01"))),
                java.util.Set.of("USDC"), java.util.Set.of("EUR", "USDT"), quotes, Map.of(), java.util.List.of()),
                new fr.ses10doigts.tradeIO5.service.market.instrument.FeeTest());
        MultiLinkReplayEngine.Costs costs = new MultiLinkReplayEngine.Costs(orders, Map.of(1L, 1e9), Map.of());
        MultiLinkReplayEngine.Result free = run(1e9, List.of(link(1, "BTC", 1)));
        MultiLinkReplayEngine.Result paid = MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(List.of(link(1, "BTC", 1)), 1e9,
                ModulationSettings.neutral(), LIMITS, Map.of(), Map.of(), Map.of(), Map.of(), costs));
        // minimum énorme : tout achat est reporté (BELOW_MIN), carry cumulé, aucun débit ni quantité
        assertTrue(paid.costDays().stream().allMatch(c -> !c.outcome().equals("OK") || c.cashDelta() > 0));
        assertEquals(1e9, paid.walletDays().getLast().cash(), 1e-6);
        assertEquals(0.0, paid.walletDays().getLast().qty().getOrDefault("BTC", 0.0), 1e-12);
        assertTrue(paid.costDays().stream().anyMatch(c -> c.outcome().equals("BELOW_MIN") && c.carryOut() > 0));
        MultiLinkReplayEngine.Costs fees = new MultiLinkReplayEngine.Costs(orders, Map.of(), Map.of());
        MultiLinkReplayEngine.Result withFees = MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(List.of(link(1, "BTC", 1)), 1e9,
                ModulationSettings.neutral(), LIMITS, Map.of(), Map.of(), Map.of(), Map.of(), fees));
        assertTrue(withFees.totalCostUsdc() > 0);
        assertTrue(withFees.fixedTotalCostUsdc() > 0);
        assertTrue(withFees.walletDays().getLast().qty().get("BTC") < free.walletDays().getLast().qty().get("BTC") + 1e-12,
                "quantité nette de frais <= quantité sans frais");
        assertEquals(0.0, free.totalCostUsdc());
        assertTrue(withFees.costDays().stream().filter(c -> c.outcome().equals("OK")).allMatch(c -> c.costPct() > 0.5));
    }

    @Test
    @DisplayName("DCA fixe sous le minimum de l'exchange : la mise est cumulée (carry) puis achetée")
    void fixedDcaCarriesBelowExchangeMinimum() {
        java.util.Map<String, OrderReplay.Quote> quotes = java.util.Map.of("BTC-USDC",
                new OrderReplay.Quote(new java.math.BigDecimal("0.5"), java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO));
        // costMin 5 USDC > base 1 USDC : sans carry, aucun achat DCA fixe
        OrderReplay orders = new OrderReplay(new OrderReplay.Schedule(java.util.List.of(new fr.ses10doigts.tradeIO5.model.dto.execution.InstrumentInfo(
                "BTC-USDC", "BTC", "USDC", new java.math.BigDecimal("0.00000001"), new java.math.BigDecimal("0.00000001"), new java.math.BigDecimal("0.01"),
                new java.math.BigDecimal("5"), null)),
                java.util.Set.of("USDC"), java.util.Set.of("EUR", "USDT"), quotes, Map.of(), java.util.List.of()),
                new fr.ses10doigts.tradeIO5.service.market.instrument.FeeTest());
        MultiLinkReplayEngine.Result r = MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(List.of(link(1, "BTC", 1)), 1e9,
                ModulationSettings.neutral(), LIMITS, Map.of(), Map.of(), Map.of(), Map.of(),
                new MultiLinkReplayEngine.Costs(orders, Map.of(), Map.of())));
        List<Double> spent = r.trades().stream().map(t -> -t.fixedCashDelta()).filter(v -> v > 0).toList();
        assertFalse(spent.isEmpty());
        assertTrue(spent.stream().allMatch(v -> v >= 5.0 - 1e-9));
        assertTrue(r.walletDays().getLast().fixedQty().get("BTC") > 0);
    }

    @Test
    @DisplayName("Plafonds de drawdown : décisions et valeurs du rejeu identiques quelle que soit leur valeur")
    void drawdownCapsDoNotAffectReplay() {
        RainbowModulationControl tight = RainbowModulationControl.defaults(Instant.EPOCH, null);
        tight.setDrawdownCapPrudentPct(new java.math.BigDecimal("-1"));
        tight.setDrawdownCapBalancedPct(new java.math.BigDecimal("-1"));
        tight.setDrawdownCapDynamicPct(new java.math.BigDecimal("-1"));
        tight.setDrawdownCapFullPct(new java.math.BigDecimal("-1"));
        MultiLinkReplayEngine.Result a = run(1e6, List.of(link(1, "BTC", 1)));
        MultiLinkReplayEngine.Result b = MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(List.of(link(1, "BTC", 1)), 1e6,
                ModulationSettings.neutral(), tight, Map.of(), Map.of(), Map.of(), Map.of()));
        assertEquals(a.linkDays().size(), b.linkDays().size());
        for (int i = 0; i < a.linkDays().size(); i++) {
            assertEquals(a.linkDays().get(i).action(), b.linkDays().get(i).action(), "jour " + i);
            assertEquals(a.linkDays().get(i).amountUsdc(), b.linkDays().get(i).amountUsdc(), "jour " + i);
        }
        assertEquals(a.finalValue(), b.finalValue());
    }
}
