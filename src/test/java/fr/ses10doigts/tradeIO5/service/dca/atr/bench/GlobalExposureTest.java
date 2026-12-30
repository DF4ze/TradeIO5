package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Exposition globale : tous les wallets, repli sur instantané, achats bloqués")
class GlobalExposureTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 30);

    private static WalletBalance balance(long id, double cash, double btc) {
        return new WalletBalance(Wallet.builder().id(id).build(),
                new PortfolioReading(cash, Map.of("BTC", btc), Instant.EPOCH, PortfolioStatus.OK, id), false);
    }

    private static WalletBalance unreadable(long id) {
        return new WalletBalance(Wallet.builder().id(id).build(), PortfolioReading.unavailable(id, Instant.EPOCH), false);
    }

    private static WalletBalance empty(long id) {
        return new WalletBalance(Wallet.builder().id(id).build(),
                new PortfolioReading(0, Map.of(), Instant.EPOCH, PortfolioStatus.OK, id), true);
    }

    private static GlobalExposure of(Map<Long, GlobalExposure.Fallback> fallbacks, WalletBalance... balances) {
        return GlobalExposure.of(1L, List.of(balances), fallbacks, DAY, (asset, balance) -> 100.0);
    }

    @Test
    @DisplayName("Somme des wallets : actifs ÷ (actifs + cash)")
    void sum() {
        ExposureLedger ledger = of(Map.of(), balance(1, 100, 1), balance(2, 700, 1)).ledger();
        assertEquals(200.0, ledger.assetsValue(), 1e-9);
        assertEquals(1000.0, ledger.totalValue(), 1e-9);
    }

    @Test
    @DisplayName("Illisible : instantané de 2 jours max repris, plus vieux ou absent => achats bloqués")
    void unreadableWallet() {
        GlobalExposure recent = of(Map.of(2L, new GlobalExposure.Fallback(DAY.minusDays(2), 300, 100)),
                balance(1, 500, 1), unreadable(2));
        assertEquals(200.0, recent.ledger().assetsValue(), 1e-9);
        assertEquals(1000.0, recent.ledger().totalValue(), 1e-9);
        assertFalse(recent.readings().containsKey(2L));
        assertTrue(of(Map.of(2L, new GlobalExposure.Fallback(DAY.minusDays(3), 300, 100)), balance(1, 500, 1), unreadable(2))
                .ledger().isBuyBlocked());
        assertTrue(of(Map.of(), balance(1, 500, 1), unreadable(2)).ledger().isBuyBlocked());
    }

    @Test
    @DisplayName("Réponse vide : comptée 0 si le dernier instantané est nul ou absent, sinon traitée comme illisible")
    void emptyWallet() {
        GlobalExposure zero = of(Map.of(), balance(1, 100, 1), empty(2));
        assertEquals(200.0, zero.ledger().totalValue(), 1e-9);
        assertTrue(zero.statuses().get(2L).isOk());
        GlobalExposure suspect = of(Map.of(2L, new GlobalExposure.Fallback(DAY.minusDays(1), 800, 0)), balance(1, 100, 1), empty(2));
        assertEquals(1000.0, suspect.ledger().totalValue(), 1e-9);
        assertFalse(suspect.statuses().get(2L).isOk());
    }

    @Test
    @DisplayName("Actif détenu sans prix : achats bloqués")
    void missingPrice() {
        assertTrue(GlobalExposure.of(1L, List.of(balance(1, 100, 1)), Map.of(), DAY, (a, b) -> null).ledger().isBuyBlocked());
    }
}
