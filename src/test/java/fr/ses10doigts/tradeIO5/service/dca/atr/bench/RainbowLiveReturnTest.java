package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.ExecutionControl;
import fr.ses10doigts.tradeIO5.repository.execution.ExecutionControlRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.ReturnRequestDayRepository;
import fr.ses10doigts.tradeIO5.service.modulation.RainbowModulationControlService;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketDataset;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBindingRun;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveLiveBlock;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLivePassBlock;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.AssetAffectation;
import fr.ses10doigts.tradeIO5.model.enumerate.WalletSource;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;
import fr.ses10doigts.tradeIO5.repository.WalletRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRunRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveRunRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.dca.ReentryMode;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrGlobals;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrTuning;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import fr.ses10doigts.tradeIO5.service.market.dataset.DailyDataset;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.service.market.dataset.MarketDatasetEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/**
 * Preset live : dimensionnement sur le portefeuille réel (port simulé, aucun exchange). Série plate => un BUY_ZONE de
 * {@code base} (50 USDC) par jour ; série finale en hausse => SELL.
 */
@DataJpaTest
@Import({AffectationConfigResolver.class, RainbowLivePresetEventService.class, AssetAffectationService.class, fr.ses10doigts.tradeIO5.service.dca.atr.bench.AssetRegistry.class, ExpertFixtures.class, ExpertBasePresetService.class, RainbowLiveRunService.class,
        RainbowLiveExecutionService.class, RainbowLiveBindingRunService.class, RainbowTrendLiveService.class, fr.ses10doigts.tradeIO5.service.admin.AdminActionLogService.class, RainbowAthService.class, fr.ses10doigts.tradeIO5.service.portfolio.PortfolioSnapshotService.class,
        RainbowLiveReturnTest.ClockConfig.class, UserTradingSettingsService.class, RainbowModulationControlService.class,
        ReturnRequestService.class, ReturnLiveService.class, fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService.class})
@DisplayName("Live Rainbow : retour dans la bande (interrupteur, ordre de retour, rejeu, non-régression)")
class RainbowLiveReturnTest {

    private static final LocalDate START = LocalDate.of(2026, 9, 1);
    private static final int N = 30;
    private static final LocalDate LAST_DAY = START.plusDays(N - 1);
    private static final Instant ASOF_2355 = Instant.parse("2026-09-30T23:55:00Z");
    private static final double BASE = 50.0;

    private static final RainbowAtrTuning FLAT = new RainbowAtrTuning(3, 3, 2.0, 1.0, 1.0, 2.0, 3.0,
            ReentryMode.IMMEDIATE, ReentryMode.IMMEDIATE, 3, 5, 0, 1, 1.0, true, false, false);
    private static final RainbowAtrTuning SELLT = new RainbowAtrTuning(3, 3, 2.0, 1.0, 0.2, 0.3, 0.5,
            ReentryMode.IMMEDIATE, ReentryMode.FIXED_DELAY, 3, 5, 0, 1, 1.0, true, false, false);

    private static RainbowAtrGlobals globals() {
        return new RainbowAtrGlobals(false, 60, 30, 0.5, 2.0, 2.0, 0.5, false, 50, false, 15, 100, 2.0, 1.0, 0.5, 3.0, BASE);
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        DomainClock domainClock() {
            return new FixedDomainClock(ASOF_2355);
        }
    }

    @MockBean private MarketDatasetEngine datasetEngine;
    @MockBean private fr.ses10doigts.tradeIO5.service.calibration.BinanceDailyCandleFetcher binanceDailyCandleFetcher;
    @MockBean private RealPortfolioSource realSource;
    @Autowired private RainbowLiveExecutionService service;
    @Autowired private ExpertFixtures fixtures;
    @Autowired private RainbowLiveRunRepository runRepository;
    @Autowired private RainbowLiveBindingRepository bindingRepository;
    @Autowired private RainbowLiveBindingRunRepository bindingRunRepository;
    @Autowired private WalletRepository realWalletRepository;
    @Autowired private fr.ses10doigts.tradeIO5.repository.portfolio.PortfolioSnapshotRepository snapshotRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private jakarta.persistence.EntityManager em;
    @Autowired private UserTradingSettingsService userSettingsService;
    @Autowired private ReturnRequestService returnService;
    @Autowired private ExecutionControlRepository controlRepository;
    @Autowired private ReturnRequestDayRepository returnDayRepository;

