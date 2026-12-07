package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.model.entity.execution.ExecutionControl;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.model.entity.portfolio.PortfolioSnapshot;
import fr.ses10doigts.tradeIO5.model.entity.portfolio.PortfolioSnapshotAsset;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.portfolio.PortfolioSnapshotRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.modulation.RainbowModulationControlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Retour dans la bande : aperçu et création (lecture du dernier instantané)")
class ReturnPreviewServiceTest {

    private static final long WALLET = 7L;
    private final PortfolioSnapshotRepository snapshots = mock(PortfolioSnapshotRepository.class);
    private final RainbowLiveBindingRepository bindings = mock(RainbowLiveBindingRepository.class);
    private final UserTradingSettingsService settings = mock(UserTradingSettingsService.class);
    private final RainbowModulationControlService modulation = mock(RainbowModulationControlService.class);
    private final ExecutionControlService control = mock(ExecutionControlService.class);
    private final ReturnRequestService requests = mock(ReturnRequestService.class);
    private final DomainClock clock = mock(DomainClock.class);
    private final ReturnPreviewService service = new ReturnPreviewService(snapshots, bindings, settings, modulation, control, requests, clock);
    private final User user = User.builder().id(1L).build();
    private ExecutionControl exec;

    @BeforeEach
    void setUp() {
        exec = ExecutionControl.initial(Instant.EPOCH);
        exec.setKillSwitch(false);
        exec.setReturnEnabled(true);
        exec.setAbsoluteMaxOrderUsd(BigDecimal.valueOf(30));
        exec.setAbsoluteMaxDayUsd(BigDecimal.valueOf(100));
        when(control.current()).thenAnswer(i -> exec);
        when(modulation.current()).thenReturn(RainbowModulationControl.defaults(Instant.EPOCH, null));
        when(settings.effectiveSettings(any())).thenReturn(new ModulationSettings(0, 30, 1.0, 0.0));
        when(clock.now()).thenReturn(Instant.parse("2026-12-07T10:00:00Z"));
        when(requests.active(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(bindings.findByUserOrderByPriorityAscAssetSymbolAsc(any())).thenReturn(List.of(link(true)));
        snapshot(600, 400);
    }

    private RainbowLiveBinding link(boolean real) {
        RainbowLiveBinding b = RainbowLiveBinding.builder().user(user).assetSymbol("BTC").wallet(Wallet.builder().id(WALLET).build())
                .executionEnabled(real).simulation(!real).bagPercent(100.0).build();
        if (real) {
            b.setFirstLiveApprovedAt(Instant.EPOCH);
            b.setFirstLiveConfirmedAt(Instant.EPOCH);
        }
        return b;
    }

    private void snapshot(double assets, double cash) {
        PortfolioSnapshot s = PortfolioSnapshot.builder().wallet(Wallet.builder().id(WALLET).build()).status(PortfolioStatus.OK)
                .assetsValue(assets).totalValue(assets + cash).cashUsd(cash).build();
        s.getAssets().add(PortfolioSnapshotAsset.builder().snapshot(s).assetSymbol("BTC").quantity(assets / 60000).price(60000.0)
                .value(assets).build());
        when(snapshots.latestByUser(1L)).thenReturn(List.of(s));
    }

    private ReturnRefusedException refused(ReturnMode mode) {
        return assertThrows(ReturnRefusedException.class, () -> service.preview(user, WALLET, mode, null));
    }

    @Test
    @DisplayName("Immédiat au-dessus du max : vente, ordre plafonné, durée estimée")
    void immediateSell() {
        var p = service.preview(user, WALLET, ReturnMode.IMMEDIATE, null);
        assertEquals(ReturnDirection.SELL, p.direction());
        assertEquals(300.0, p.gapUsd(), 1e-6);
        assertEquals(30.0, p.firstDayUsd(), 1e-6);
        assertTrue(p.capped());
        assertEquals(10, p.estimatedDays());
        assertEquals(300.0, p.estimatedTotalUsd(), 1e-6);
    }

    @Test
    @DisplayName("Sous le min : achat")
    void immediateBuy() {
        when(settings.effectiveSettings(any())).thenReturn(new ModulationSettings(70, 90, 1.0, 0.0));
        assertEquals(ReturnDirection.BUY, service.preview(user, WALLET, ReturnMode.IMMEDIATE, null).direction());
    }

    @Test
    @DisplayName("Prix limite : jambes, aucune durée estimée")
    void limitMode() {
        var p = service.preview(user, WALLET, ReturnMode.LIMIT_PRICE, 10.0);
        assertNull(p.estimatedDays());
        assertEquals(1, p.legs().size());
        assertEquals(54000.0, p.legs().getFirst().limitPrice(), 1e-6);
    }

    @Test
    @DisplayName("Refus : retour coupé, kill switch (création seulement), lien en simulation, bande respectée, déjà actif, instantané absent")
    void refusals() {
        exec.setReturnEnabled(false);
        assertEquals("RETURN_DISABLED", refused(ReturnMode.IMMEDIATE).code());
        exec.setReturnEnabled(true);
        exec.setKillSwitch(true);
        assertTrue(service.preview(user, WALLET, ReturnMode.IMMEDIATE, null).warnings().stream().anyMatch(w -> w.contains("Kill switch")));
        assertEquals("KILL_SWITCH", assertThrows(ReturnRefusedException.class,
                () -> service.create(user, WALLET, ReturnMode.IMMEDIATE, null)).code());
        exec.setKillSwitch(false);
        when(bindings.findByUserOrderByPriorityAscAssetSymbolAsc(any())).thenReturn(List.of(link(false)));
        assertEquals("NO_REAL_LINK", refused(ReturnMode.IMMEDIATE).code());
        when(bindings.findByUserOrderByPriorityAscAssetSymbolAsc(any())).thenReturn(List.of(link(true)));
        when(requests.active(1L, WALLET)).thenReturn(Optional.of(new ReturnRequest()));
        assertEquals("ALREADY_ACTIVE", refused(ReturnMode.IMMEDIATE).code());
        when(requests.active(1L, WALLET)).thenReturn(Optional.empty());
        snapshot(250, 750);
        assertEquals("IN_BAND", refused(ReturnMode.IMMEDIATE).code());
        when(snapshots.latestByUser(1L)).thenReturn(List.of());
        assertEquals("NO_SNAPSHOT", refused(ReturnMode.IMMEDIATE).code());
    }

    @Test
    @DisplayName("Création : bande et sens de l'aperçu, démarrage au jour UTC courant")
    void createUsesPreview() {
        service.create(user, WALLET, ReturnMode.IMMEDIATE, null);
        verify(requests).create(1L, WALLET, ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0.0, 30.0,
                java.time.LocalDate.parse("2026-12-07"));
    }

    @Test
    @DisplayName("Petits montants : liens exclus et seuil listés ; aucun lien éligible ⇒ message explicite et création refusée")
    void smallLinks() {
        RainbowLiveBinding big = link(true);
        big.setId(1L);
        big.setBagPercent(90.0);
        RainbowLiveBinding small = link(true);
        small.setId(2L);
        small.setAssetSymbol("ETH");
        small.setBagPercent(10.0);
        when(bindings.findByUserOrderByPriorityAscAssetSymbolAsc(any())).thenReturn(List.of(big, small));
        snapshot(600, 400); // BTC tradable 540 USD ; ETH : aucune position => 0 USD
        var p = service.preview(user, WALLET, ReturnMode.IMMEDIATE, null);
        assertEquals(25.0, p.minLinkValueUsd(), 0.0);
        assertEquals(List.of("ETH"), p.excludedLinks().stream().map(ReturnPreviewService.ExcludedLink::asset).toList());
        assertFalse(p.noEligibleLink());
        assertEquals(60.0, p.firstDayUsd(), 1e-6); // 2 liens réels : plafond du jour = 2 × 30

        exec.setReturnMinLinkValueUsd(BigDecimal.valueOf(1000)); // plus aucun lien éligible
        var none = service.preview(user, WALLET, ReturnMode.IMMEDIATE, null);
        assertTrue(none.noEligibleLink());
        assertEquals(0.0, none.firstDayUsd(), 0.0);
        assertEquals(2, none.excludedLinks().size());
        assertTrue(none.warnings().stream().anyMatch(w -> w.contains("Aucun lien éligible")));
        assertEquals("NO_ELIGIBLE_LINK", assertThrows(ReturnRefusedException.class,
                () -> service.create(user, WALLET, ReturnMode.IMMEDIATE, null)).code());

        exec.setReturnMinLinkValueUsd(BigDecimal.ZERO); // seuil 0 : aucun filtre
        var off = service.preview(user, WALLET, ReturnMode.IMMEDIATE, null);
        assertTrue(off.excludedLinks().isEmpty());
        assertFalse(off.noEligibleLink());
    }
}
