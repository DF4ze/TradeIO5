package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import fr.ses10doigts.tradeIO5.repository.dca.bench.ReturnRequestDayRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({ReturnRequestService.class, ReturnRequestServiceTest.ClockConfig.class})
@DisplayName("Retour dans la bande : service des demandes (état idempotent, jamais supprimé)")
class ReturnRequestServiceTest {

    private static final LocalDate D1 = LocalDate.of(2026, 9, 1);
    private static final Long USER = 1L;
    private static final Long WALLET = 7L;
    private static final Map<Long, ReturnRequestService.LinkRef> LINKS = Map.of(11L, new ReturnRequestService.LinkRef(WALLET, "BTC", 100.0));
    private static final Map<String, Double> CLOSES = Map.of("BTC", 100.0);

    @TestConfiguration
    static class ClockConfig {
        @Bean
        DomainClock domainClock() {
            return new FixedDomainClock(Instant.parse("2026-09-01T23:55:00Z"));
        }
    }

    @Autowired private ReturnRequestService service;
    @Autowired private ReturnRequestDayRepository days;

    private static PortfolioReading reading(double cash, double btc) {
        return new PortfolioReading(cash, Map.of("BTC", btc), Instant.EPOCH, PortfolioStatus.OK, WALLET);
    }

    private static ReturnRequestService.Holdings holdings(PortfolioReading reading, Map<String, Double> closes) {
        double assets = reading.quantity("BTC") * closes.get("BTC");
        return new ReturnRequestService.Holdings(assets, assets + reading.cash(), Map.of(WALLET, reading));
    }

    private ReturnRequestService.DayPlan plan(LocalDate day, double bandMin, double bandMax, PortfolioReading reading, double dayCap) {
        return service.planDay(USER, day, bandMin, bandMax, holdings(reading, CLOSES), CLOSES, LINKS, 10.0, dayCap, 30.0, 0.0);
    }

    private static final Map<Long, ReturnRequestService.LinkRef> TWO_LINKS = new java.util.LinkedHashMap<>();

    static {
        TWO_LINKS.put(11L, new ReturnRequestService.LinkRef(WALLET, "BTC", 90.0)); // 117 USD tradable
        TWO_LINKS.put(12L, new ReturnRequestService.LinkRef(WALLET, "BTC", 10.0)); // 13 USD tradable
    }

    private ReturnRequestService.DayPlan planTwo(LocalDate day, double minLinkValue) {
        return service.planDay(USER, day, 0, 30, holdings(reading(100, 1.3), CLOSES), CLOSES, TWO_LINKS, 10.0, 100, 30.0, minLinkValue);
    }