    private final Map<String, List<MarketData>> candlesByAsset = new HashMap<>();
    /** Liens (bindings) et lecture servie par le port simulé (par défaut, ou par wallet). */
    private final List<LiveSlot> slots = new ArrayList<>();
    private final Map<Long, PortfolioReading> readingByWallet = new HashMap<>();
    /** Sources dont le provider est « indisponible » : le moteur sert alors BINANCE, marqué substitué. */
    private final java.util.Set<MarketDataSource> substitutedSources = new java.util.HashSet<>();
    private PortfolioReading reading;
    private User alice;
    private Wallet wallet;
    private Long walletId;

    @BeforeEach
    void setUp() {
        alice = userRepository.save(User.builder().username("alice").email("alice@example.com").password("x").enabled(true).build());
        wallet = newWallet("OKX");
        walletId = wallet.getId();
        reading = reading(PortfolioStatus.OK, 1000.0, Map.of());
        for (String a : AssetRegistry.SEED_ASSETS) {
            serve(a, flat(N, 100));
        }
        when(datasetEngine.getDailyDatasetForAsset(anyString(), anyInt(), any(Instant.class), any()))
                .thenAnswer(inv -> {
                    String asset = inv.getArgument(0);
                    Instant endTime = inv.getArgument(2);
                    MarketDataSource wanted = inv.getArgument(3);
                    List<MarketData> visible = candlesByAsset.get(asset).stream()
                            .filter(c -> !c.getTimestamp().isAfter(endTime)).toList();
                    boolean substituted = wanted != null && substitutedSources.contains(wanted);
                    MarketDataSource used = wanted == null ? MarketDataSource.BINANCE
                            : substituted ? MarketDataSource.BINANCE : wanted;
                    return new DailyDataset(MarketDataset.builder().pair(asset).timeFrame(TimeFrame.D1).marketDatas(visible)
                            .size(visible.size()).isComplete(true).build(), used, "TEST", substituted);
                });
        when(realSource.liveSlots(any(User.class))).thenAnswer(inv -> List.copyOf(slots));
        when(realSource.read(any(RainbowLiveBinding.class))).thenAnswer(inv -> {
            RainbowLiveBinding b = inv.getArgument(0);
            return readingByWallet.getOrDefault(b.getWallet().getId(), reading);
        });
        when(realSource.readWallets(any(User.class))).thenAnswer(inv -> slots.stream().map(LiveSlot::walletId).distinct()
                .map(id -> new WalletBalance(realWalletRepository.findById(id).orElseThrow(),
                        readingByWallet.getOrDefault(id, reading), false))
                .toList());
    }

    private Wallet newWallet(String name) {
        return realWalletRepository.save(Wallet.builder().name(name).source(WalletSource.EXCHANGE)
                .webProviderCode(WebProviderCode.OKX).user(alice).build());
    }

    private PortfolioReading reading(PortfolioStatus status, double cash, Map<String, Double> positions) {
        return reading(walletId, status, cash, positions);
    }

    private static PortfolioReading reading(Long wallet, PortfolioStatus status, double cash, Map<String, Double> positions) {
        return status == PortfolioStatus.UNAVAILABLE ? PortfolioReading.unavailable(wallet, ASOF_2355)
                : new PortfolioReading(cash, positions, ASOF_2355, status, wallet);
    }

    private void serve(String asset, double... closes) {
        List<MarketData> out = new ArrayList<>();
        for (int i = 0; i < closes.length; i++) {
            double c = closes[i];
            out.add(MarketData.builder().timeFrame(TimeFrame.D1)
                    .timestamp(START.plusDays(i).atStartOfDay(ZoneOffset.UTC).toInstant()).pair(asset)
                    .open(BigDecimal.valueOf(c)).high(BigDecimal.valueOf(c + 1)).low(BigDecimal.valueOf(c - 1))
                    .close(BigDecimal.valueOf(c)).volume(BigDecimal.ONE).build());
        }
        candlesByAsset.put(asset, out);
    }

