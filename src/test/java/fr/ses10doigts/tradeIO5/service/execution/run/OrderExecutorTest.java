package fr.ses10doigts.tradeIO5.service.execution.run;

import fr.ses10doigts.tradeIO5.service.market.instrument.ExecutionDefaults;
import fr.ses10doigts.tradeIO5.model.entity.execution.TransitStock;
import fr.ses10doigts.tradeIO5.repository.execution.TransitStockRepository;
import fr.ses10doigts.tradeIO5.model.dto.execution.InstrumentInfo;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowAtrConfig;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.AssetAffectation;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveRun;
import fr.ses10doigts.tradeIO5.model.entity.exchange.ApiCredential;
import fr.ses10doigts.tradeIO5.model.entity.exchange.WebProvider;
import fr.ses10doigts.tradeIO5.model.entity.execution.ExecutionControl;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlan;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlanAsset;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderStep;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepOrderType;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepSide;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.model.enumerate.WalletSource;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.repository.WalletRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveRunRepository;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderStepRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.BindingCheckStatus;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionSettings;
import fr.ses10doigts.tradeIO5.service.execution.credential.TradeCredentialResolver;
import fr.ses10doigts.tradeIO5.service.execution.exchange.FakeSpotExchange;
import fr.ses10doigts.tradeIO5.service.execution.exchange.FakeSpotExchange.Mode;
import fr.ses10doigts.tradeIO5.service.execution.exchange.SpotOrderPort;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import fr.ses10doigts.tradeIO5.service.market.instrument.FeeTest;
import fr.ses10doigts.tradeIO5.service.market.instrument.InstrumentCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("OrderExecutor sur FakeSpotExchange : modes, portes, plafonds, chaîne, kill switch en cours d'exécution")
class OrderExecutorTest {

    private static final Instant NOW = Instant.parse("2026-10-10T00:00:00Z");
    private static final LocalDate DAY = LocalDate.of(2026, 10, 9);

    private final FakeSpotExchange exchange = new FakeSpotExchange();
    private SpotOrderRouter router = new SpotOrderRouter(List.of(exchange));
    private final User user = User.builder().id(1L).build();
    private final ExecutionControl control = ExecutionControl.initial(NOW);
    private final Map<Long, RainbowLiveOrderStep> stepsById = new HashMap<>();
    /** Clé {@code actif@walletId}. */
    private final Map<String, RainbowLiveBinding> bindingsByAsset = new HashMap<>();
    private final Map<Long, Wallet> walletsById = new HashMap<>();
    private final WebProvider okx = WebProvider.builder().code(WebProviderCode.OKX).apiBaseUrl("http://unused").build();
    private final InstrumentInfo btcUsdc = new InstrumentInfo("BTC-USDC", "BTC", "USDC", new BigDecimal("0.00001"),
            new BigDecimal("0.00000001"), new BigDecimal("0.1"));
    private final InstrumentInfo ethUsdc = new InstrumentInfo("ETH-USDC", "ETH", "USDC", new BigDecimal("0.0001"),
            new BigDecimal("0.00000001"), new BigDecimal("0.01"));

    private final InstrumentInfo paxgBtc = new InstrumentInfo("PAXG-BTC", "PAXG", "BTC", new BigDecimal("0.0001"),
            new BigDecimal("0.0001"), new BigDecimal("0.00001"));

    private RainbowLiveOrderPlanRepository plans;
    private RainbowLiveOrderStepRepository steps;
    private TradeCredentialResolver credentials;
    private TransitStockRepository transitRepo;
    private final fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService preferences =
            mock(fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService.class);
    private StepRequoter requoter;
    private UserRepository users;
    private RainbowLiveOrderPlan plan;
    private BigDecimal baseAmount = new BigDecimal("4");

    @BeforeEach
    void setUp() {
        control.setKillSwitch(false);
        plans = mock(RainbowLiveOrderPlanRepository.class);
        steps = mock(RainbowLiveOrderStepRepository.class);
        credentials = mock(TradeCredentialResolver.class);
        requoter = mock(StepRequoter.class);
        users = mock(UserRepository.class);
        when(steps.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(stepsById.get(i.getArgument(0, Long.class))));
        when(steps.save(any())).thenAnswer(i -> i.getArgument(0));
        when(steps.findSentSince(any(), any(), any())).thenReturn(List.of());
        when(plans.transition(anyLong(), any(), any(), any())).thenReturn(1);
        when(credentials.resolve(any(), any())).thenReturn(Optional.of(new ApiCredential()));
        when(requoter.requote(any(), any(), any(), any(), any(), any()))
                .thenAnswer(i -> quote("0.10", i));
        plan = RainbowLiveOrderPlan.builder().id(1L).user(user).day(DAY).status(PlanStatus.PLANNED)
                .expiresAt(NOW.plusSeconds(3600)).assets(new ArrayList<>()).steps(new ArrayList<>()).build();
        when(plans.findById(1L)).thenReturn(Optional.of(plan));
    }

    private void addAsset(String symbol, InstrumentInfo instrument, String quoteAmount, long stepId) {
        addAsset(symbol, 10L, instrument, quoteAmount, stepId);
    }

