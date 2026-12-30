package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.portfolio.AutonomyDto;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BindingExecutionMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.portfolio.PortfolioSnapshot;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.portfolio.PortfolioSnapshotRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.portfolio.PortfolioQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Dépense de 10 / jour par wallet, paliers 30 / 14 / 7 jours. */
class CashAlertServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 16);

    private final User user = User.builder().id(1L).username("bob").build();
    private final List<RainbowLiveBinding> links = new ArrayList<>();
    private final List<PortfolioSnapshot> read = new ArrayList<>();
    private NotificationService notifications;
    private CashAlertService service;

    @BeforeEach
    void setUp() {
        RainbowLiveBindingRepository bindings = mock(RainbowLiveBindingRepository.class);
        when(bindings.findByUserOrderByPriorityAscAssetSymbolAsc(user)).thenReturn(links);
        PortfolioSnapshotRepository snapshots = mock(PortfolioSnapshotRepository.class);
        when(snapshots.latestByUser(anyLong())).thenReturn(read);
        PortfolioQueryService portfolio = mock(PortfolioQueryService.class);
        when(portfolio.autonomy(eq(user), anyDouble(), anyLong()))
                .thenAnswer(i -> new AutonomyDto(i.getArgument(1), i.<Double>getArgument(1) / 10, 10.0));
        CashAlertSettingService settings = mock(CashAlertSettingService.class);
        when(settings.tiers()).thenReturn(new CashAlertSettingService.Tiers(30, 14, 7));
        notifications = mock(NotificationService.class);
        DomainClock clock = mock(DomainClock.class);
        when(clock.now()).thenReturn(Instant.parse("2026-12-16T23:56:00Z"));
        service = new CashAlertService(mock(UserRepository.class), bindings, snapshots, portfolio, settings, notifications, clock,
                mock(TransactionTemplate.class));
    }

    private void wallet(long id, Double cash) {
        Wallet wallet = Wallet.builder().id(id).name("w" + id).build();
        RainbowLiveBinding binding = mock(RainbowLiveBinding.class);
        when(binding.executionMode()).thenReturn(BindingExecutionMode.SIMULATION);
        when(binding.getWallet()).thenReturn(wallet);
        links.add(binding);
        if (cash != null) {
            read.add(PortfolioSnapshot.builder().wallet(wallet).day(DAY).status(PortfolioStatus.OK).cashUsd(cash).build());
        }
    }

    private Notification open(String key, String createdAt) {
        Notification n = Notification.builder().type(NotificationType.CASH_LOW).dedupKey(key).createdAt(Instant.parse(createdAt)).build();
        when(notifications.openOf(user, NotificationType.CASH_LOW)).thenReturn(List.of(n));
        return n;
    }

    private NotificationEvent published() {
        ArgumentCaptor<NotificationEvent> event = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(notifications).publish(eq(user), event.capture());
        return event.getValue();
    }

    @Test
    void plusieursWalletsUnSeulMessageSansMontantEnTete() {
        wallet(1, 30.0);
        wallet(2, 0.0);
        wallet(3, 500.0);
        service.evaluate(user, DAY);
        NotificationEvent event = published();
        assertEquals("CASH_LOW:1@7,2@7", event.dedupKey());
        String head = event.message().lines().findFirst().orElseThrow();
        assertTrue(head.contains("w1 3 j") && head.contains("w2 0 j"));
        assertFalse(head.contains("USDC"));
        assertTrue(event.message().contains("virement manuel) : w3 500 USDC"));
    }

    @Test
    void pasDeRappelAvantSeptJours() {
        wallet(1, 30.0);
        open("CASH_LOW:1@7", "2026-12-10T23:56:00Z");
        service.evaluate(user, DAY);
        verify(notifications, never()).publish(any(), any());
        verify(notifications, never()).clear(any());
    }

    @Test
    void rappelAuSeptiemeJour() {
        wallet(1, 30.0);
        Notification n = open("CASH_LOW:1@7", "2026-12-09T23:56:00Z");
        service.evaluate(user, DAY);
        verify(notifications).clear(n);
        assertEquals("CASH_LOW:1@7", published().dedupKey());
    }

    @Test
    void nouveauWalletSousLeSeuilAlerteImmediatement() {
        wallet(1, 30.0);
        wallet(2, 0.0);
        open("CASH_LOW:1@7", "2026-12-15T23:56:00Z");
        service.evaluate(user, DAY);
        assertEquals("CASH_LOW:1@7,2@7", published().dedupKey());
    }

    @Test
    void margeDeSortie() {
        wallet(1, 75.0);
        open("CASH_LOW:1@7", "2026-12-15T23:56:00Z");
        service.evaluate(user, DAY);
        verify(notifications, never()).clear(any());
        read.getFirst().setCashUsd(310.0);
        service.evaluate(user, DAY);
        verify(notifications).clear(any());
    }

    @Test
    void palierPlusUrgentAlerteImmediatement() {
        wallet(1, 100.0);
        open("CASH_LOW:1@30", "2026-12-15T23:56:00Z");
        service.evaluate(user, DAY);
        assertEquals("CASH_LOW:1@14", published().dedupKey());
    }

    @Test
    void retourAUnPalierPlusLargeSansNouvelleRemise() {
        wallet(1, 200.0);
        Notification n = open("CASH_LOW:1@7", "2026-12-15T23:56:00Z");
        service.evaluate(user, DAY);
        verify(notifications).amend(eq(n), eq("CASH_LOW:1@30"), any());
        verify(notifications, never()).publish(any(), any());
    }

    @Test
    void walletIllisibleNOuvreNiNeClot() {
        wallet(1, null);
        service.evaluate(user, DAY);
        open("CASH_LOW:1@7", "2026-12-01T23:56:00Z");
        service.evaluate(user, DAY);
        verify(notifications, never()).publish(any(), any());
        verify(notifications, never()).clear(any());
    }
}