    private static double[] flat(int n, double price) {
        double[] a = new double[n];
        Arrays.fill(a, price);
        return a;
    }

    private static double[] concat(double[] head, double... tail) {
        double[] a = Arrays.copyOf(head, head.length + tail.length);
        System.arraycopy(tail, 0, a, head.length, tail.length);
        return a;
    }

    private AssetAffectation preset(String asset, RainbowAtrTuning t) {
        return fixtures.affectation(alice, asset, "t", t, globals());
    }

    /** Un preset par actif (aucun preset par défaut ajouté par la passe). */
    private Map<String, AssetAffectation> presetsAllAssets() {
        Map<String, AssetAffectation> out = new HashMap<>();
        AssetRegistry.SEED_ASSETS.forEach(a -> out.put(a, preset(a, FLAT)));
        return out;
    }

    private RainbowLiveBinding bind(AssetAffectation p, int priority, double bagPercent) {
        return bind(p, priority, bagPercent, wallet);
    }

    /** Lien (binding) du preset sur {@code w} : persisté (FK du run de lien) et déclaré au port simulé. */
    private RainbowLiveBinding bind(AssetAffectation p, int priority, double bagPercent, Wallet w) {
        return bind(p, priority, bagPercent, w, null);
    }

    private RainbowLiveBinding bind(AssetAffectation p, int priority, double bagPercent, Wallet w, MarketDataSource source) {
        RainbowLiveBinding binding = bindingRepository.save(RainbowLiveBinding.builder().user(alice)
                .assetSymbol(p.getAssetSymbol()).affectation(p).wallet(w).bagPercent(bagPercent).priority(priority).build());
        slots.add(new LiveSlot(binding.getId(), p.getId(), p.getAssetSymbol(), w.getId(), priority, bagPercent, source));
        return binding;
    }

    /** Signal du preset (non plafonné), partagé par tous ses liens. */
    private RainbowLivePassBlock signal(AssetAffectation p) {
        return runRepository.findByAffectationAndDay(p, LAST_DAY).orElseThrow().getSignal();
    }

    /** Snapshot live du lien. */
    private RainbowLiveLiveBlock live2355(RainbowLiveBinding b) {
        return liveOn(b, LAST_DAY);
    }

    private RainbowLiveLiveBlock liveOn(RainbowLiveBinding b, LocalDate day) {
        return bindingRunRepository.findByBindingAndDay(b, day).orElseThrow().getLive();
    }

    private void returnSwitch(boolean enabled) {
        ExecutionControl control = ExecutionControl.initial(ASOF_2355);
        control.setReturnEnabled(enabled);
        control.setAbsoluteMaxOrderUsd(new BigDecimal("30"));
        control.setReturnMaxOrderUsd(new BigDecimal("30"));
        control.setReturnMaxDayUsd(new BigDecimal("100"));
        controlRepository.save(control);
    }

    /** Wallet à ~56,5 % d'exposition (BTC 1,3 à 100 + 100 de cash), bande 0-30 % : au-dessus du max, le signal plat voudrait ACHETER 50. */
    private RainbowLiveBinding overExposedLink() {
        userSettingsService.setModulationSettings(alice, 0, 30, 1.0, 0.0);
        AssetAffectation btc = presetsAllAssets().get("BTC");
        RainbowLiveBinding link = bind(btc, 0, 100);
        reading = reading(PortfolioStatus.OK, 100.0, Map.of("BTC", 1.3));
        return link;
    }

