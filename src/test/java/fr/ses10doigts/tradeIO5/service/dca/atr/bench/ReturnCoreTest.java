package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ReturnCore : retour dans la bande")
class ReturnCoreTest {

    private static final double DELTA = 1e-9;
    private static final String BTC = "BTC";
    private static final String ETH = "ETH";

    /** Marché mono-actif BTC. */
    private static ReturnCore.Market market(double price, double assets, double total, double qty) {
        return new ReturnCore.Market(assets, total, Map.of(BTC, new ReturnCore.Quote(price, qty)));
    }

    private static ReturnCore.Request limitSell(double bandMax, double startQty, double goalQty) {
        return ReturnCore.Request.limit(ReturnDirection.SELL, 0, bandMax, new ReturnCore.Leg(BTC, 100, 80, startQty, goalQty));
    }

    private static ReturnCore.Day day(ReturnCore.Request request, double fMax, ReturnCore.Market market, double marginPct, double cap) {
        return ReturnCore.compute(request, Map.of(BTC, fMax), market, marginPct, cap);
    }

    private static void assertOrders(List<Double> actual, double... expected) {
        assertEquals(expected.length, actual.size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual.get(i), 1e-6, "jour " + (i + 1));
        }
    }

    @Test
    @DisplayName("Immédiat, cas de l'étude : écart 500, plafond 100, marge 30 => 100,100,100,100,50,30,20 puis DONE")
    void immediateStudyCase() {
        // V = 1000, bande 10-40 (largeur 30), marge 10 % => marge USD = 0,1 x 0,3 x 1000 = 30 ; P = 900 => écart 500 à max 40 %
        ReturnCore.Request request = ReturnCore.Request.immediate(ReturnDirection.SELL, 10, 40);
        double assets = 900;
        List<Double> orders = new ArrayList<>();
        for (int day = 0; day < 7; day++) {
            ReturnCore.Day d = day(request, 0, market(100, assets, 1000, assets / 100), 10, 100);
            assertEquals(ReturnStatus.ACTIVE, d.status());
            orders.add(d.orderUsd());
            assets -= d.orderUsd();
        }
        assertOrders(orders, 100.0, 100.0, 100.0, 100.0, 50.0, 30.0, 20.0);
        ReturnCore.Day done = day(request, 1, market(100, assets, 1000, assets / 100), 10, 100);
        assertEquals(ReturnStatus.DONE, done.status());
        assertEquals(0.0, done.orderUsd(), DELTA);
    }

    @Test
    @DisplayName("Le plafond du jour est signalé quand il réduit l'ordre ; plafond nul => aucun ordre")
    void capFlag() {
        ReturnCore.Request request = ReturnCore.Request.immediate(ReturnDirection.SELL, 10, 40);
        assertTrue(day(request, 0, market(100, 900, 1000, 9), 10, 100).capped());
        ReturnCore.Day free = day(request, 0, market(100, 900, 1000, 9), 10, 10_000);
        assertFalse(free.capped());
        assertEquals(250.0, free.orderUsd(), DELTA);
        assertEquals(0.0, day(request, 0, market(100, 900, 1000, 9), 10, 0).orderUsd(), DELTA);
    }

    @Test
    @DisplayName("Symétrie achat immédiat : écart = min·V − P, même rythme")
    void immediateBuySymmetry() {
        ReturnCore.Request request = ReturnCore.Request.immediate(ReturnDirection.BUY, 40, 70);
        assertEquals(300.0, ReturnCore.bandGapUsd(ReturnDirection.BUY, 40, 70, 100, 1000), DELTA);
        double assets = 100;
        List<Double> orders = new ArrayList<>();
        for (int day = 0; day < 6; day++) {
            ReturnCore.Day d = day(request, 0, market(100, assets, 1000, assets / 100), 10, 100);
            orders.add(d.orderUsd());
            assets += d.orderUsd();
        }
        assertOrders(orders, 100.0, 100.0, 50.0, 30.0, 20.0, 0.0);
        assertEquals(ReturnStatus.DONE, day(request, 1, market(100, assets, 1000, assets / 100), 10, 100).status());
    }

    @Test
    @DisplayName("Prix limite (vente) : goalQty = borne·(cash0 + q·X)/X, cible interpolée vers X")
    void limitSell() {
        // 10 unités à P0 = 100, X = 80 (-20 %), pas de cash, bande 0-50 %
        List<ReturnCore.Leg> legs = ReturnCore.limitLegs(ReturnDirection.SELL, 50, 20, Map.of(BTC, new double[]{100, 10}), 0, 0);
        assertEquals(80.0, legs.getFirst().limitPrice(), DELTA);
        assertEquals(5.0, legs.getFirst().goalQty(), DELTA);
        ReturnCore.Request request = limitSell(50, 10, legs.getFirst().goalQty());

        ReturnCore.Day atStart = day(request, 0, market(100, 1000, 1000, 10), 25, 1000);
        assertEquals(0.0, atStart.progress().get(BTC), DELTA);
        assertEquals(0.0, atStart.orderUsd(), DELTA);

        // prix 90 : f = 0,5, cible 7,5, écart 2,5 x 90 = 225, ordre = min(1000, 225, max(112,5 ; marge 0,25 x 0,5 x 900 = 112,5))
        ReturnCore.Day half = day(request, 0, market(90, 900, 900, 10), 25, 1000);
        assertEquals(0.5, half.progress().get(BTC), DELTA);
        assertEquals(7.5, half.targetQty().get(BTC), DELTA);
        assertEquals(225.0, half.gapUsd(), DELTA);
        assertEquals(112.5, half.orderUsd(), DELTA);

        ReturnCore.Day atLimit = day(request, 0, market(80, 800, 800, 10), 25, 1000);
        assertEquals(1.0, atLimit.progress().get(BTC), DELTA);
        assertEquals(5.0, atLimit.targetQty().get(BTC), DELTA);
        assertEquals(1.0, day(request, 0, market(60, 600, 600, 10), 25, 1000).progress().get(BTC), DELTA);
    }

    @Test
    @DisplayName("Cliquet : un prix qui revient ne reprend rien (fMax conservé, cible inchangée)")
    void ratchet() {
        ReturnCore.Request request = limitSell(50, 10, 5);
        ReturnCore.Day down = day(request, 0, market(90, 900, 900, 10), 25, 1000);
        assertEquals(0.5, down.fMax().get(BTC), DELTA);
        // le prix remonte à 95 (f = 0,25) : fMax reste 0,5, cible 7,5 ; position déjà ramenée à 8 => écart 0,5 x 95
        ReturnCore.Day back = day(request, down.fMax().get(BTC), market(95, 760, 950, 8), 25, 1000);
        assertEquals(0.25, back.progress().get(BTC), DELTA);
        assertEquals(0.5, back.fMax().get(BTC), DELTA);
        assertEquals(7.5, back.targetQty().get(BTC), DELTA);
        assertEquals(47.5, back.gapUsd(), DELTA);
        // position déjà sous la cible : rien n'est racheté, aucun ordre
        ReturnCore.Day under = day(request, 0.5, market(95, 665, 950, 7), 25, 1000);
        assertEquals(0.0, under.gapUsd(), DELTA);
        assertEquals(0.0, under.orderUsd(), DELTA);
    }

    @Test
    @DisplayName("Prix qui chute : l'exposition revient seule dans la bande => DONE sans ordre, fMax = 1")
    void priceCrash() {
        ReturnCore.Request request = limitSell(50, 5, 2);
        // 5 unités à 100 + 500 de cash (50 %), le prix tombe à 40 : exposition 200/700 = 28,6 % <= 50 %
        ReturnCore.Day d = day(request, 0, market(40, 200, 700, 5), 25, 1000);
        assertEquals(ReturnStatus.DONE, d.status());
        assertEquals(1.0, d.fMax().get(BTC), DELTA);
        assertEquals(0.0, d.orderUsd(), DELTA);
    }

    @Test
    @DisplayName("Prix limite : l'ordre ne dépasse jamais l'écart réel à la borne")
    void limitNeverOvershootsBand() {
        ReturnCore.Request request = limitSell(50, 10, 1.0);
        // cible de quantité très basse (goalQty 1) mais exposition à 52 % seulement : écart réel 20 USD (P 520, V 1000)
        ReturnCore.Day d = day(request, 1.0, market(52, 520, 1000, 10), 25, 1000);
        assertEquals(20.0, d.gapUsd(), DELTA);
        assertEquals(20.0, d.orderUsd(), DELTA);
    }

    @Test
    @DisplayName("Prix limite (achat) : X au-dessus, goalQty symétrique, cliquet, borne min")
    void limitBuySymmetry() {
        // 2 unités à P0 = 100, 800 de cash (V = 1000), bande 40-70 %, X = +20 % = 120 : V(X) = 800 + 240 = 1040, goal = 0,4 x 1040 / 120
        ReturnCore.Leg leg = ReturnCore.limitLegs(ReturnDirection.BUY, 40, 20, Map.of(BTC, new double[]{100, 2}), 800, 0).getFirst();
        assertEquals(120.0, leg.limitPrice(), DELTA);
        assertEquals(0.4 * 1040 / 120, leg.goalQty(), DELTA);
        assertTrue(leg.goalQty() > 2);
        ReturnCore.Request request = ReturnCore.Request.limit(ReturnDirection.BUY, 40, 70, leg);
        assertEquals(0.0, ReturnCore.progress(ReturnDirection.BUY, leg, 100), DELTA);
        assertEquals(0.5, ReturnCore.progress(ReturnDirection.BUY, leg, 110), DELTA);
        assertEquals(1.0, ReturnCore.progress(ReturnDirection.BUY, leg, 130), DELTA);
        assertEquals(0.0, ReturnCore.progress(ReturnDirection.BUY, leg, 90), DELTA);
        ReturnCore.Day d = day(request, 0, market(110, 220, 1020, 2), 25, 1000);
        double target = 2 + 0.5 * (leg.goalQty() - 2);
        assertEquals(target, d.targetQty().get(BTC), DELTA);
        assertEquals((target - 2) * 110, d.gapUsd(), DELTA);
        // cliquet : le prix retombe, fMax conservé
        assertEquals(0.5, day(request, d.fMax().get(BTC), market(100, 200, 1000, 2), 25, 1000).fMax().get(BTC), DELTA);
    }

    @Test
    @DisplayName("Prix limite multi-actifs : X en % par actif, valeur cible répartie au prorata de la valeur de départ")
    void limitMultiAssets() {
        // BTC 5 x 100 = 500, ETH 10 x 20 = 200, cash 300 (V = 1000, P = 700), bande 0-50 %, X = -20 %
        Map<String, double[]> holdings = new LinkedHashMap<>();
        holdings.put(BTC, new double[]{100, 5});
        holdings.put(ETH, new double[]{20, 10});
        List<ReturnCore.Leg> legs = ReturnCore.limitLegs(ReturnDirection.SELL, 50, 20, holdings, 300, 0);
        // V(X) = 300 + 0,8 x 700 = 860 ; cible actifs = 430 ; BTC 5/7, ETH 2/7
        assertEquals(430.0 * 5 / 7 / 80, legs.getFirst().goalQty(), DELTA);
        assertEquals(430.0 * 2 / 7 / 16, legs.getLast().goalQty(), DELTA);
        // à X pour les deux actifs, l'exposition vaut la borne
        double assetsAtX = legs.getFirst().goalQty() * 80 + legs.getLast().goalQty() * 16;
        assertEquals(0.5, assetsAtX / 860, DELTA);
        // ordre mono-wallet : écarts de quantité des deux actifs additionnés
        ReturnCore.Request request = new ReturnCore.Request(ReturnDirection.SELL, ReturnMode.LIMIT_PRICE, 0, 50, legs);
        ReturnCore.Market market = new ReturnCore.Market(700, 1000, Map.of(BTC, new ReturnCore.Quote(100, 5), ETH, new ReturnCore.Quote(20, 10)));
        ReturnCore.Day d = ReturnCore.compute(request, Map.of(), market, 25, 1000);
        assertEquals(0.0, d.orderUsd(), DELTA); // f = 0 partout : cible = quantités de départ
        ReturnCore.Market half = new ReturnCore.Market(630, 930, Map.of(BTC, new ReturnCore.Quote(90, 5), ETH, new ReturnCore.Quote(18, 10)));
        ReturnCore.Day dHalf = ReturnCore.compute(request, Map.of(), half, 25, 1000);
        assertEquals(0.5, dHalf.progress().get(BTC), DELTA);
        assertEquals(0.5, dHalf.progress().get(ETH), DELTA);
        assertTrue(dHalf.gapUsd() > 0);
        assertTrue(dHalf.orderUsd() > 0);
    }

    @Test
    @DisplayName("Prix limite = P0 (0 %) : régulation immédiate")
    void limitEqualsStartIsImmediate() {
        ReturnCore.Leg leg = ReturnCore.limitLegs(ReturnDirection.SELL, 40, 0, Map.of(BTC, new double[]{100, 9}), 100, 0).getFirst();
        assertEquals(100.0, leg.limitPrice(), DELTA);
        assertEquals(1.0, ReturnCore.progress(ReturnDirection.SELL, leg, 100), DELTA);
    }

    @Test
    @DisplayName("Prix limite du mauvais côté => demande refusée")
    void invalidLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> ReturnCore.Request.limit(ReturnDirection.SELL, 0, 50, new ReturnCore.Leg(BTC, 100, 110, 10, 5)));
        assertThrows(IllegalArgumentException.class,
                () -> ReturnCore.Request.limit(ReturnDirection.BUY, 0, 50, new ReturnCore.Leg(BTC, 100, 90, 10, 5)));
        assertThrows(IllegalArgumentException.class, () -> ReturnCore.Request.immediate(ReturnDirection.SELL, 50, 40));
    }

    @Test
    @DisplayName("Bande élargie : exposition dans la nouvelle bande => DONE ; changement de bande => ancienne demande à annuler")
    void bandWidenedAndChanged() {
        ReturnCore.Request request = ReturnCore.Request.immediate(ReturnDirection.SELL, 10, 40);
        assertEquals(ReturnStatus.ACTIVE, day(request, 0, market(100, 450, 1000, 4.5), 10, 100).status());
        assertTrue(ReturnCore.bandChanged(request, 10, 50));
        assertTrue(ReturnCore.bandChanged(request, 5, 40));
        assertFalse(ReturnCore.bandChanged(request, 10, 40));
        ReturnCore.Request widened = ReturnCore.Request.immediate(ReturnDirection.SELL, 10, 50);
        assertEquals(ReturnStatus.DONE, day(widened, 0, market(100, 450, 1000, 4.5), 10, 100).status());
    }

    @Test
    @DisplayName("Prorata multi-liens : au prorata de la valeur tradable, ordre de service conservé, vente bornée à la valeur du lien")
    void prorate() {
        Map<String, Double> weights = new LinkedHashMap<>();
        weights.put("lien-1", 600.0);
        weights.put("lien-2", 300.0);
        weights.put("lien-3", 100.0);
        Map<String, Double> shares = ReturnCore.prorate(100.0, weights, true);
        assertEquals(List.of("lien-1", "lien-2", "lien-3"), List.copyOf(shares.keySet()));
        assertEquals(60.0, shares.get("lien-1"), DELTA);
        assertEquals(30.0, shares.get("lien-2"), DELTA);
        assertEquals(10.0, shares.get("lien-3"), DELTA);
        Map<String, Double> capped = ReturnCore.prorate(2000.0, weights, true);
        assertEquals(600.0, capped.get("lien-1"), DELTA);
        assertEquals(100.0, capped.get("lien-3"), DELTA);
        assertEquals(1200.0, ReturnCore.prorate(2000.0, weights, false).get("lien-1"), DELTA);
        assertEquals(0.0, ReturnCore.prorate(100.0, Map.of("a", 0.0), true).get("a"), DELTA);
    }

    @Test
    @DisplayName("Arbitrage avec le signal : sens opposé => retour prioritaire (signal inverse noté), même sens => max sans cumul")
    void resolveWithSignal() {
        ReturnCore.Resolution opposite = ReturnCore.resolve(ReturnDirection.SELL, 80, RainbowLiveAction.BUY, 500);
        assertTrue(opposite.fromReturn());
        assertTrue(opposite.signalOpposite());
        assertEquals(RainbowLiveAction.SELL, opposite.action());
        assertEquals(80.0, opposite.amountUsd(), DELTA);

        ReturnCore.Resolution sameSignalBigger = ReturnCore.resolve(ReturnDirection.SELL, 80, RainbowLiveAction.SELL, 120);
        assertFalse(sameSignalBigger.fromReturn());
        assertFalse(sameSignalBigger.signalOpposite());
        assertEquals(120.0, sameSignalBigger.amountUsd(), DELTA);

        ReturnCore.Resolution sameReturnBigger = ReturnCore.resolve(ReturnDirection.BUY, 80, RainbowLiveAction.BUY, 30);
        assertTrue(sameReturnBigger.fromReturn());
        assertEquals(80.0, sameReturnBigger.amountUsd(), DELTA);

        ReturnCore.Resolution noSignal = ReturnCore.resolve(ReturnDirection.SELL, 80, RainbowLiveAction.NONE, 0);
        assertTrue(noSignal.fromReturn());
        assertFalse(noSignal.signalOpposite());

        ReturnCore.Resolution noReturn = ReturnCore.resolve(ReturnDirection.SELL, 0, RainbowLiveAction.BUY, 40);
        assertFalse(noReturn.fromReturn());
        assertEquals(RainbowLiveAction.BUY, noReturn.action());
        assertEquals(40.0, noReturn.amountUsd(), DELTA);
    }

    @Test
    @DisplayName("Petits montants : lien sous le seuil exclu du prorata, parts plafonnées, aucun éligible signalé, seuil 0 = prorate seul")
    void splitSmallAmounts() {
        Map<String, Double> weights = new LinkedHashMap<>();
        weights.put("a", 60.0);
        weights.put("b", 10.0);
        weights.put("c", 40.0);
        ReturnCore.Split<String> split = ReturnCore.split(20.0, weights, true, 25.0, 30.0);
        assertEquals(List.of("a", "c"), new ArrayList<>(split.shares().keySet()));
        assertEquals(12.0, split.shares().get("a"), 1e-9);
        assertEquals(8.0, split.shares().get("c"), 1e-9);
        assertEquals(Map.of("b", 10.0), split.excluded());
        assertFalse(split.noEligible());
        assertEquals(10.0, ReturnCore.split(20.0, weights, true, 25.0, 10.0).shares().get("a"), 1e-9); // plafond d'ordre
        assertTrue(ReturnCore.split(20.0, Map.of("a", 5.0), true, 25.0, 30.0).noEligible());
        assertEquals(ReturnCore.prorate(20.0, weights, true), ReturnCore.split(20.0, weights, true, 0.0, 1e9).shares());
        assertEquals(ReturnCore.prorate(20.0, weights, true), ReturnCore.split(20.0, weights, true, 10.0, 1e9).shares()); // tous ≥ seuil
        assertFalse(ReturnCore.split(20.0, Map.<String, Double>of(), true, 25.0, 30.0).noEligible());
    }
}