    private void addAsset(String symbol, long walletId, InstrumentInfo instrument, String quoteAmount, long stepId) {
        RainbowLiveOrderPlanAsset asset = RainbowLiveOrderPlanAsset.builder().assetSymbol(symbol).walletId(walletId)
                .costPct(new BigDecimal("0.10")).build();
        plan.getAssets().add(asset);
        BigDecimal quote = new BigDecimal(quoteAmount);
        RainbowLiveOrderStep step = RainbowLiveOrderStep.builder().id(stepId).plan(plan).rank(1).assetSymbol(symbol).walletId(walletId)
                .instId(instrument.instId()).side(StepSide.BUY).ordType(StepOrderType.LIMIT_IOC).px(new BigDecimal("100000"))
                .sz(quote.divide(new BigDecimal("100000"), 8, java.math.RoundingMode.DOWN)).quoteAmount(quote)
                .clOrdId("tio" + stepId + "abc").feePct(new BigDecimal("0.05")).spreadPct(new BigDecimal("0.03"))
                .slippagePct(new BigDecimal("0.02")).status(StepStatus.PLANNED).build();
        plan.getSteps().add(step);
        stepsById.put(stepId, step);
        Wallet wallet = Wallet.builder().id(walletId).name("w").source(WalletSource.EXCHANGE).enabled(true)
                .credential(ApiCredential.builder().enabled(true).build()).webProviderCode(WebProviderCode.OKX).webProvider(okx).build();
        walletsById.put(walletId, wallet);
        bindingsByAsset.put(symbol + "@" + walletId, RainbowLiveBinding.builder().user(user).assetSymbol(symbol)
                .affectation(AssetAffectation.builder().id(1L).build()).wallet(wallet).tradability(BindingCheckStatus.OK)
                .executionEnabled(true).firstLiveApprovedAt(NOW).firstLiveConfirmedAt(NOW).build());
    }

    private OrderExecutor executor(String mode) {
        RainbowLiveBindingRepository bindings = mock(RainbowLiveBindingRepository.class);
        when(bindings.findByUserAndAssetSymbolAndWallet_Id(any(), any(), any())).thenAnswer(i -> Optional.ofNullable(bindingsByAsset.get(i.getArgument(1) + "@" + i.getArgument(2))));
        when(bindings.findByUserOrderByPriorityAscAssetSymbolAsc(any())).thenAnswer(i -> new ArrayList<>(bindingsByAsset.values()));
        RainbowLiveRunRepository runs = mock(RainbowLiveRunRepository.class);
        when(runs.findByAffectationAndDay(any(), any())).thenAnswer(i -> Optional.of(RainbowLiveRun.builder()
                .config(RainbowAtrConfig.builder().baseAmount(baseAmount.doubleValue())
                        .multX2(2).multX1(1).multX0_5(0.5).multTriggered(1).build()).build()));
        InstrumentCatalog catalog = mock(InstrumentCatalog.class);
        when(catalog.liveInstruments(any())).thenReturn(List.of(btcUsdc, ethUsdc, paxgBtc));
        ExecutionControlService controlService = mock(ExecutionControlService.class);
        when(controlService.current()).thenAnswer(i -> control);
        SpotOrderRouter ports = router;
        WalletRepository wallets = mock(WalletRepository.class);
        when(wallets.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(walletsById.get(i.getArgument(0, Long.class))));
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        OrderEventLog events = mock(OrderEventLog.class);
        boolean live = "LIVE".equals(mode);
        ExecutionSettings settings = new ExecutionSettings(mode, Duration.ofHours(1), new BigDecimal("0.1"), live, live);
        transitRepo = mock(TransitStockRepository.class);
        when(transitRepo.findByWalletIdAndTargetAssetAndResolvedAtIsNull(anyLong(), any())).thenReturn(List.of());
        StepRunner runner = new StepRunner(ports, steps, mock(FillRecorder.class), events, new FixedDomainClock(NOW), tm,
                Duration.ZERO, 2);
        return new OrderExecutor(settings, controlService, ports, plans, steps, bindings, runs, wallets, users,
                credentials, catalog, requoter, runner, events, new FeeTest(), new FixedDomainClock(NOW), transitRepo, tm, Duration.ZERO, preferences);
    }

    private ExecutionResult runLive() {
        return executor("LIVE").execute(1L);
    }

    @Test
    @DisplayName("OFF et DRY_RUN : zéro appel au port, plan intact ; executeAll ne touche à rien")
    void offAndDryRun() {
        addAsset("BTC", btcUsdc, "4", 100L);
        for (String mode : new String[]{"OFF", "DRY_RUN"}) {
            ExecutionResult r = executor(mode).execute(1L);
            assertEquals(ExecutionBlockReason.MODE_NOT_LIVE, r.blocked().get("*"));
            assertEquals(0, exchange.totalCalls());
            assertEquals(PlanStatus.PLANNED, plan.getStatus());
            assertEquals(0, executor(mode).executeAll(DAY).executed());
        }
        verify(users, never()).findByEnabledTrueAndArchivedAtIsNull();
    }