    @Test
    @DisplayName("Une seule demande ACTIVE par utilisateur ; validation des entrées")
    void oneActivePerUser() {
        service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1);
        assertThrows(IllegalStateException.class,
                () -> service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1));
        service.create(2L, ReturnDirection.BUY, ReturnMode.IMMEDIATE, null, 20, 50, D1);
        assertThrows(IllegalArgumentException.class,
                () -> service.create(3L, ReturnDirection.SELL, ReturnMode.LIMIT_PRICE, null, 0, 30, D1));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(3L, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 40, 30, D1));
    }

    @Test
    @DisplayName("Jour calculé : ordre plafonné, journal inséré une fois ; recalcul du même jour = même ordre, aucune écriture de plus")
    void dayIsIdempotent() {
        service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1);
        ReturnRequestService.DayPlan first = plan(D1, 0, 30, reading(100, 1.3), 100);
        assertEquals(30.0, first.totalUsd(), 1e-9);
        assertEquals(1, days.count());
        ReturnRequestService.DayPlan again = plan(D1, 0, 30, reading(100, 1.3), 100);
        assertEquals(first.totalUsd(), again.totalUsd(), 1e-9);
        assertEquals(1, days.count());
        assertEquals(ReturnStatus.ACTIVE, service.active(USER).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Plafond du jour restant : l'ordre du wallet ne le dépasse pas")
    void dayCapBinds() {
        service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1);
        assertEquals(12.0, plan(D1, 0, 30, reading(100, 1.3), 12).totalUsd(), 1e-9);
    }

    @Test
    @DisplayName("Bande changée : CANCELLED ; exposition dans la bande : DONE ; pas encore démarrée : aucun calcul ; demande jamais supprimée")
    void statuses() {
        ReturnRequest changed = service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1);
        assertNull(plan(D1, 0, 40, reading(100, 1.3), 100));
        assertEquals(ReturnStatus.CANCELLED, service.historyOf(USER).getFirst().getStatus());
        assertEquals(ReturnStatus.CANCELLED, changed.getStatus());
        assertNotNull(changed.getEndedAt());

        service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1.plusDays(5));
        assertNull(plan(D1, 0, 30, reading(100, 1.3), 100)); // avant le jour de départ
        assertEquals(ReturnStatus.ACTIVE, service.active(USER).orElseThrow().getStatus());
        assertNull(plan(D1.plusDays(5), 0, 30, reading(1000, 0.2), 100)); // 20 / 1020 : dans la bande
        assertEquals(2, service.historyOf(USER).size());
        assertTrue(service.historyOf(USER).stream().anyMatch(r -> r.getStatus() == ReturnStatus.DONE));
        assertTrue(service.active(USER).isEmpty());
    }

    @Test
    @DisplayName("Prix limite : jambes figées au premier jour (JSON) puis réutilisées ; cliquet conservé d'un jour à l'autre")
    void limitFreezesLegsAndRatchets() {
        ReturnRequest request = service.create(USER, ReturnDirection.SELL, ReturnMode.LIMIT_PRICE, 20.0, 0, 30, D1);
        plan(D1, 0, 30, reading(100, 1.3), 100); // jour de départ : prix = P0 → avancement 0
        assertNotNull(service.historyOf(USER).getFirst().getLegsJson());
        String legs = service.historyOf(USER).getFirst().getLegsJson();
        // le prix baisse de 10 % : avancement 0,5 → cliquet fMax = 0,5 mémorisé
        service.planDay(USER, D1.plusDays(1), 0, 30, holdings(reading(100, 1.3), Map.of("BTC", 90.0)), Map.of("BTC", 90.0), LINKS, 10.0, 100, 30, 0.0);
        assertEquals(legs, service.historyOf(USER).getFirst().getLegsJson());
        assertEquals(2, service.daysOf(request.getId()).size());
        assertTrue(service.daysOf(request.getId()).get(1).getFmaxJson().contains("0.5"));
        assertFalse(service.daysOf(request.getId()).get(0).getFmaxJson().contains("0.5"));
    }

    @Test
    @DisplayName("Petits montants : lien sous le seuil exclu, prorata sur les éligibles (même split que le rejeu), journal des exclus")
    void smallLinkExcluded() {
        service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1);
        ReturnRequestService.DayPlan plan = planTwo(D1, 25.0);
        assertEquals(java.util.Set.of(11L), plan.orders().keySet());
        ReturnCore.LinkOrder order = plan.orders().get(11L);
        double walletOrder = ((Number) order.info().get("walletOrderUsd")).doubleValue();
        ReturnCore.Split<Long> expected = ReturnCore.split(walletOrder, Map.of(11L, 117.0, 12L, 13.0), true, 25.0, 30.0);
        assertEquals(expected.shares().get(11L), order.usd(), 1e-9);
        assertEquals(25.0, ((Number) order.info().get("minLinkValueUsd")).doubleValue(), 0.0);
        Map<?, ?> excluded = (Map<?, ?>) order.info().get("excludedLinks");
        assertEquals(java.util.Set.of(12L), excluded.keySet());
        assertEquals(13.0, ((Number) excluded.get(12L)).doubleValue(), 1e-9);
        assertEquals(order.usd(), plan.totalUsd(), 1e-9);
    }

    @Test
    @DisplayName("Non-régression : seuil nul ou tous liens au-dessus du seuil ⇒ ordres et journal identiques (aucune clé de seuil)")
    void thresholdBelowAllLinksIsIdentical() {
        service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1);
        ReturnRequestService.DayPlan off = planTwo(D1, 0.0);
        ReturnRequestService.DayPlan below = planTwo(D1, 10.0);
        assertEquals(java.util.Set.of(11L, 12L), off.orders().keySet());
        assertEquals(off.totalUsd(), below.totalUsd(), 0.0);
        off.orders().forEach((id, o) -> {
            assertEquals(o.usd(), below.orders().get(id).usd(), 0.0);
            assertEquals(o.info(), below.orders().get(id).info());
            assertFalse(o.info().containsKey("excludedLinks"));
            assertFalse(o.info().containsKey("minLinkValueUsd"));
        });
    }

    @Test
    @DisplayName("Aucun lien éligible : demande CANCELLED (NO_ELIGIBLE_LINK), aucun ordre, aucun jour journalisé")
    void noEligibleLinkCancels() {
        ReturnRequest request = service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1);
        assertNull(planTwo(D1, 200.0));
        assertEquals(ReturnStatus.CANCELLED, request.getStatus());
        assertEquals(ReturnRequestService.END_NO_ELIGIBLE_LINK, request.getEndReason());
        assertEquals(0, days.count());
        assertTrue(service.active(USER).isEmpty());
    }

    @Test
    @DisplayName("Jour déjà journalisé (rejeu) : le seuil n'annule pas la demande")
    void replayedDayIsNotCancelled() {
        service.create(USER, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, D1);
        planTwo(D1, 0.0);
        assertNull(planTwo(D1, 200.0));
        assertEquals(ReturnStatus.ACTIVE, service.active(USER).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Achat : un wallet sans cash est écarté et chaque part est bornée au cash de son wallet")
    void buyBoundByWalletCash() {
        service.create(USER, ReturnDirection.BUY, ReturnMode.IMMEDIATE, null, 70, 90, D1);
        Map<Long, ReturnRequestService.LinkRef> links = new java.util.LinkedHashMap<>();
        links.put(11L, new ReturnRequestService.LinkRef(WALLET, "BTC", 100.0));
        links.put(12L, new ReturnRequestService.LinkRef(8L, "BTC", 100.0));
        PortfolioReading rich = new PortfolioReading(5, Map.of("BTC", 1.0), Instant.EPOCH, PortfolioStatus.OK, WALLET);
        PortfolioReading broke = new PortfolioReading(0, Map.of("BTC", 1.0), Instant.EPOCH, PortfolioStatus.OK, 8L);
        ReturnRequestService.DayPlan plan = service.planDay(USER, D1, 70, 90,
                new ReturnRequestService.Holdings(200, 1000, Map.of(WALLET, rich, 8L, broke)), CLOSES, links, 10.0, 100, 30.0, 0.0);
        assertEquals(java.util.Set.of(11L), plan.orders().keySet());
        assertEquals(5.0, plan.totalUsd(), 1e-9);
    }
}
