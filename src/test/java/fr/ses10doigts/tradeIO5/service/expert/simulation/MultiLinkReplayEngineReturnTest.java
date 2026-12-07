package fr.ses10doigts.tradeIO5.service.expert.simulation;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrDataset;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrParamSet;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrPresets;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector.RangeMapping;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveSlot;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.SizingCore;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendMixCalculator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Rejeu multi-liens : retour dans la bande (ReturnCore partagé avec le live)")
class MultiLinkReplayEngineReturnTest {

    private static final LocalDate START = LocalDate.parse("2024-06-10");
    private static final RainbowModulationControl LIMITS = RainbowModulationControl.defaults(Instant.EPOCH, null);
    /** Bande 0-30 % : un wallet à ~55 % d'exposition est au-dessus du max. */
    private static final ModulationSettings BAND_30 = new ModulationSettings(0, 30, 1.0, 0.0);

    private final List<MarketData> candles = SimulationFixtures.csv("BTC");
    private final RainbowAtrDataset ds = RainbowAtrDataset.fromMarketData(candles);
    private final RainbowAtrParamSet[] sets = RainbowAtrPresets.bearBull("BTC").toArray(new RainbowAtrParamSet[0]);
    private int startIdx;

    MultiLinkReplayEngineReturnTest() throws IOException {
        while (candles.get(startIdx).getTimestamp().atZone(ZoneOffset.UTC).toLocalDate().isBefore(START)) {
            startIdx++;
        }
    }

    private MultiLinkReplayEngine.Link link(double qty0) {
        LinkSignalReplay.Config cfg = new LinkSignalReplay.Config(ds, candles, TrendMixCalculator.Params.defaults(),
                RangeMapping.KEEP_PREVIOUS, sets, startIdx, startIdx, Math.min(candles.size() - 1, startIdx + 40), null, Map.of(),
                Map.of(), java.util.Set.of(), 6);
        return new MultiLinkReplayEngine.Link(new LiveSlot(1L, 1L, "BTC", 1L, 1, 100.0, null), cfg, qty0);
    }

    /** Position de départ valant environ {@code usd} au premier cours. */
    private double qtyWorth(double usd) {
        return usd / candles.get(startIdx).getClose().doubleValue();
    }