    @Test
    @DisplayName("Kill switch engagé : aucun ordre")
    void killSwitch() {
        addAsset("BTC", btcUsdc, "4", 100L);
        control.setKillSwitch(true);
        assertEquals(ExecutionBlockReason.KILL_SWITCH, runLive().blocked().get("*"));
        assertEquals(0, exchange.totalCalls());
    }

    @Test
    @DisplayName("Routage par provider : un port Kraken seul bloque l'actif OKX (PORT_UNAVAILABLE ciblé), aucun appel")
    void providerWithoutPortBlocksOnlyItsAssets() {
        FakeSpotExchange kraken = new FakeSpotExchange() {
            @Override
            public WebProviderCode provider() {
                return WebProviderCode.KRAKEN;
            }
        };
        router = new SpotOrderRouter(List.of(kraken));
        addAsset("BTC", btcUsdc, "4", 100L);
        ExecutionResult r = runLive();
        assertEquals(ExecutionBlockReason.PORT_UNAVAILABLE, r.blocked().get("BTC@10"));
        assertEquals(0, r.sent());
        assertEquals(0, kraken.totalCalls());
        assertEquals(0, exchange.totalCalls());
    }

    @Test
    @DisplayName("Plan expiré ou non PLANNED : aucun ordre")
    void expiredOrWrongStatus() {
        addAsset("BTC", btcUsdc, "4", 100L);
        plan.setExpiresAt(NOW.minusSeconds(1));
        assertEquals(ExecutionBlockReason.PLAN_EXPIRED, runLive().blocked().get("*"));
        plan.setExpiresAt(NOW.plusSeconds(60));
        plan.setStatus(PlanStatus.BLOCKED);
        assertEquals(ExecutionBlockReason.PLAN_NOT_EXECUTABLE, runLive().blocked().get("*"));
        assertEquals(0, exchange.totalCalls());
    }

    @Test
    @DisplayName("Chemin nominal : un ordre, EXECUTED, étape FILLED avec quantités nettes")
    void happyPath() {
        addAsset("BTC", btcUsdc, "4", 100L);
        ExecutionResult r = runLive();
        assertEquals(PlanStatus.EXECUTED, r.status());
        assertEquals(1, r.sent());
        assertEquals(1, exchange.submitCount());
        assertEquals(StepStatus.FILLED, stepsById.get(100L).getStatus());
        assertNull(plan.getExecutionBlockReason());
    }

    @Test
    @DisplayName("Binding non activé, 1er ordre non validé (armé seul), credential absente, non tradable : bloqué, zéro appel")
    void assetGates() {
        addAsset("BTC", btcUsdc, "4", 100L);
        RainbowLiveBinding b = bindingsByAsset.get("BTC@10");
        b.setExecutionEnabled(false);
        assertEquals(ExecutionBlockReason.BINDING_DISABLED, runLive().blocked().get("BTC@10"));
        b.setExecutionEnabled(true);
        b.setFirstLiveConfirmedAt(null);
        assertEquals(ExecutionBlockReason.FIRST_LIVE_NOT_VALIDATED, runLive().blocked().get("BTC@10"));
        b.setFirstLiveConfirmedAt(NOW);
        when(credentials.resolve(any(), any())).thenReturn(Optional.empty());
        assertEquals(ExecutionBlockReason.CREDENTIAL_INVALID, runLive().blocked().get("BTC@10"));
        when(credentials.resolve(any(), any())).thenReturn(Optional.of(new ApiCredential()));
        b.setTradability(BindingCheckStatus.NOT_TRADABLE_WITHOUT_FIAT);
        assertEquals(ExecutionBlockReason.NOT_TRADABLE, runLive().blocked().get("BTC@10"));
        assertEquals(0, exchange.totalCalls());
    }

    /** Plafond personnel par ordre de l'utilisateur. */
    private void userCaps(String order, String day) {
        when(preferences.caps(any())).thenReturn(new fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService.UserCaps(
                order == null ? null : new BigDecimal(order), day == null ? null : new BigDecimal(day)));
    }

    @Test
    @DisplayName("Achat DCA au-dessus du plafond calculé (base x zone x modulation) : bloqué, motif CAP_COMPUTED")
    void computedCeilingBlocks() {
        addAsset("BTC", btcUsdc, "21", 100L); // 4 x 2 x 2,5 x 1,01 = 20,2
        assertEquals(ExecutionBlockReason.CAP_COMPUTED, runLive().blocked().get("BTC@10"));
        assertEquals(0, exchange.totalCalls());
    }

    @Test
    @DisplayName("Achat DCA au-dessus du plafond admin : bloqué, pas écrêté")
    void adminCapBlocksDca() {
        addAsset("BTC", btcUsdc, "35", 100L);
        baseAmount = new BigDecimal("50");
        control.setAbsoluteMaxOrderUsd(new BigDecimal("30"));
        assertEquals(ExecutionBlockReason.CAP_ABSOLUTE_ORDER, runLive().blocked().get("BTC@10"));
        assertEquals(0, exchange.totalCalls());
    }