    @Test
    @DisplayName("Interrupteur coupé (défaut) : une demande ACTIVE ne change RIEN (même bloc live que sans demande)")
    void switchOffIsIdentical() {
        RainbowLiveBinding link = overExposedLink();
        returnService.create(alice.getId(), ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, LAST_DAY);

        service.runPass(ASOF_2355);

        RainbowLiveLiveBlock b = live2355(link);
        assertTrue(b.getModulation() == null || !b.getModulation().contains("\"return\""));
        assertEquals(0, returnDayRepository.count());
        assertEquals(ReturnStatus.ACTIVE, returnService.active(alice.getId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Interrupteur coupé ou allumé sans demande : bloc live identique (action, montant, journal)")
    void noRequestIsIdentical() {
        RainbowLiveBinding link = overExposedLink();
        service.runPass(ASOF_2355);
        RainbowLiveLiveBlock off = live2355(link);
        String journal = off.getModulation();
        RainbowLiveAction action = off.getActionType();
        Double amount = off.getActionAmountUsdc();
        bindingRunRepository.deleteAll();
        em.flush();
        em.clear();
        returnSwitch(true);

        service.runPass(ASOF_2355);

        RainbowLiveLiveBlock on = live2355(link);
        assertEquals(action, on.getActionType());
        assertEquals(amount, on.getActionAmountUsdc());
        assertEquals(journal, on.getModulation());
    }

    @Test
    @DisplayName("Interrupteur allumé + demande vente : ordre SELL de retour plafonné (30), jour journalisé ; rejeu inchangé")
    void activeReturnSells() {
        returnSwitch(true);
        RainbowLiveBinding link = overExposedLink();
        returnService.create(alice.getId(), ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 30, LAST_DAY);

        service.runPass(ASOF_2355);

        RainbowLiveLiveBlock b = live2355(link);
        assertEquals(RainbowLiveAction.SELL, b.getActionType());
        assertEquals(30.0, b.getActionAmountUsdc(), 1e-6);
        assertEquals(0.3, b.getActionQuantity(), 1e-9);
        assertTrue(b.getModulation().contains("\"applied\":true"));
        // l'achat du signal (au-dessus du max de la bande) est déjà ramené à 0 par la bande : pas de signal effectif inverse
        assertTrue(b.getModulation().contains("\"signalOpposite\":false"));
        assertEquals(1, returnDayRepository.count());
        assertEquals(ReturnStatus.ACTIVE, returnService.active(alice.getId()).orElseThrow().getStatus());

        service.runPass(ASOF_2355); // rejeu du même jour : action d'origine conservée, état inchangé
        RainbowLiveLiveBlock replay = live2355(link);
        assertEquals(RainbowLiveAction.SELL, replay.getActionType());
        assertEquals(30.0, replay.getActionAmountUsdc(), 1e-6);
        assertEquals(1, returnDayRepository.count());
    }

    @Test
    @DisplayName("Exposition déjà dans la bande : demande terminée (DONE), signal du jour appliqué tel quel")
    void inBandIsDone() {
        returnSwitch(true);
        userSettingsService.setModulationSettings(alice, 0, 100, 1.0, 0.0);
        AssetAffectation btc = presetsAllAssets().get("BTC");
        RainbowLiveBinding link = bind(btc, 0, 100);
        reading = reading(PortfolioStatus.OK, 1000.0, Map.of("BTC", 0.4));
        returnService.create(alice.getId(), ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 100, LAST_DAY);

        service.runPass(ASOF_2355);

        assertEquals(RainbowLiveAction.BUY, live2355(link).getActionType());
        assertEquals(ReturnStatus.DONE, returnService.historyOf(alice.getId()).getFirst().getStatus());
        assertEquals(0, returnDayRepository.count());
    }

    @Test
    @DisplayName("Changement de bande : l'ancienne demande est annulée (CANCELLED), aucun ordre de retour")
    void bandChangeCancels() {
        returnSwitch(true);
        RainbowLiveBinding link = overExposedLink();
        returnService.create(alice.getId(), ReturnDirection.SELL, ReturnMode.IMMEDIATE, null, 0, 20, LAST_DAY);

        service.runPass(ASOF_2355);

        assertTrue(live2355(link).getModulation() == null || !live2355(link).getModulation().contains("\"applied\":true"));
        assertEquals(ReturnStatus.CANCELLED, returnService.historyOf(alice.getId()).getFirst().getStatus());
    }
}