    private MultiLinkReplayEngine.Result run(MultiLinkReplayEngine.ReturnReplay replay, Map<LocalDate, ModulationSettings> byDay) {
        return MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(List.of(link(qtyWorth(130))), 100.0, BAND_30, LIMITS, byDay,
                Map.of(), Map.of(), Map.of(), null, null, null, null, replay));
    }

    private MultiLinkReplayEngine.ReturnReplay replay(ReturnMode mode, LocalDate startDay, double limitPct, double dayCap, double orderCap) {
        return replay(mode, startDay, limitPct, dayCap, orderCap, 0.0);
    }

    private MultiLinkReplayEngine.ReturnReplay replay(ReturnMode mode, LocalDate startDay, double limitPct, double dayCap, double orderCap,
                                                      double minLinkValue) {
        return new MultiLinkReplayEngine.ReturnReplay(ReturnDirection.SELL, mode, startDay, limitPct, 0, 30, dayCap, orderCap, minLinkValue);
    }

    /** Deux liens sur BTC (90 % / 10 % de la position de 130 USD : 117 et 13 USD tradables). */
    private MultiLinkReplayEngine.Result runTwoLinks(MultiLinkReplayEngine.ReturnReplay replay) {
        MultiLinkReplayEngine.Link first = link(qtyWorth(130));
        LinkSignalReplay.Config cfg = first.signal();
        MultiLinkReplayEngine.Link big = new MultiLinkReplayEngine.Link(new LiveSlot(1L, 1L, "BTC", 1L, 1, 90.0, null), cfg, first.qty0());
        MultiLinkReplayEngine.Link small = new MultiLinkReplayEngine.Link(new LiveSlot(2L, 1L, "BTC", 1L, 2, 10.0, null), cfg, first.qty0());
        return MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(List.of(big, small), 100.0, BAND_30, LIMITS, Map.of(),
                Map.of(), Map.of(), Map.of(), null, null, null, null, replay));
    }

    private static boolean appliedFor(MultiLinkReplayEngine.Result r, long bindingId) {
        return r.linkDays().stream().anyMatch(d -> d.bindingId() == bindingId && applied(d));
    }

    private static boolean applied(MultiLinkReplayEngine.LinkDay d) {
        return d.modulation() != null && d.modulation().get(SizingCore.RETURN_KEY) instanceof Map<?, ?> info
                && Boolean.TRUE.equals(info.get(SizingCore.APPLIED_KEY));
    }

    private static void assertSameDecisions(MultiLinkReplayEngine.Result a, MultiLinkReplayEngine.Result b) {
        assertSameDecisions(a, b, true);
    }

    private static void assertSameDecisions(MultiLinkReplayEngine.Result a, MultiLinkReplayEngine.Result b, boolean withJournal) {
        assertEquals(a.linkDays().size(), b.linkDays().size());
        for (int i = 0; i < a.linkDays().size(); i++) {
            MultiLinkReplayEngine.LinkDay x = a.linkDays().get(i);
            MultiLinkReplayEngine.LinkDay y = b.linkDays().get(i);
            assertEquals(x.action(), y.action(), "jour " + x.day());
            assertEquals(x.amountUsdc(), y.amountUsdc(), "jour " + x.day());
            if (withJournal) {
                assertEquals(x.modulation(), y.modulation(), "jour " + x.day());
            }
            assertEquals(x.totalValue(), y.totalValue(), 0.0, "jour " + x.day());
        }
    }

    @Test
    @DisplayName("Non-régression : sans demande (ancien constructeur ou null), résultats identiques, aucun bloc return")
    void noRequestIsIdentical() {
        MultiLinkReplayEngine.Result legacy = MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(List.of(link(qtyWorth(130))),
                100.0, BAND_30, LIMITS, Map.of(), Map.of(), Map.of(), Map.of()));
        MultiLinkReplayEngine.Result none = run(null, Map.of());
        assertSameDecisions(legacy, none);
        assertTrue(none.linkDays().stream().noneMatch(d -> d.modulation() != null && d.modulation().containsKey(SizingCore.RETURN_KEY)));
        // demande qui ne démarre jamais dans la plage : identique aussi
        assertSameDecisions(legacy, run(replay(ReturnMode.IMMEDIATE, LocalDate.parse("2099-01-01"), 0, 100, 30), Map.of()));
    }

    @Test
    @DisplayName("Retour immédiat : ventes d'origine retour, plafond d'ordre et plafond du jour respectés, wallet qui se rapproche de la bande")
    void immediateReturnSells() {
        MultiLinkReplayEngine.Result r = run(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30), Map.of());
        List<MultiLinkReplayEngine.LinkDay> sells = r.linkDays().stream().filter(MultiLinkReplayEngineReturnTest::applied).toList();
        assertFalse(sells.isEmpty());
        for (MultiLinkReplayEngine.LinkDay d : sells) {
            assertEquals(RainbowLiveAction.SELL, d.action());
            assertTrue(d.amountUsdc() <= 30.0 + 1e-9, "plafond d'ordre");
        }
        assertEquals(RainbowLiveAction.SELL, r.linkDays().getFirst().action());
        double firstExposure = r.linkDays().getFirst().assetsValue() / r.linkDays().getFirst().totalValue();
        assertTrue(firstExposure < 130.0 / 230.0, "l'exposition baisse dès le premier jour");
    }

    @Test
    @DisplayName("Plafond du jour : l'ordre du wallet ne dépasse jamais le plafond du jour (jour 10 USD, ordre 30)")
    void dayCapBindsWalletOrder() {
        MultiLinkReplayEngine.Result r = run(replay(ReturnMode.IMMEDIATE, START, 0, 10, 30), Map.of());
        for (MultiLinkReplayEngine.LinkDay d : r.linkDays().stream().filter(MultiLinkReplayEngineReturnTest::applied).toList()) {
            assertTrue(d.amountUsdc() <= 10.0 + 1e-9, "plafond du jour");
        }
    }

    @Test
    @DisplayName("Prix limite à 0 % = régulation immédiate ; à X éloigné, aucun ordre de retour le jour de départ (avancement 0)")
    void limitMode() {
        MultiLinkReplayEngine.Result immediate = run(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30), Map.of());
        MultiLinkReplayEngine.Result limitZero = run(replay(ReturnMode.LIMIT_PRICE, START, 0, 100, 30), Map.of());
        assertSameDecisions(immediate, limitZero, false); // seul le libellé du mode diffère dans le journal
        MultiLinkReplayEngine.Result limit = run(replay(ReturnMode.LIMIT_PRICE, START, 50, 100, 30), Map.of());
        assertFalse(applied(limit.linkDays().getFirst()), "avancement 0 le jour de départ : rien à vendre encore");
    }

    @Test
    @DisplayName("Changement de bande en cours : l'ancienne demande est annulée, plus aucun ordre de retour ensuite")
    void bandChangeCancels() {
        MultiLinkReplayEngine.Result base = run(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30), Map.of());
        LocalDate changeDay = base.linkDays().get(3).day();
        Map<LocalDate, ModulationSettings> byDay = new HashMap<>();
        base.linkDays().stream().map(MultiLinkReplayEngine.LinkDay::day).filter(d -> !d.isBefore(changeDay))
                .forEach(d -> byDay.put(d, new ModulationSettings(0, 40, 1.0, 0.0)));
        MultiLinkReplayEngine.Result changed = run(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30), byDay);
        assertTrue(changed.linkDays().stream().filter(d -> d.day().isBefore(changeDay)).anyMatch(MultiLinkReplayEngineReturnTest::applied));
        assertTrue(changed.linkDays().stream().filter(d -> !d.day().isBefore(changeDay)).noneMatch(MultiLinkReplayEngineReturnTest::applied));
    }

    @Test
    @DisplayName("Petits montants : le lien sous le seuil est exclu du prorata de retour (même split que le live)")
    void smallLinkExcluded() {
        MultiLinkReplayEngine.Result all = runTwoLinks(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30, 0.0));
        assertTrue(appliedFor(all, 1L));
        assertTrue(appliedFor(all, 2L), "sans seuil, le petit lien reçoit sa part");
        MultiLinkReplayEngine.Result filtered = runTwoLinks(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30, 25.0));
        assertTrue(appliedFor(filtered, 1L));
        assertFalse(appliedFor(filtered, 2L), "13 USD tradables < 25 : exclu");
    }

    @Test
    @DisplayName("Non-régression : tous liens au-dessus du seuil ⇒ résultats et journaux identiques au seuil nul")
    void thresholdBelowAllLinksIsIdentical() {
        assertSameDecisions(run(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30, 0.0), Map.of()),
                run(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30, 10.0), Map.of()));
    }

    @Test
    @DisplayName("Aucun lien éligible : demande annulée, résultats identiques à l'absence de demande")
    void noEligibleLinkCancels() {
        MultiLinkReplayEngine.Result none = run(null, Map.of());
        MultiLinkReplayEngine.Result cancelled = run(replay(ReturnMode.IMMEDIATE, START, 0, 100, 30, 500.0), Map.of());
        assertSameDecisions(none, cancelled);
        assertTrue(cancelled.linkDays().stream().noneMatch(MultiLinkReplayEngineReturnTest::applied));
    }
}