    @Test
    @DisplayName("Rachat au switch : hors plafond calculé, limité au plafond admin (CAP_ABSOLUTE_ORDER_CLAMPED)")
    void switchRebuyIsClampedNotBlocked() {
        addAsset("BTC", btcUsdc, "35", 100L);
        plan.getAssets().getLast().setOrigin(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.SWITCH_REBUY);
        control.setAbsoluteMaxOrderUsd(new BigDecimal("30"));
        assertTrue(runLive().blocked().isEmpty());
        assertEquals(0, new BigDecimal("0.0003").compareTo(exchange.submitted.getFirst().sz()), "35 USD voulus => 30 USD");
        assertTrue(plan.getExecutionBlockReason().contains("BTC@10:CAP_ABSOLUTE_ORDER_CLAMPED"), plan.getExecutionBlockReason());
    }

    private RainbowLiveOrderPlanAsset switchExit(long stepId, String quote) {
        addAsset("BTC", btcUsdc, quote, stepId);
        plan.getSteps().getLast().setSide(StepSide.SELL);
        RainbowLiveOrderPlanAsset line = plan.getAssets().getLast();
        line.setOrigin(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.SWITCH_EXIT);
        return line;
    }

    @Test
    @DisplayName("Sortie au switch : IOC partiel => reliquat renvoyé aussitôt, tolérance en escalier, remplissages cumulés")
    void switchExitResendsRemainder() {
        switchExit(100L, "1000");
        exchange.mode(FakeSpotExchange.Mode.PARTIAL).partialRatio("0.5")
                .onSubmit(r -> { if (exchange.submitCount() >= 1) { exchange.mode(FakeSpotExchange.Mode.FILL_ALL); } });
        ExecutionResult r = runLive();
        assertEquals(2, exchange.submitCount());
        assertEquals(PlanStatus.EXECUTED, r.status());
        assertEquals(0, new BigDecimal("0.005").compareTo(exchange.submitted.getLast().sz()), "moitié restante");
        assertTrue(exchange.submitted.getLast().px().compareTo(exchange.submitted.getFirst().px()) < 0, "tolérance élargie");
        assertEquals(0, new BigDecimal("0.01").compareTo(stepsById.get(100L).getFilledSz()), "cumul des deux ordres");
        assertEquals(StepStatus.FILLED, stepsById.get(100L).getStatus());
    }

    @Test
    @DisplayName("Sortie au switch : rien d'exécuté => 5 paliers, puis reliquat signalé et relançable ; kill switch prioritaire")
    void switchExitLadderThenResume() {
        switchExit(100L, "1000");
        exchange.mode(FakeSpotExchange.Mode.NO_FILL);
        executor("LIVE").execute(1L);
        assertEquals(5, exchange.submitCount());
        OrderExecutor ex = executor("LIVE");
        assertEquals(1, ex.pendingRemainders(1L).size());
        control.setKillSwitch(true);
        assertEquals(0, ex.resume(1L, java.util.Set.of(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.SWITCH_EXIT)).sent());
        control.setKillSwitch(false);
        exchange.mode(FakeSpotExchange.Mode.FILL_ALL);
        ExecutionResult r = ex.resume(1L, java.util.Set.of(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.SWITCH_EXIT));
        assertEquals(1, r.sent());
        assertEquals(PlanStatus.EXECUTED, r.status());
        assertTrue(ex.pendingRemainders(1L).isEmpty());
    }

    @Test
    @DisplayName("Rachat écrêté : reliquat hors carry DCA, envoyé seulement sur validation")
    void clippedRebuyRemainderWaitsForValidation() {
        addAsset("BTC", btcUsdc, "35", 100L);
        RainbowLiveOrderPlanAsset line = plan.getAssets().getLast();
        line.setOrigin(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.SWITCH_REBUY);
        line.setAction(fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction.BUY);
        control.setAbsoluteMaxOrderUsd(new BigDecimal("30"));
        executor("LIVE").execute(1L);
        assertEquals(0, BigDecimal.ZERO.compareTo(line.getCarryOutUsd()), "pas de carry");
        OrderExecutor ex = executor("LIVE");
        assertEquals(1, ex.pendingRemainders(1L).size());
        ex.resume(1L, java.util.Set.of(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.SWITCH_REBUY));
        assertEquals(2, exchange.submitCount());
        assertEquals(0, new BigDecimal("0.00005").compareTo(exchange.submitted.getLast().sz()), "les 5 USD restants");
        assertTrue(ex.pendingRemainders(1L).isEmpty());
    }

    private void clippedRebuy() {
        addAsset("BTC", btcUsdc, "35", 100L);
        RainbowLiveOrderPlanAsset line = plan.getAssets().getLast();
        line.setOrigin(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.SWITCH_REBUY);
        line.setAction(fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction.BUY);
    }

    @Test
    @DisplayName("Reliquat validé par l'admin : le plafond personnel par jour le bloque quand même")
    void remainderRespectsUserDayCap() {
        clippedRebuy();
        control.setAbsoluteMaxOrderUsd(new BigDecimal("30"));
        userCaps(null, "32");
        executor("LIVE").execute(1L);
        when(steps.findSentSince(any(), any(), any())).thenReturn(List.of(stepsById.get(100L)));
        ExecutionResult r = executor("LIVE").resume(1L, java.util.Set.of(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.SWITCH_REBUY));
        assertEquals(ExecutionBlockReason.CAP_DAY, r.blocked().get("BTC@10"));
        assertEquals(1, exchange.submitCount());
    }

    @Test
    @DisplayName("Rachat limité par le plafond personnel par ordre : aucun reliquat à valider")
    void userCappedRebuyHasNoRemainder() {
        clippedRebuy();
        userCaps("30", null);
        executor("LIVE").execute(1L);
        assertTrue(executor("LIVE").pendingRemainders(1L).isEmpty());
    }

    @Test
    @DisplayName("Vente : aucun plafond (ni admin, ni personnel, ni jour)")
    void sellIsNeverCapped() {
        addAsset("BTC", btcUsdc, "5000", 100L);
        plan.getSteps().getLast().setSide(StepSide.SELL);
        control.setAbsoluteMaxOrderUsd(new BigDecimal("30"));
        userCaps("5", "6");
        assertTrue(runLive().blocked().isEmpty());
        assertEquals(1, exchange.submitCount());
    }

    @Test
    @DisplayName("Reliquat : ordre limité au plafond => le non-dépensé est reporté en carry sortant ; plafond et dépensé conservés sur la ligne")
    void clampedOrderCarriesTheRemainder() {
        addAsset("BTC", btcUsdc, "6", 100L);
        userCaps("4", null);
        plan.getAssets().getLast().setAction(fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction.BUY);
        runLive();
        RainbowLiveOrderPlanAsset line = plan.getAssets().getLast();
        assertEquals(0, new BigDecimal("4").compareTo(line.getCapUsd()), "plafond par ordre appliqué");
        assertEquals(0, new BigDecimal("4").compareTo(line.getSpentUsd().setScale(0, java.math.RoundingMode.HALF_UP)), "dépensé");
        assertEquals(0, new BigDecimal("2").compareTo(line.getCarryOutUsd().setScale(0, java.math.RoundingMode.HALF_UP)), "6 voulus - 4 dépensés = ~2 reportés");
    }

    @Test
    @DisplayName("Reliquat : achat intégralement exécuté => carry sortant à zéro")
    void fullFillLeavesNoCarry() {
        addAsset("BTC", btcUsdc, "4", 100L);
        plan.getAssets().getLast().setAction(fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction.BUY);
        runLive();
        assertEquals(0, BigDecimal.ZERO.compareTo(plan.getAssets().getLast().getCarryOutUsd()));
    }

    /** L'actif ajouté devient un ordre de retour dans la bande (plafonds et compteur dédiés). */
    private void markReturn() {
        plan.getAssets().getLast().setOrigin(fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin.RETURN);
    }

    @Test
    @DisplayName("Retour : plafond dédié par ordre (20) plus serré que l'absolu ordinaire (30) : ordre limité + alerte CAP_ABSOLUTE_ORDER_CLAMPED")
    void returnOrderCapClamps() {
        addAsset("BTC", btcUsdc, "28", 100L);
        markReturn();
        baseAmount = new BigDecimal("50");
        control.setReturnMaxOrderUsd(new BigDecimal("20"));
        control.setReturnMaxDayUsd(new BigDecimal("100"));
        ExecutionResult r = runLive();
        assertTrue(r.blocked().isEmpty());
        assertEquals(0, new BigDecimal("0.0002").compareTo(exchange.submitted.getFirst().sz()), "28 USD voulus => 20 USD (plafond retour)");
        assertTrue(plan.getExecutionBlockReason().contains("BTC@10:CAP_ABSOLUTE_ORDER_CLAMPED"), plan.getExecutionBlockReason());
    }

    @Test
    @DisplayName("Retour : le compteur journalier du DCA n'est pas consommé par le retour (90 USD de DCA du jour, 8 USD de retour <= 10 USD dédiés)")
    void returnDayCapIgnoresDca() {
        addAsset("BTC", btcUsdc, "8", 100L);
        markReturn();
        baseAmount = new BigDecimal("50");
        control.setReturnMaxOrderUsd(new BigDecimal("30"));
        control.setReturnMaxDayUsd(new BigDecimal("10"));
        RainbowLiveOrderStep earlierDca = RainbowLiveOrderStep.builder().id(7L).assetSymbol("BTC").instId("BTC-USDC")
                .quoteAmount(new BigDecimal("90")).status(StepStatus.FILLED).build();
        when(steps.findSentSince(any(), any(), any())).thenReturn(List.of(earlierDca));
        assertTrue(runLive().blocked().isEmpty());
    }

    @Test
    @DisplayName("Retour : plafond journalier dédié bloquant (5 USD déjà envoyés en retour + 8 > 10)")
    void returnDayCapBlocks() {
        addAsset("BTC", btcUsdc, "8", 100L);
        markReturn();
        baseAmount = new BigDecimal("50");
        control.setReturnMaxOrderUsd(new BigDecimal("30"));
        control.setReturnMaxDayUsd(new BigDecimal("10"));
        RainbowLiveOrderStep earlierReturn = RainbowLiveOrderStep.builder().id(8L).assetSymbol("BTC").instId("BTC-USDC")
                .quoteAmount(new BigDecimal("5")).status(StepStatus.FILLED).build();
        when(steps.findSentReturnSince(any(), any(), any())).thenReturn(List.of(earlierReturn));
        assertEquals(ExecutionBlockReason.CAP_ABSOLUTE_DAY, runLive().blocked().get("BTC@10"));
        assertEquals(0, exchange.totalCalls());
    }

    @Test
    @DisplayName("Plafond personnel par ordre : l'achat est limité")
    void userOrderCapClamps() {
        addAsset("BTC", btcUsdc, "8", 100L);
        userCaps("5", null);
        assertTrue(runLive().blocked().isEmpty());
        assertEquals(0, new BigDecimal("0.00005").compareTo(exchange.submitted.getFirst().sz()), "8 USD voulus => 5 USD (plafond perso)");
        assertTrue(plan.getExecutionBlockReason().contains("CAP_ORDER_CLAMPED"));
    }

    @Test
    @DisplayName("Plafond personnel par jour : bloque l'achat ; les ventes du jour ne comptent pas")
    void userDayCapBlocksBuysOnly() {
        addAsset("BTC", btcUsdc, "4", 100L);
        userCaps(null, "6");
        RainbowLiveOrderStep earlier = RainbowLiveOrderStep.builder().id(7L).assetSymbol("BTC").instId("BTC-USDC").side(StepSide.BUY)
                .quoteAmount(new BigDecimal("3")).status(StepStatus.FILLED).build();
        when(steps.findSentSince(any(), any(), any())).thenReturn(List.of(earlier));
        assertEquals(ExecutionBlockReason.CAP_DAY, runLive().blocked().get("BTC@10"));
        assertEquals(0, exchange.totalCalls());
        earlier.setSide(StepSide.SELL);
        plan.setStatus(PlanStatus.PLANNED);
        assertTrue(runLive().blocked().isEmpty());
    }

    @Test
    @DisplayName("Kill switch levé en cours d'exécution : le 1er actif part, le 2ᵉ n'est pas envoyé")
    void killSwitchMidRun() {
        addAsset("BTC", btcUsdc, "4", 100L);
        addAsset("ETH", ethUsdc, "4", 200L);
        exchange.onSubmit(r -> control.setKillSwitch(true));
        ExecutionResult r = runLive();
        assertEquals(1, exchange.submitCount());
        assertEquals(ExecutionBlockReason.KILL_SWITCH, r.blocked().get("ETH@10"));
        assertEquals(StepStatus.PLANNED, stepsById.get(200L).getStatus());
        assertEquals(PlanStatus.PARTIAL, r.status());
    }

    @Test
    @DisplayName("Re-devis : coût en dérive ou rouge => étape non envoyée")
    void requoteDrift() {
        addAsset("BTC", btcUsdc, "4", 100L);
        when(requoter.requote(any(), any(), any(), any(), any(), any()))
                .thenAnswer(i -> quote("0.20", i));
        assertEquals(0, runLive().sent());
        when(requoter.requote(any(), any(), any(), any(), any(), any()))
                .thenAnswer(i -> quote("5", i));
        assertEquals(0, runLive().sent());
        assertTrue(plan.getExecutionBlockReason().endsWith("BTC@10:COST_RED"), "la raison du non-envoi remonte au plan");
        assertEquals(0, exchange.totalCalls());
        assertEquals(StepStatus.PLANNED, stepsById.get(100L).getStatus());
    }

    @Test
    @DisplayName("Actif simulé à côté d'un actif réel : jamais envoyé, plan EXECUTED")
    void simulatedStepsDoNotMakeThePlanPartial() {
        addAsset("BTC", 10L, btcUsdc, "4", 100L);
        addAsset("ETH", 11L, ethUsdc, "4", 101L);
        plan.getAssets().getLast().setSimulated(true);

        ExecutionResult r = runLive();

        assertEquals(PlanStatus.EXECUTED, r.status());
        assertEquals(1, exchange.submitCount());
        assertEquals(StepStatus.PLANNED, stepsById.get(101L).getStatus());
    }

    @Test
    @DisplayName("Remplissage partiel : plan PARTIAL, aucun ordre compensatoire")
    void partial() {
        addAsset("BTC", btcUsdc, "4", 100L);
        exchange.mode(Mode.PARTIAL);
        ExecutionResult r = runLive();
        assertEquals(PlanStatus.PARTIAL, r.status());
        assertEquals(1, exchange.submitCount());
    }

    @Test
    @DisplayName("Timeout : étape UNKNOWN, plan reste EXECUTING ; la réconciliation clôt sans renvoyer")
    void timeoutThenReconcile() {
        addAsset("BTC", btcUsdc, "4", 100L);
        exchange.mode(Mode.TIMEOUT_AFTER_ACCEPT);
        OrderExecutor ex = executor("LIVE");
        assertEquals(PlanStatus.EXECUTING, ex.execute(1L).status());
        assertEquals(StepStatus.UNKNOWN, stepsById.get(100L).getStatus());
        when(plans.findById(1L)).thenReturn(Optional.of(plan));
        assertEquals(PlanStatus.EXECUTED, ex.reconcile(1L).status());
        assertEquals(1, exchange.submitCount());
        verify(plans, never()).transition(eq(1L), eq(PlanStatus.EXECUTING), eq(PlanStatus.EXECUTING), any());
    }

    @Test
    @DisplayName("Plan déjà EXECUTING : jamais renvoyé, seulement réconcilié")
    void executingIsNotResent() {
        addAsset("BTC", btcUsdc, "4", 100L);
        plan.setStatus(PlanStatus.EXECUTING);
        stepsById.get(100L).setStatus(StepStatus.PLANNED);
        runLive();
        assertEquals(0, exchange.submitCount());
    }

    @Test
    @DisplayName("Deux liens BTC (wallets 10 et 11) : deux chaînes distinctes ; le blocage de l'un est sans effet sur l'autre")
    void sameAssetTwoWallets() {
        addAsset("BTC", 10L, btcUsdc, "4", 100L);
        addAsset("BTC", 11L, btcUsdc, "4", 101L);
        bindingsByAsset.get("BTC@11").setExecutionEnabled(false);

        ExecutionResult r = runLive();

        assertEquals(1, r.sent(), "seule la chaîne du wallet 10 part");
        assertEquals(ExecutionBlockReason.BINDING_DISABLED, r.blocked().get("BTC@11"));
        assertNull(r.blocked().get("BTC@10"));
        assertEquals(StepStatus.PLANNED, stepsById.get(101L).getStatus());
    }

    // ------------------------------------------------------------------ route via intermédiaire (PAXG par BTC)

    /** Achat PAXG : jambe 1 {@code BTC-USDC} (4 USDC) puis jambe 2 {@code PAXG-BTC} sur le net reçu. */
    private void addPaxgRoute() {
        addAsset("PAXG", 10L, btcUsdc, "4", 300L);
        RainbowLiveOrderStep first = stepsById.get(300L);
        first.setAssetSymbol("PAXG");
        bindingsByAsset.get("PAXG@10").setTradability(BindingCheckStatus.TRADABLE_VIA_INTERMEDIARY);
        plan.getAssets().getFirst().setCostPct(new BigDecimal("0.20"));
        RainbowLiveOrderStep second = RainbowLiveOrderStep.builder().id(301L).plan(plan).rank(2).assetSymbol("PAXG").walletId(10L)
                .instId("PAXG-BTC").side(StepSide.BUY).ordType(StepOrderType.LIMIT_IOC).px(new BigDecimal("0.02"))
                .sz(new BigDecimal("0.001")).quoteAmount(new BigDecimal("0.00002")).clOrdId("tio301abc")
                .feePct(new BigDecimal("0.05")).spreadPct(new BigDecimal("0.03")).slippagePct(new BigDecimal("0.02"))
                .status(StepStatus.PLANNED).build();
        plan.getSteps().add(second);
        stepsById.put(301L, second);
    }

    @Test
    @DisplayName("Route PAXG via BTC : jambe 2 dimensionnée sur le net reçu de la jambe 1, plan EXECUTED")
    void viaIntermediaryHappyPath() {
        addPaxgRoute();
        exchange.feeRate("0.0016");
        ExecutionResult r = runLive();
        assertEquals(PlanStatus.EXECUTED, r.status());
        assertEquals(2, exchange.submitCount());
        assertEquals(StepStatus.FILLED, stepsById.get(300L).getStatus());
        assertEquals(StepStatus.FILLED, stepsById.get(301L).getStatus());
        verify(transitRepo, never()).save(any());
    }

    /** Re-devis simulé : prix de référence = prix planifié (notionnel / taille), sauf si {@code ref} est fourni. */
    private static StepRequoter.Requote quote(String cost, org.mockito.invocation.InvocationOnMock i) {
        BigDecimal notional = i.getArgument(5, BigDecimal.class);
        BigDecimal sz = i.getArgument(4, BigDecimal.class);
        // null lors d'un re-stubbing (Mockito rappelle l'ancienne réponse avec des matchers)
        BigDecimal ref = notional == null || sz == null ? BigDecimal.ONE : notional.divide(sz, 18, java.math.RoundingMode.HALF_UP);
        return new StepRequoter.Requote(new BigDecimal(cost), new BigDecimal("100000"), ref);
    }

    @Test
    @DisplayName("Marché monté depuis le plan : IOC annulé, retry avec un plafond recalculé sur le re-devis, plan EXECUTED")
    void drift_retriesWithRefreshedCap() {
        addAsset("BTC", btcUsdc, "4", 100L);
        BigDecimal[] ref = {new BigDecimal("100500"), new BigDecimal("101000")};
        int[] n = {0};
        when(requoter.requote(any(), any(), any(), any(), any(), any())).thenAnswer(i ->
                new StepRequoter.Requote(new BigDecimal("0.10"), new BigDecimal("100000"), ref[n[0]++]));
        int[] sends = {0};
        exchange.onSubmit(r -> exchange.mode(++sends[0] == 1 ? Mode.NO_FILL : Mode.FILL_ALL));
        ExecutionResult r = runLive();
        assertEquals(PlanStatus.EXECUTED, r.status());
        assertEquals(2, exchange.submitCount());
        assertEquals(0, new BigDecimal("100600.5").compareTo(exchange.submitted.getFirst().px()), "plafond = ask re-coté x 1,001");
        assertEquals(0, new BigDecimal("101101").compareTo(exchange.submitted.getLast().px()), "plafond recalculé au 2e essai");
    }

    @Test
    @DisplayName("Achat annulé à chaque essai : retries bornés puis plan FAILED, aucun ordre compensatoire")
    void cancelledEveryAttemptFails() {
        addAsset("BTC", btcUsdc, "4", 100L);
        exchange.onSubmit(r -> exchange.mode(Mode.NO_FILL));
        ExecutionResult r = runLive();
        assertEquals(PlanStatus.FAILED, r.status());
        assertEquals(ExecutionDefaults.STEP_MAX_ATTEMPTS, exchange.submitCount());
    }

    @Test
    @DisplayName("Jambe 2 refusée une fois : retry sous un nouvel identifiant, plan EXECUTED, aucun stock")
    void leg2RetryThenSuccess() {
        addPaxgRoute();
        int[] paxgSends = {0};
        exchange.onSubmit(r -> {
            if (r.instId().equals("PAXG-BTC")) {
                exchange.mode(++paxgSends[0] == 1 ? Mode.NO_FILL : Mode.FILL_ALL);
            }
        });
        ExecutionResult r = runLive();
        assertEquals(PlanStatus.EXECUTED, r.status());
        assertEquals(3, exchange.submitCount());
        assertEquals("tio301abcr2", exchange.submitted.getLast().clOrdId());
        assertEquals(StepStatus.FILLED, stepsById.get(301L).getStatus());
        verify(transitRepo, never()).save(any());
    }

    @Test
    @DisplayName("Jambe 2 toujours refusée : retries bornés, plan PARTIAL, BTC reçu en stock en transit, aucun ordre compensatoire")
    void leg2ExhaustedBecomesTransitStock() {
        addPaxgRoute();
        exchange.onSubmit(r -> exchange.mode(r.instId().equals("PAXG-BTC") ? Mode.NO_FILL : Mode.FILL_ALL));
        ExecutionResult r = runLive();
        assertEquals(PlanStatus.PARTIAL, r.status());
        assertEquals(1 + ExecutionDefaults.STEP_MAX_ATTEMPTS, exchange.submitCount());
        assertTrue(exchange.submitted.stream().skip(1).allMatch(o -> o.instId().equals("PAXG-BTC") && o.side() == StepSide.BUY));
        org.mockito.ArgumentCaptor<TransitStock> stock = org.mockito.ArgumentCaptor.forClass(TransitStock.class);
        verify(transitRepo).save(stock.capture());
        assertEquals("BTC", stock.getValue().getCurrency());
        assertEquals("PAXG", stock.getValue().getTargetAsset());
        assertEquals(StepSide.BUY, stock.getValue().getFinishSide());
        assertEquals(0, stepsById.get(300L).getReceivedAmount().compareTo(stock.getValue().getQuantity()));
    }

    @Test
    @DisplayName("Jambe 2 en coût RED au re-devis : aucun envoi de jambe 2, BTC en stock en transit")
    void leg2RedGoesToTransitStock() {
        addPaxgRoute();
        when(requoter.requote(any(), any(), any(), any(), any(), any())).thenAnswer(i ->
                quote(i.getArgument(2, InstrumentInfo.class).instId().equals("PAXG-BTC") ? "5" : "0.10", i));
        ExecutionResult r = runLive();
        assertEquals(PlanStatus.PARTIAL, r.status());
        assertEquals(1, exchange.submitCount());
        assertEquals(StepStatus.PLANNED, stepsById.get(301L).getStatus());
        verify(transitRepo).save(any(TransitStock.class));
    }

    @Test
    @DisplayName("Stock en transit en tête de plan : jambe 2 envoyée avec le stock, stock diminué puis résolu")
    void transitStockIsFinishedFirst() {
        addPaxgRoute();
        plan.getSteps().removeFirst();
        stepsById.remove(300L);
        stepsById.get(301L).setRank(1);
        TransitStock stock = TransitStock.builder().userId(1L).walletId(10L).currency("BTC").quantity(new BigDecimal("0.00002"))
                .targetAsset("PAXG").finishSide(StepSide.BUY).createdAt(NOW).build();
        OrderExecutor ex = executor("LIVE");
        when(transitRepo.findByWalletIdAndTargetAssetAndResolvedAtIsNull(10L, "PAXG")).thenReturn(List.of(stock));
        ExecutionResult r = ex.execute(1L);
        assertEquals(PlanStatus.EXECUTED, r.status());
        assertEquals(1, exchange.submitCount());
        assertEquals("PAXG-BTC", exchange.submitted.getFirst().instId());
        assertTrue(stock.getQuantity().compareTo(new BigDecimal("0.00002")) < 0);
    }

    @Test
    @DisplayName("Plafonds : la jambe cotée en BTC ne compte pas dans le notionnel USD")
    void intermediaryLegIsNotCountedInCaps() {
        addPaxgRoute();
        stepsById.get(301L).setQuoteAmount(new BigDecimal("500"));
        assertEquals(PlanStatus.EXECUTED, runLive().status());
    }
}
