package fr.ses10doigts.tradeIO5.service.expert.simulation;

import fr.ses10doigts.tradeIO5.repository.portfolio.PortfolioSnapshotRepository;
import fr.ses10doigts.tradeIO5.model.enumerate.MacroMode;
import fr.ses10doigts.tradeIO5.service.modulation.MacroInfluence;
import fr.ses10doigts.tradeIO5.service.macro.insight.MacroScoreService;
import org.springframework.beans.factory.ObjectProvider;
import fr.ses10doigts.tradeIO5.model.dto.expert.EpisodeDtos;
import fr.ses10doigts.tradeIO5.model.dto.expert.ExpertSimulationDtos.ResultLineDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.DrawdownDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.DrawdownMeasureDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.DrawdownVerdictDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.ExpertSimulationDtos.SetDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullAssetChartDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullLinkParamsDto;
import fr.ses10doigts.tradeIO5.model.entity.user.StartingProfile;
import fr.ses10doigts.tradeIO5.service.UserModulationService;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullDefaultsDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullLinkMetaDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullMetaDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullOrderDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullRequest;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.ReturnSpec;
import fr.ses10doigts.tradeIO5.configuration.initializer.ExecutionControlInitializer;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.service.modulation.ModulationDefaults;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullSeriesDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.FullSimulationResultDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.LinkDefaultDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.LinkOverride;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.MacroResultDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.MacroVariantDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.ModulationDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.ModulationLimitsDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.PolicySpec;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.WalletChoiceDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.WalletValueDto;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.AssetAffectation;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBindingRun;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveRun;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRunRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveRunRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.MarketDataProviderLimits;
import fr.ses10doigts.tradeIO5.service.dca.atr.AthCap;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrDataset;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.AffectationConfigResolver;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveCandleSource;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveSlot;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveTrendConfigs;
import fr.ses10doigts.tradeIO5.service.expert.ExpertApiException;
import fr.ses10doigts.tradeIO5.service.expert.ExpertContext;
import fr.ses10doigts.tradeIO5.service.expert.ExpertValidationException;
import fr.ses10doigts.tradeIO5.service.expert.RainbowPresetService;
import fr.ses10doigts.tradeIO5.service.expert.TrendPresetService;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ExpertPreset;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PresetRegime;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowPreset;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.TrendPreset;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowPresetRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.TrendPresetRepository;
import fr.ses10doigts.tradeIO5.service.expert.simulation.policy.ModulationPolicies;
import fr.ses10doigts.tradeIO5.service.expert.simulation.policy.ModulationPolicy;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.market.dataset.DailyDataset;
import fr.ses10doigts.tradeIO5.service.modulation.RainbowModulationControlService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Simulateur complet de l'Espace Expert (type {@link SimulationType#FULL}) : rejeu LIBRE des liens d'un wallet de l'utilisateur
 * ({@link MultiLinkReplayEngine} : cash et exposition communs, frais, minimum d'ordre, carry), même chaîne que le live, sur une plage
 * choisie. Différences assumées avec le rejeu de parité ({@link FullReplayService}, calé sur les runs live) : période = plage
 * demandée, cours de décision = clôture D1 du jour (le 23:55 n'existe pas dans l'historique), ATH et automate moon calculés sur
 * tout l'historique chargé avec démarrage à froid en début de plage (comme {@code SimulationEngine}), réglages de modulation
 * constants sur la plage, position de départ nulle (tout en USDC), bougies de la source du lien SANS fallback silencieux.
 * Le moteur, le signal ({@link LinkSignalReplay}), les coûts ({@link ReplayCostsFactory}) et les épisodes ({@link EpisodeSeries})
 * sont ceux du rejeu de parité. Aucune écriture, aucun ordre.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FullSimulationService {

    /** Identifiant d'« actif » des simulations de ce type (le wallet entier). */
    public static final String WHOLE_WALLET = "*";

    private static final double EPSILON = 1e-9;

    private final RainbowLiveBindingRepository bindingRepository;
    private final RainbowLiveBindingRunRepository bindingRunRepository;
    private final RainbowLiveRunRepository liveRunRepository;
    private final AffectationConfigResolver configResolver;
    private final DailyDataLoader loader;
    private final DomainClock clock;
    private final UserTradingSettingsService settingsService;
    private final RainbowModulationControlService modulationControl;
    private final ReplayCostsFactory costsFactory;
    private final EpisodeResultStore episodeStore;
    private final PortfolioSnapshotRepository snapshotRepository;
    private final SimulationEligibility eligibility;
    private final UserModulationService userModulation;
    private final TrendPresetService trendPresets;
    private final RainbowPresetService rainbowPresets;
    private final TrendPresetRepository trendRepository;
    private final RainbowPresetRepository rainbowRepository;
    private final ObjectProvider<MacroScoreService> macroScoreProvider;

    /** Coûts dont la mise minimale des liens surchargés par l'utilisateur remplace celle du lien (les autres sont inchangées). */
    static MultiLinkReplayEngine.Costs withMinBuy(MultiLinkReplayEngine.Costs costs, Plan plan) {
        Map<Long, Double> minBuy = new HashMap<>(costs.minBuyUsd());
        plan.links().stream().filter(l -> l.minBuyUsd() != null).forEach(l -> minBuy.put(l.bindingId(), l.minBuyUsd()));
        return new MultiLinkReplayEngine.Costs(costs.orders(), minBuy, costs.preferredRoute());
    }

    /** Lien retenu par la validation synchrone ; {@code baseAmount} / {@code bagPercent} nuls = ceux du lien. */
    public record PlannedLink(Long bindingId, String asset, MarketDataSource source, int requiredPoints, Double baseAmount,
                              Double bagPercent, Long trendPresetId, Long rainbowUpId, Long rainbowDownId, Double minBuyUsd) {

        /** Sans surcharge de jeu de réglages : Affectation du lien. */
        public PlannedLink(Long bindingId, String asset, MarketDataSource source, int requiredPoints, Double baseAmount,
                           Double bagPercent) {
            this(bindingId, asset, source, requiredPoints, baseAmount, bagPercent, null, null, null, null);
        }
    }

    /** Demande validée : tout est résolu sauf les données (bougies, wallet réel, coûts). */
    public record Plan(Long walletId, LocalDate from, LocalDate to, Double cash0, ModulationSettings settings, boolean withCosts,
                       List<PlannedLink> links, PolicySpec policy, AthCap athCap, MultiLinkReplayEngine.ReturnReplay returnReplay) {

        /** Sans demande de retour dans la bande. */
        public Plan(Long walletId, LocalDate from, LocalDate to, Double cash0, ModulationSettings settings, boolean withCosts,
                    List<PlannedLink> links, PolicySpec policy, AthCap athCap) {
            this(walletId, from, to, cash0, settings, withCosts, links, policy, athCap, null);
        }

        /** Sans plafond de mise ATH. */
        public Plan(Long walletId, LocalDate from, LocalDate to, Double cash0, ModulationSettings settings, boolean withCosts,
                    List<PlannedLink> links, PolicySpec policy) {
            this(walletId, from, to, cash0, settings, withCosts, links, policy, null);
        }

        /** Sans politique de modulation. */
        public Plan(Long walletId, LocalDate from, LocalDate to, Double cash0, ModulationSettings settings, boolean withCosts,
                    List<PlannedLink> links) {
            this(walletId, from, to, cash0, settings, withCosts, links, null);
        }
    }

    /**
     * Données chargées d'une demande (liens, bougies, capital, coûts) : un même chargement peut alimenter plusieurs rejeux
     * ({@link PolicyCompareService}). {@code metas} / {@code dsByLink} servent à l'assemblage du résultat complet.
     */
    public record Loaded(List<MultiLinkReplayEngine.Link> links, List<FullLinkMetaDto> metas, Map<Long, RainbowAtrDataset> dsByLink,
                  double cash0, MultiLinkReplayEngine.Costs costs, List<String> warnings, Map<LocalDate, Double> macroScores,
                  OutsideWallets outside) {
    }

    /** Rappels du thread de calcul : changements d'état de la simulation et annulation. */
    public record Hooks(Runnable loading, Runnable computing, BooleanSupplier cancelled) {
    }

    // ---------------------------------------------------------------- défauts du formulaire

    /** Ce que l'écran préremplit : wallet, valeur réelle, liens, modulation effective et bornes admin (lecture base seule). */
    @Transactional(readOnly = true)
    public FullDefaultsDto defaults(ExpertContext ctx, Long walletId) {
        User user = ctx.user();
        List<RainbowLiveBinding> all = bindingRepository.findByUserOrderByPriorityAscAssetSymbolAsc(user);
        List<WalletChoiceDto> wallets = new ArrayList<>();
        Set<Long> seen = new java.util.HashSet<>();
        for (RainbowLiveBinding b : all) {
            if (seen.add(b.getWallet().getId())) {
                wallets.add(new WalletChoiceDto(b.getWallet().getId(), b.getWallet().getName(), exchangeOf(b.getWallet())));
            }
        }
        RainbowModulationControl limits = modulationControl.current();
        ModulationSettings m = settingsService.effectiveSettings(user);
        LocalDate to = lastClosedDay();
        ModulationLimitsDto limitsDto = new ModulationLimitsDto(limits.getRegulationMarginPct().doubleValue(),
                limits.getBiasMax().doubleValue(), limits.getPowerMin().doubleValue(), limits.getPowerMax().doubleValue(),
                limits.getMinBandWidthPts().doubleValue());
        ModulationDto modulation = new ModulationDto(m.exposureMin(), m.exposureMax(), m.power(), m.bias(), m.regulationMarginPct(),
                m.macro().mode().name(), m.macro().intensity());
        if (all.isEmpty()) {
            return new FullDefaultsDto(null, null, null, List.of(), null, List.of(), modulation, limitsDto,
                    to.minusMonths(ExpertSimulationSettings.DEFAULT_RANGE_MONTHS), to, true);
        }
        Long chosen = pickWallet(all, walletId);
        List<RainbowLiveBinding> inWallet = all.stream().filter(b -> b.getWallet().getId().equals(chosen)).toList();
        Wallet wallet = inWallet.getFirst().getWallet();
        List<LinkDefaultDto> links = inWallet.stream().map(b -> {
            String reason = unusableReason(b);
            AssetAffectation a = b.getAffectation();
            MarketDataSource source = LiveCandleSource.of(b.getWallet());
            return new LinkDefaultDto(b.getId(), b.getAssetSymbol(), b.getAffectation() == null ? null : b.getAffectation().displayName(),
                    source == null ? null : source.name(), b.getPriority(), b.getBagPercent(), b.getBaseAmount(), reason == null, reason,
                    a == null || a.getTrendPreset() == null ? null : a.getTrendPreset().getId(),
                    a == null || a.getRainbowUp() == null ? null : a.getRainbowUp().getId(),
                    a == null || a.getRainbowDown() == null ? null : a.getRainbowDown().getId());
        }).toList();
        return new FullDefaultsDto(chosen, wallet.getName(), exchangeOf(wallet), wallets, walletValue(inWallet), links, modulation,
                limitsDto, to.minusMonths(ExpertSimulationSettings.DEFAULT_RANGE_MONTHS), to, true);
    }

    /**
     * Valeur du wallet réel d'après le dernier snapshot live de chaque lien : cash = celui du snapshot le plus récent, position de
     * chaque actif = celle de son lien, au dernier cours enregistré par le live. Un actif sans cours enregistré est ignoré.
     */
    private WalletValueDto walletValue(List<RainbowLiveBinding> bindings) {
        List<RainbowLiveBindingRun> latest = bindings.isEmpty() ? List.of() : bindingRunRepository.latestByBindings(bindings).stream()
                .filter(r -> r.getLive() != null && r.getLive().hasLiveSnapshot()).toList();
        if (latest.isEmpty()) {
            return new WalletValueDto(0.0, 0.0, 0.0, null, Map.of());
        }
        RainbowLiveBindingRun newest = latest.stream().max(Comparator.comparing(RainbowLiveBindingRun::getDay)
                .thenComparing(r -> r.getLive().getFetchedAt() == null ? Instant.EPOCH : r.getLive().getFetchedAt())).orElseThrow();
        double cash = nz(newest.getLive().getCashUsd());
        List<AssetAffectation> affectations = bindings.stream().map(RainbowLiveBinding::getAffectation)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, Double> priceByAffectation = new HashMap<>();
        if (!affectations.isEmpty()) {
            for (RainbowLiveRun run : liveRunRepository.latestByAffectations(affectations)) {
                if (run.getSignal() == null) {
                    continue;
                }
                Double p = run.getSignal().getActionPrice() != null ? run.getSignal().getActionPrice() : run.getSignal().getClose();
                if (p != null && p > 0) {
                    priceByAffectation.put(run.getAffectation().getId(), p);
                }
            }
        }
        Map<String, Double> quantities = new LinkedHashMap<>();
        double assets = 0.0;
        for (RainbowLiveBindingRun run : latest) {
            RainbowLiveBinding b = run.getBinding();
            double qty = nz(run.getLive().getPositionQty());
            Double price = b.getAffectation() == null ? null : priceByAffectation.get(b.getAffectation().getId());
            quantities.put(b.getAssetSymbol(), qty);
            if (price != null) {
                assets += qty * price;
            }
        }
        return new WalletValueDto(cash, assets, cash + assets, newest.getDay(), quantities);
    }

    // ---------------------------------------------------------------- validation synchrone

    /** Valide la demande (champs, liens, wallet, historique atteignable) ; aucune donnée de marché n'est lue. */
    @Transactional(readOnly = true)
    public Plan resolve(ExpertContext ctx, FullRequest request) {
        FullRequest req = request == null ? new FullRequest(null, null, null, null, null, null, null, null, null, null, null, null) : request;
        Map<String, String> errors = new LinkedHashMap<>();
        if (req.cash0() != null && !(Double.isFinite(req.cash0()) && req.cash0() > 0)) {
            errors.put("cash0", "doit être un montant > 0");
        }
        LocalDate to = req.to() != null && !req.to().isAfter(lastClosedDay()) ? req.to() : lastClosedDay();
        LocalDate from = req.from() != null ? req.from() : to.minusMonths(ExpertSimulationSettings.DEFAULT_RANGE_MONTHS);
        if (from.isAfter(to)) {
            errors.put("from", "doit précéder la fin de plage (to)");
        }
        Map<Long, LinkOverride> overrides = new HashMap<>();
        if (req.links() != null) {
            for (LinkOverride ov : req.links()) {
                if (ov == null || ov.bindingId() == null) {
                    errors.put("links", "bindingId obligatoire pour chaque lien");
                    continue;
                }
                overrides.put(ov.bindingId(), ov);
                if (ov.baseAmount() != null && !(Double.isFinite(ov.baseAmount()) && ov.baseAmount() > 0)) {
                    errors.put("links[" + ov.bindingId() + "].baseAmount", "doit être > 0");
                }
                if (ov.bagPercent() != null && !(Double.isFinite(ov.bagPercent()) && ov.bagPercent() > 0 && ov.bagPercent() <= 100)) {
                    errors.put("links[" + ov.bindingId() + "].bagPercent", "doit être dans ]0 ; 100]");
                }
                if (ov.minBuyUsd() != null && !(Double.isFinite(ov.minBuyUsd()) && ov.minBuyUsd() > 0)) {
                    errors.put("links[" + ov.bindingId() + "].minBuyUsd", "doit être > 0");
                }
            }
        }
        ModulationSettings base = settingsService.effectiveSettings(ctx.user());
        ModulationSettings settings = new ModulationSettings(
                req.exposureMin() != null ? req.exposureMin() : base.exposureMin(),
                req.exposureMax() != null ? req.exposureMax() : base.exposureMax(),
                req.power() != null ? req.power() : base.power(),
                req.bias() != null ? req.bias() : base.bias(),
                req.regulationMarginPct() != null ? req.regulationMarginPct() : base.regulationMarginPct(),
                macroOf(req, base, errors), base.assetCaps());
        try {
            settingsService.validateModulation(settings.exposureMin(), settings.exposureMax(), settings.power(), settings.bias(),
                    settings.regulationMarginPct());
        } catch (IllegalArgumentException e) {
            errors.put("modulation", e.getMessage());
        }
        if (req.policy() != null) {
            try {
                ModulationPolicies.from(req.policy());
            } catch (ExpertValidationException e) {
                errors.putAll(e.getFields());
            }
        }
        AthCap athCap = null;
        try {
            athCap = AthCapResolver.resolve(req.athCap(), AthCapResolver.FIELD);
        } catch (ExpertValidationException e) {
            errors.putAll(e.getFields());
        }
        MultiLinkReplayEngine.ReturnReplay returnReplay = returnReplayOf(req.returnRequest(), settings, from, to, errors);
        List<RainbowLiveBinding> all = bindingRepository.findByUserOrderByPriorityAscAssetSymbolAsc(ctx.user());
        if (all.isEmpty()) {
            throw new ExpertApiException(ExpertApiException.Code.BINDING_NOT_FOUND, "Aucun lien : reliez un actif à un wallet avant de simuler");
        }
        Long walletId = pickWallet(all, req.walletId());
        if (req.walletId() != null && all.stream().noneMatch(b -> b.getWallet().getId().equals(req.walletId()))) {
            throw new ExpertApiException(ExpertApiException.Code.BINDING_NOT_FOUND, "Aucun lien pour le wallet #" + req.walletId());
        }
        Map<Long, RainbowLiveBinding> byId = new HashMap<>();
        all.forEach(b -> byId.put(b.getId(), b));
        for (Long id : overrides.keySet()) {
            RainbowLiveBinding b = byId.get(id);
            if (b == null) {
                errors.put("links[" + id + "]", "lien inconnu");
            } else if (!b.getWallet().getId().equals(walletId)) {
                errors.put("links[" + id + "]", "lien d'un autre wallet (cash commun : un seul wallet par simulation)");
            }
        }
        List<PlannedLink> planned = new ArrayList<>();
        int days = (int) ChronoUnit.DAYS.between(from, to) + 1;
        for (RainbowLiveBinding b : all) {
            if (!b.getWallet().getId().equals(walletId)) {
                continue;
            }
            LinkOverride ov = overrides.get(b.getId());
            if (ov != null && Boolean.FALSE.equals(ov.enabled())) {
                continue;
            }
            AssetAffectation eff = effectiveAffectation(ctx, b, ov, errors);
            String reason = unusableReason(eff);
            if (reason != null) {
                if (ov != null) {
                    errors.put("links[" + b.getId() + "]", b.getAssetSymbol() + " : " + reason);
                }
                continue;
            }
            MarketDataSource source = LiveCandleSource.of(b.getWallet());
            int required = requiredPoints(eff) + Math.max(0, days);
            if (!errors.containsKey("from") && eligibility.unreachable(b.getAssetSymbol(), source, required)) {
                throw insufficient(required, 0, source == null ? null : source.name());
            }
            planned.add(new PlannedLink(b.getId(), b.getAssetSymbol(), source, required, ov == null ? null : ov.baseAmount(),
                    ov == null ? null : ov.bagPercent(), ov == null ? null : ov.trendPresetId(), ov == null ? null : ov.rainbowUpId(),
                    ov == null ? null : ov.rainbowDownId(), ov == null ? null : ov.minBuyUsd()));
        }
        if (planned.isEmpty() && errors.isEmpty()) {
            errors.put("links", "aucun lien actif sélectionné (affectation complète requise)");
        }
        if (!errors.isEmpty()) {
            throw new ExpertValidationException(errors);
        }
        return new Plan(walletId, from, to, req.cash0(), settings, req.withCosts() == null || req.withCosts(), planned, req.policy(), athCap,
                returnReplay);
    }

    /** Influence macro demandée, sinon celle de l'utilisateur ; contrôlée contre le plafond admin. */
    private MacroInfluence macroOf(FullRequest req, ModulationSettings base, Map<String, String> errors) {
        if (req.macroMode() == null && req.macroIntensity() == null) {
            return base.macro();
        }
        MacroMode mode = req.macroMode() == null ? base.macro().mode() : enumOf(MacroMode.class, req.macroMode(), "macroMode", errors);
        double intensity = req.macroIntensity() == null ? base.macro().intensity() : req.macroIntensity();
        if (mode == null) {
            return MacroInfluence.OFF;
        }
        if (mode == MacroMode.OFF) {
            return new MacroInfluence(mode, intensity);
        }
        try {
            settingsService.validateMacro(mode, intensity);
        } catch (IllegalArgumentException e) {
            errors.put("macroIntensity", e.getMessage());
        }
        return new MacroInfluence(mode, intensity);
    }

    /**
     * Valide la demande de retour dans la bande (facultative) : sens, mode, jour de départ dans la plage, bande (défaut : celle de la
     * simulation), prix limite, plafonds dédiés (défaut : plafonds absolus actuels de l'exécution). Erreurs ajoutées à {@code errors}.
     */
    private static MultiLinkReplayEngine.ReturnReplay returnReplayOf(ReturnSpec spec, ModulationSettings settings, LocalDate from,
                                                                    LocalDate to, Map<String, String> errors) {
        if (spec == null) {
            return null;
        }
        ReturnDirection direction = enumOf(ReturnDirection.class, spec.direction(), "returnRequest.direction", errors);
        ReturnMode mode = enumOf(ReturnMode.class, spec.mode(), "returnRequest.mode", errors);
        LocalDate startDay = spec.startDay() != null ? spec.startDay() : from;
        if (startDay.isBefore(from) || startDay.isAfter(to)) {
            errors.put("returnRequest.startDay", "doit être dans la plage simulée");
        }
        double limitPct = spec.limitPct() == null ? 0.0 : spec.limitPct();
        if (!Double.isFinite(limitPct) || limitPct < 0) {
            errors.put("returnRequest.limitPct", "doit être un % de mouvement >= 0 (0 = régulation immédiate)");
        }
        double bandMin = spec.bandMin() != null ? spec.bandMin() : settings.exposureMin();
        double bandMax = spec.bandMax() != null ? spec.bandMax() : settings.exposureMax();
        if (!(Double.isFinite(bandMin) && Double.isFinite(bandMax) && bandMin >= ModulationDefaults.EXPOSURE_FLOOR_PCT
                && bandMax <= ModulationDefaults.EXPOSURE_CEILING_PCT && bandMin < bandMax)) {
            errors.put("returnRequest.band", "bande invalide (0 <= min < max <= 100)");
        }
        double dayCap = spec.dayCapUsd() != null ? spec.dayCapUsd() : ExecutionControlInitializer.DEFAULT_RETURN_MAX_DAY_USD.doubleValue();
        double orderCap = spec.orderCapUsd() != null ? spec.orderCapUsd()
                : ExecutionControlInitializer.DEFAULT_RETURN_MAX_ORDER_USD.doubleValue();
        if (!(Double.isFinite(dayCap) && dayCap >= 0)) {
            errors.put("returnRequest.dayCapUsd", "doit être >= 0");
        }
        if (!(Double.isFinite(orderCap) && orderCap >= 0)) {
            errors.put("returnRequest.orderCapUsd", "doit être >= 0");
        }
        double minLinkValue = spec.minLinkValueUsd() != null ? spec.minLinkValueUsd() : ModulationDefaults.RETURN_MIN_LINK_VALUE_USD.doubleValue();
        if (!(Double.isFinite(minLinkValue) && minLinkValue >= 0)) {
            errors.put("returnRequest.minLinkValueUsd", "doit être >= 0 (0 = aucun filtre)");
        }
        if (direction == null || mode == null || errors.keySet().stream().anyMatch(k -> k.startsWith("returnRequest"))) {
            return null;
        }
        return new MultiLinkReplayEngine.ReturnReplay(direction, mode, startDay, limitPct, bandMin, bandMax, dayCap, orderCap,
                minLinkValue);
    }

    private static <E extends Enum<E>> E enumOf(Class<E> type, String value, String field, Map<String, String> errors) {
        try {
            return Enum.valueOf(type, value == null ? "" : value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            errors.put(field, "valeurs possibles : " + java.util.Arrays.toString(type.getEnumConstants()));
            return null;
        }
    }

    // ---------------------------------------------------------------- calcul

    /**
     * Charge les bougies de chaque lien (sa source, sans fallback), rejoue le wallet et assemble le résultat. Appelé par le thread de
     * calcul de {@link ExpertSimulationService} ; renvoie {@code null} si la simulation a été annulée.
     * Transaction en écriture (pas readOnly) : le chargement des bougies alimente le cache DB des candles.
     */
    @Transactional
    public FullSimulationResultDto compute(User user, Plan plan, Hooks hooks) {
        Loaded data = load(user, plan, hooks);
        if (data == null) {
            return null;
        }
        List<MultiLinkReplayEngine.Link> links = data.links();
        List<String> warnings = data.warnings();
        double cash0 = data.cash0();
        MultiLinkReplayEngine.Costs costs = data.costs();
        Map<Long, RainbowAtrDataset> dsByLink = data.dsByLink();
        List<FullLinkMetaDto> metas = data.metas();
        ModulationPolicy policy = plan.policy() == null ? null : ModulationPolicies.from(plan.policy());
        hooks.computing().run();
        MultiLinkReplayEngine.Result result = run(data, plan.settings(), policy, plan.athCap(), plan.returnReplay());
        if (result.walletDays().isEmpty()) {
            throw new ExpertValidationException("from", "aucun jour rejouable dans la plage (SMA / ATR pas encore définis)");
        }
        boolean withCosts = costs != null;
        warnings.add("Cours de décision = clôture D1 du jour (le live décide à 23:55 sur la bougie ouverte) : écart assumé vs la prod.");
        warnings.add(policy == null
                ? "Départ 100 % USDC, sans apport ; réglages de modulation constants sur la plage ; actifs détenus sans lien exclus."
                : "Départ 100 % USDC, sans apport ; réglages de modulation pilotés par la politique " + policy.label()
                + " (bornes admin appliquées) ; actifs détenus sans lien exclus.");
        if (withCosts) {
            warnings.add("Frais, spread et slippage estimés : barème actuel (cache des frais 24 h, un carnet public par instrument "
                    + "lu au lancement) appliqué à toute la période.");
        } else {
            warnings.add("Sans frais : ni frais, ni minimum d'ordre, ni carry.");
        }
        List<EpisodeTimeline.AssetSeries> episodeSeries = EpisodeSeries.build(result, links);
        LocalDate first = result.walletDays().getFirst().day();
        LocalDate last = result.walletDays().getLast().day();
        List<String> notes = new ArrayList<>(warnings);
        notes.add("Rejeu libre (wallet simulé en continu) " + (withCosts ? "avec" : "sans") + " frais ; PnL au prix moyen pondéré, "
                + "position d'ouverture valorisée au cours du 1er jour de la plage.");
        EpisodeResultStore.Stored stored = episodeStore.put(user.getId(), episodeSeries, first, last, notes);
        EpisodeDtos.EpisodeReportDto episodes = FullReplayService.report(stored, first, last);
        FullMetaDto meta = new FullMetaDto(plan.walletId(), first, last, cash0, withCosts, new ModulationDto(plan.settings().exposureMin(),
                plan.settings().exposureMax(), plan.settings().power(), plan.settings().bias(), plan.settings().regulationMarginPct(), plan.settings().macro().mode().name(),
                plan.settings().macro().intensity()),
                metas, warnings, policy == null ? null : policy.label(), plan.athCap() == null ? null : plan.athCap().label(),
                metas.stream().map(FullLinkMetaDto::foreignUntil).filter(java.util.Objects::nonNull).max(LocalDate::compareTo).orElse(null));
        FullSeriesDto series = series(result, links);
        DrawdownDto drawdown = drawdown(series, userModulation.profileOf(user), modulationControl.current());
        List<ResultLineDto> lines = ResultTable.build(result, drawdown, withCosts);
        meta.warnings().add("Drawdown mesuré sur la plage simulée (valeur totale du wallet, cash USDC inclus) ; plus haut initial = capital de "
                + "départ ; signalement seul, aucun effet sur les ordres.");
        MacroResultDto macro = plan.settings().macro().active() ? macroResult(data, plan, result) : null;
        if (macro != null) {
            meta.warnings().add(data.macroScores().isEmpty()
                    ? "Influence macro : aucun score disponible sur la plage, sans effet."
                    : "Influence macro : score reconstitué jour par jour (taux réel décalé d'un jour) ; bornes de la jauge non calibrées.");
        }
        return new FullSimulationResultDto(meta, series, assetCharts(result, links, dsByLink), lines, episodes, drawdown, macro);
    }

    /** Un rejeu du wallet chargé avec la politique et le plafond de mise ATH donnés ({@code null} = réglages constants / aucun plafond). */
    MultiLinkReplayEngine.Result run(Loaded data, ModulationSettings settings, ModulationPolicy policy, AthCap athCap) {
        return run(data, settings, policy, athCap, null);
    }

    /** Idem avec une demande de retour dans la bande ({@code null} = aucune : résultat identique au rejeu sans demande). */
    MultiLinkReplayEngine.Result run(Loaded data, ModulationSettings settings, ModulationPolicy policy, AthCap athCap,
                                     MultiLinkReplayEngine.ReturnReplay returnReplay) {
        return MultiLinkReplayEngine.run(new MultiLinkReplayEngine.Input(data.links(), data.cash0(), settings,
                modulationControl.current(), Map.of(), Map.of(), Map.of(), Map.of(), data.costs(), policy, athCap, null, returnReplay)
                .withMacroScores(data.macroScores()).withOutside(data.outside()));
    }

    /** Rejoue Off / A / B / C à la même intensité sur les données chargées ; {@code chosen} est le rejeu déjà calculé. */
    private MacroResultDto macroResult(Loaded data, Plan plan, MultiLinkReplayEngine.Result chosen) {
        ModulationSettings s = plan.settings();
        double intensity = s.macro().intensity();
        List<MacroVariantDto> variants = new ArrayList<>();
        for (MacroMode mode : MacroMode.values()) {
            MultiLinkReplayEngine.Result r = chosen;
            if (mode != s.macro().mode()) {
                ModulationSettings variant = new ModulationSettings(s.exposureMin(), s.exposureMax(), s.power(), s.bias(),
                        s.regulationMarginPct(), new MacroInfluence(mode, intensity), s.assetCaps());
                r = run(data, variant, plan.policy() == null ? null : ModulationPolicies.from(plan.policy()), plan.athCap(),
                        plan.returnReplay());
            }
            variants.add(variantOf(mode, r));
        }
        List<Double> scores = chosen.walletDays().stream().map(w -> data.macroScores().get(w.day())).toList();
        return new MacroResultDto(intensity, scores, variants);
    }

    private static MacroVariantDto variantOf(MacroMode mode, MultiLinkReplayEngine.Result r) {
        List<LocalDate> days = r.walletDays().stream().map(MultiLinkReplayEngine.WalletDay::day).toList();
        List<Double> totals = r.walletDays().stream().map(MultiLinkReplayEngine.WalletDay::totalValue).toList();
        double exposure = r.walletDays().stream().filter(w -> w.totalValue() > 0)
                .mapToDouble(w -> 100.0 * w.assetsValue() / w.totalValue()).average().orElse(0.0);
        double bought = r.trades().stream().filter(x -> x.qtyDelta() > 0).mapToDouble(x -> -x.cashDelta()).sum();
        double sold = r.trades().stream().filter(x -> x.qtyDelta() < 0).mapToDouble(MultiLinkReplayEngine.TradeDay::cashDelta).sum();
        int orders = (int) r.trades().stream().filter(x -> x.qtyDelta() != 0).count();
        return new MacroVariantDto(mode.name(), r.finalValue(), DrawdownMeter.measure(days, totals).maxPct(), exposure, bought, sold,
                orders, totals.stream().map(v -> Math.round(v * 100.0) / 100.0).toList());
    }

    /** Score jour par jour sur la plage, seulement si l'influence macro est demandée ; source en panne => aucun effet. */
    private Map<LocalDate, Double> macroScoresFor(Plan plan) {
        MacroScoreService scores = macroScoreProvider.getIfAvailable();
        if (scores == null || !plan.settings().macro().active()) {
            return Map.of();
        }
        try {
            return scores.scores(plan.from(), plan.to());
        } catch (RuntimeException e) {
            log.warn("Simulateur : score macro indisponible ({})", e.getClass().getSimpleName());
            return Map.of();
        }
    }

    /**
     * Charge les bougies de chaque lien (sa source, sans fallback) et résout capital et coûts ; {@code null} si annulé. Transaction
     * de l'appelant (le chargement alimente le cache DB des candles).
     */
    public Loaded load(User user, Plan plan, Hooks hooks) {
        hooks.loading().run();
        Map<Long, RainbowLiveBinding> byId = new HashMap<>();
        bindingRepository.findByUserOrderByPriorityAscAssetSymbolAsc(user).forEach(b -> byId.put(b.getId(), b));
        List<String> warnings = new ArrayList<>();
        List<MultiLinkReplayEngine.Link> links = new ArrayList<>();
        List<RainbowLiveBinding> bindings = new ArrayList<>();
        List<FullLinkMetaDto> metas = new ArrayList<>();
        Map<Long, List<MarketData>> candlesByLink = new HashMap<>();
        Map<Long, RainbowAtrDataset> dsByLink = new HashMap<>();
        double refAmount = 0.0;
        for (PlannedLink pl : plan.links()) {
            RainbowLiveBinding b = byId.get(pl.bindingId());
            AssetAffectation aff = b == null ? null : effectiveAffectation(b, pl);
            if (b == null || unusableReason(aff) != null) {
                throw new ExpertValidationException("links[" + pl.bindingId() + "]", "lien retiré ou devenu inexploitable depuis la demande");
            }
            DailyDataset daily = loader.load(pl.asset(), pl.source());
            if (hooks.cancelled().getAsBoolean()) {
                return null;
            }
            LocalDate foreignUntil = daily.foreignUntil();
            if (daily.substituted()) { // calcul autorisé, signalé : tout ce lien est calculé sur des bougies d'un autre provider
                warnings.add(pl.asset() + " : source " + pl.source() + " indisponible, bougies servies par " + daily.source()
                        + " (substitution) : tout ce lien est calculé sur des données d'un autre provider (zone grisée), ne pas conclure dessus.");
            } else if (foreignUntil != null && !foreignUntil.isBefore(plan.from())) {
                warnings.add(pl.asset() + " : historique complété chez Binance jusqu'au " + foreignUntil
                        + " (zone grisée) : ne pas conclure sur cette période.");
            }
            List<MarketData> candles = closedCandles(daily);
            if (candles.size() < pl.requiredPoints()) {
                throw insufficient(pl.requiredPoints(), candles.size(), daily.source().name());
            }
            RainbowAtrDataset ds = RainbowAtrDataset.fromMarketData(candles);
            int startIdx = ReplayDays.firstIndexOnOrAfter(ds, plan.from());
            int endIdx = ReplayDays.lastIndexOnOrBefore(ds, plan.to());
            if (startIdx >= ds.size() || endIdx < startIdx) {
                throw new ExpertValidationException("from", "aucune bougie " + pl.asset() + " dans la plage demandée");
            }
            RainbowLiveTrendConfigs.Resolved cfg = configResolver.trendConfig(aff);
            int windowMonths = configResolver.analysisWindowMonths(aff);
            double bag = pl.bagPercent() != null ? pl.bagPercent() : b.getBagPercent();
            Double baseAmount = pl.baseAmount() != null ? pl.baseAmount() : b.getBaseAmount();
            LiveSlot slot = new LiveSlot(b.getId(), aff.getId(), pl.asset(), b.getWallet().getId(), b.getPriority(), bag, pl.source());
            // démarrage à froid en début de plage (engineStart = startIdx) : ATH et automate moon portés par tout l'historique chargé
            LinkSignalReplay.Config signal = new LinkSignalReplay.Config(ds, candles, cfg.trend(), cfg.range(), cfg.sets(), startIdx,
                    startIdx, endIdx, baseAmount, Map.of(), Map.of(), Set.of(), windowMonths);
            links.add(new MultiLinkReplayEngine.Link(slot, signal, 0.0));
            bindings.add(b);
            candlesByLink.put(b.getId(), candles);
            dsByLink.put(b.getId(), ds);
            refAmount = Math.max(refAmount, baseAmount != null ? baseAmount : cfg.bull().globals().baseAmount());
            int maxDepth = MarketDataProviderLimits.maxD1Candles(daily.source());
            if (maxDepth < MarketDataProviderLimits.MAX_D1_HISTORY_CANDLES && candles.size() >= maxDepth) {
                warnings.add(pl.asset() + " : historique plafonné par " + daily.source() + " (" + candles.size() + " bougies D1) : l'ATH et "
                        + "l'automate To the moon ne portent que sur cette profondeur.");
            }
            metas.add(new FullLinkMetaDto(b.getId(), pl.asset(), aff.displayName(), pl.source() == null ? null : pl.source().name(),
                    daily.source().name(), daily.providerSymbol(), daily.substituted(), b.getPriority(), bag, baseAmount,
                    ReplayDays.dayOf(ds.time(startIdx)), ReplayDays.dayOf(ds.time(endIdx)), candles.size(),
                    new FullLinkParamsDto(cfg.trend(), cfg.range(), windowMonths, java.util.Arrays.stream(cfg.sets())
                            .map(ps -> new SetDto(ps.name(), ps.tuning(), ps.globals())).toList()), foreignUntil));
        }
        // capital de départ : celui demandé, sinon la valeur du wallet réel
        double cash0;
        if (plan.cash0() != null) {
            cash0 = plan.cash0();
        } else {
            WalletValueDto wv = walletValue(bindings);
            cash0 = wv.total();
            if (cash0 <= 0) {
                throw new ExpertValidationException("cash0", "valeur du wallet réel inconnue ou nulle : indiquez un capital de départ");
            }
        }
        MultiLinkReplayEngine.Costs costs = null;
        if (plan.withCosts()) {
            try {
                costs = withMinBuy(costsFactory.build(bindings, refAmount).costs(), plan);
            } catch (RuntimeException e) {
                log.warn("Simulateur complet : coûts non rejoués : {}", e.getMessage());
                warnings.add("Coûts non rejoués (frais ou carnet indisponibles, aucun coût supposé) : " + e.getMessage());
            }
        }
        if (hooks.cancelled().getAsBoolean()) {
            return null;
        }
        OutsideWallets outside = OutsideWallets.constant(snapshotRepository.latestValuedByUser(user.getId()), plan.walletId());
        if (outside.constant().cash() + outside.constant().assetsValue() > 0.0) {
            warnings.add("Exposition globale : les autres wallets (dernier instantané : "
                    + Math.round(outside.constant().assetsValue()) + " USDC d'actifs, " + Math.round(outside.constant().cash())
                    + " USDC de cash) sont pris en compte, constants sur la plage.");
        }
        return new Loaded(links, metas, dsByLink, cash0, costs, warnings, macroScoresFor(plan), outside);
    }

    /** Bloc drawdown : mesures stratégie / DCA fixe et verdict de la stratégie face aux plafonds admin des 4 profils. */
    static DrawdownDto drawdown(FullSeriesDto series, StartingProfile userProfile, RainbowModulationControl control) {
        List<LocalDate> days = series.d().stream().map(LocalDate::parse).toList();
        DrawdownMeter.Measure strategy = DrawdownMeter.measure(days, series.wallet());
        DrawdownMeter.Measure fixed = DrawdownMeter.measure(days, series.fixed());
        List<DrawdownVerdictDto> verdicts = new ArrayList<>();
        control.drawdownCaps().forEach((profile, cap) -> {
            DrawdownMeter.Verdict v = DrawdownMeter.verdict(days, strategy, cap.doubleValue());
            verdicts.add(new DrawdownVerdictDto(profile.name(), v.capPct(), v.respected(), v.firstBreachDay(), v.maxOverrunPts()));
        });
        boolean selectable = userProfile != null && userProfile.selectable();
        return new DrawdownDto(strategy.drawdownPct().stream().map(x -> (Number) x).toList(),
                fixed.drawdownPct().stream().map(x -> (Number) x).toList(), measureDto(strategy), measureDto(fixed), verdicts,
                userProfile == null ? null : userProfile.name(), selectable ? userProfile.name() : null);
    }

    private static DrawdownMeasureDto measureDto(DrawdownMeter.Measure m) {
        return new DrawdownMeasureDto(m.maxPct(), m.peakDay(), m.troughDay(), m.recoveryDay(), m.longestUnderwaterDays(), m.lastPct());
    }

    // ---------------------------------------------------------------- assemblage du résultat

    private static FullSeriesDto series(MultiLinkReplayEngine.Result result, List<MultiLinkReplayEngine.Link> links) {
        List<String> d = new ArrayList<>();
        List<Number> wallet = new ArrayList<>();
        List<Number> fixed = new ArrayList<>();
        List<Number> cash = new ArrayList<>();
        List<Number> fixedCash = new ArrayList<>();
        List<Number> cashPct = new ArrayList<>();
        Map<String, List<Number>> value = new LinkedHashMap<>();
        Map<String, List<Number>> pct = new LinkedHashMap<>();
        for (MultiLinkReplayEngine.Link l : links) {
            value.put(l.slot().assetSymbol(), new ArrayList<>());
            pct.put(l.slot().assetSymbol(), new ArrayList<>());
        }
        Map<java.time.LocalDate, double[]> costByDay = new HashMap<>();
        for (MultiLinkReplayEngine.TradeDay t : result.trades()) {
            double[] c = costByDay.computeIfAbsent(t.day(), k -> new double[2]);
            c[0] += t.costUsdc();
            c[1] += t.fixedCostUsdc();
        }
        List<Number> costCum = new ArrayList<>();
        List<Number> fixedCostCum = new ArrayList<>();
        double cumCost = 0.0;
        double cumFixed = 0.0;
        for (MultiLinkReplayEngine.WalletDay w : result.walletDays()) {
            d.add(w.day().toString());
            wallet.add(w.totalValue());
            fixed.add(w.fixedValue());
            cash.add(w.cash());
            fixedCash.add(w.fixedCash());
            cashPct.add(w.totalValue() > 0 ? 100.0 * w.cash() / w.totalValue() : null);
            value.forEach((asset, list) -> list.add(w.value().getOrDefault(asset, 0.0)));
            pct.forEach((asset, list) -> list.add(w.totalValue() > 0 ? 100.0 * w.value().getOrDefault(asset, 0.0) / w.totalValue() : null));
            double[] c = costByDay.getOrDefault(w.day(), new double[2]);
            cumCost += c[0];
            cumFixed += c[1];
            costCum.add(cumCost);
            fixedCostCum.add(cumFixed);
        }
        return new FullSeriesDto(d, wallet, fixed, cash, fixedCash, value, pct, cashPct, costCum, fixedCostCum);
    }

    private static List<FullAssetChartDto> assetCharts(MultiLinkReplayEngine.Result result, List<MultiLinkReplayEngine.Link> links,
                                                       Map<Long, RainbowAtrDataset> dsByLink) {
        List<LocalDate> days = result.walletDays().stream().map(MultiLinkReplayEngine.WalletDay::day).toList();
        List<FullAssetChartDto> out = new ArrayList<>();
        for (MultiLinkReplayEngine.Link link : links) {
            Long id = link.slot().bindingId();
            RainbowAtrDataset ds = dsByLink.get(id);
            Map<LocalDate, MultiLinkReplayEngine.LinkDay> linkDay = new HashMap<>();
            result.linkDays().stream().filter(x -> x.bindingId().equals(id)).forEach(x -> linkDay.put(x.day(), x));
            Map<LocalDate, MultiLinkReplayEngine.TradeDay> tradeDay = new HashMap<>();
            result.trades().stream().filter(x -> x.bindingId().equals(id)).forEach(x -> tradeDay.put(x.day(), x));
            Map<LocalDate, MultiLinkReplayEngine.CostDay> costDay = new HashMap<>();
            result.costDays().stream().filter(x -> x.bindingId().equals(id)).forEach(x -> costDay.put(x.day(), x));
            List<Number> o = new ArrayList<>();
            List<Number> h = new ArrayList<>();
            List<Number> l = new ArrayList<>();
            List<Number> c = new ArrayList<>();
            List<Integer> regime = new ArrayList<>();
            List<Integer> active = new ArrayList<>();
            List<Integer> zone = new ArrayList<>();
            List<FullOrderDto> orders = new ArrayList<>();
            for (LocalDate day : days) {
                MultiLinkReplayEngine.LinkDay ld = linkDay.get(day);
                MultiLinkReplayEngine.TradeDay td = tradeDay.get(day);
                if (ld == null) {
                    o.add(null);
                    h.add(null);
                    l.add(null);
                    c.add(null);
                    regime.add(null);
                    active.add(null);
                    zone.add(null);
                    continue;
                }
                int i = ld.index();
                o.add(ds.open(i));
                h.add(ds.high(i));
                l.add(ds.low(i));
                c.add(ds.close(i));
                String reg = td == null ? null : td.regime();
                regime.add("UP".equals(reg) ? 1 : "DOWN".equals(reg) ? 2 : 0);
                active.add(td != null && td.regime() != null ? 1 : 0);
                zone.add(td == null ? -1 : td.zone());
                if (ld.wantedAction() != RainbowLiveAction.NONE) {
                    orders.add(order(day, ld, costDay.get(day)));
                }
            }
            out.add(new FullAssetChartDto(link.slot().assetSymbol(), id, o, h, l, c, regime, active, zone, orders,
                    AssetChartBuilder.build(id, link.slot().assetSymbol(), ds, result, result.cash0(), link.qty0(),
                            link.signal().sets())));
        }
        return out;
    }

    private static FullOrderDto order(LocalDate day, MultiLinkReplayEngine.LinkDay ld, MultiLinkReplayEngine.CostDay cost) {
        boolean passed = ld.action() == RainbowLiveAction.BUY || ld.action() == RainbowLiveAction.SELL;
        double amount = passed && ld.amountUsdc() != null ? ld.amountUsdc() : ld.wantedAmountUsdc();
        double qty = passed && ld.quantity() != null ? ld.quantity() : 0.0;
        if (!passed) {
            String reason = ld.blockReason() == null || ld.blockReason() == LiveBlockReason.NONE ? null : ld.blockReason().name();
            return new FullOrderDto(day.toString(), ld.wantedAction().name(), amount, qty, "BLOCKED", reason, 0.0);
        }
        String outcome = cost == null ? "OK" : cost.outcome();
        return new FullOrderDto(day.toString(), ld.action().name(), amount, qty, outcome, "OK".equals(outcome) ? null : outcome,
                cost == null ? 0.0 : cost.costUsdc());
    }

    // ---------------------------------------------------------------- outils

    private LocalDate lastClosedDay() {
        return clock.now().atOffset(ZoneOffset.UTC).toLocalDate().minusDays(1);
    }

    /** Bougies chronologiques sans la bougie du jour (UTC) encore ouverte. */
    private List<MarketData> closedCandles(DailyDataset daily) {
        Instant today = clock.now().truncatedTo(ChronoUnit.DAYS);
        return daily.dataset().getMarketDatas().stream()
                .filter(c -> c.getTimestamp().atZone(ZoneOffset.UTC).toInstant().isBefore(today))
                .sorted(Comparator.comparing(MarketData::getTimestamp)).toList();
    }

    /** Wallet demandé, sinon celui du 1er lien exploitable (priorité), sinon du 1er lien. */
    private static Long pickWallet(List<RainbowLiveBinding> all, Long requested) {
        if (requested != null) {
            return requested;
        }
        return all.stream().filter(b -> unusableReason(b) == null).findFirst().orElse(all.getFirst()).getWallet().getId();
    }

    private static String exchangeOf(Wallet wallet) {
        return wallet.getWebProviderCode() == null ? null : wallet.getWebProviderCode().name();
    }

    /** Cause pour laquelle un lien ne peut pas être rejoué ; {@code null} = exploitable (Trend + Rainbow UP + DOWN requis). */
    private static String unusableReason(RainbowLiveBinding b) {
        return unusableReason(b.getAffectation());
    }

    private static String unusableReason(AssetAffectation a) {
        if (a == null || a.getTrendPreset() == null || a.getRainbowUp() == null || a.getRainbowDown() == null) {
            return "affectation absente ou incomplète (Trend + Rainbow UP + Rainbow DOWN requis)";
        }
        return null;
    }

    /**
     * Affectation réellement rejouée (validation synchrone) : celle du lien, ou une copie non persistée dont les presets surchargés
     * remplacent ceux du lien. Chaque preset doit appartenir à l'actif du lien et être visible de l'utilisateur.
     */
    private AssetAffectation effectiveAffectation(ExpertContext ctx, RainbowLiveBinding b, LinkOverride ov, Map<String, String> errors) {
        if (ov == null || (ov.trendPresetId() == null && ov.rainbowUpId() == null && ov.rainbowDownId() == null)) {
            return b.getAffectation();
        }
        String k = "links[" + b.getId() + "].";
        TrendPreset t = ov.trendPresetId() == null ? null : trendPresets.get(ctx, ov.trendPresetId());
        RainbowPreset up = ov.rainbowUpId() == null ? null : rainbowPresets.get(ctx, ov.rainbowUpId());
        RainbowPreset down = ov.rainbowDownId() == null ? null : rainbowPresets.get(ctx, ov.rainbowDownId());
        checkAsset(errors, k + "trendPresetId", t, b);
        checkAsset(errors, k + "rainbowUpId", up, b);
        checkAsset(errors, k + "rainbowDownId", down, b);
        checkRegime(errors, k + "rainbowUpId", up, PresetRegime.UP);
        checkRegime(errors, k + "rainbowDownId", down, PresetRegime.DOWN);
        return customAffectation(b, t, up, down);
    }

    /** Même copie, au lancement (transaction du chargement) : presets relus par id, déjà validés par {@link #resolve}. */
    private AssetAffectation effectiveAffectation(RainbowLiveBinding b, PlannedLink pl) {
        if (pl.trendPresetId() == null && pl.rainbowUpId() == null && pl.rainbowDownId() == null) {
            return b.getAffectation();
        }
        return customAffectation(b,
                pl.trendPresetId() == null ? null : trendRepository.findById(pl.trendPresetId()).orElse(null),
                pl.rainbowUpId() == null ? null : rainbowRepository.findById(pl.rainbowUpId()).orElse(null),
                pl.rainbowDownId() == null ? null : rainbowRepository.findById(pl.rainbowDownId()).orElse(null));
    }

    private static void checkRegime(Map<String, String> errors, String field, RainbowPreset p, PresetRegime slot) {
        try {
            PresetRegime.requireSlot(p, slot, null);
        } catch (IllegalArgumentException e) {
            errors.put(field, e.getMessage());
        }
    }

    private static void checkAsset(Map<String, String> errors, String field, ExpertPreset p, RainbowLiveBinding b) {
        if (p != null && !b.getAssetSymbol().equals(p.getAssetSymbol())) {
            errors.put(field, "preset d'un autre actif (" + p.getAssetSymbol() + " ≠ " + b.getAssetSymbol() + ")");
        }
    }

    private static AssetAffectation customAffectation(RainbowLiveBinding b, TrendPreset t, RainbowPreset up, RainbowPreset down) {
        AssetAffectation base = b.getAffectation();
        TrendPreset trend = t != null ? t : base == null ? null : base.getTrendPreset();
        RainbowPreset u = up != null ? up : base == null ? null : base.getRainbowUp();
        RainbowPreset d = down != null ? down : base == null ? null : base.getRainbowDown();
        String name = "Sur mesure : " + (trend == null ? "?" : trend.getName()) + " · "
                + (u == null ? "?" : u.getName()) + (u != null && d != null && u.getId().equals(d.getId()) ? "" : " / " + (d == null ? "?" : d.getName()));
        Instant now = Instant.now();
        return AssetAffectation.builder().id(base == null ? null : base.getId()).user(base == null ? null : base.getUser())
                .assetSymbol(b.getAssetSymbol()).name(name).system(false).trendPreset(trend).rainbowUp(u).rainbowDown(d)
                .createdAt(now).updatedAt(now).build();
    }

    /** Historique D1 nécessaire à une Affectation : max des warm-ups Trend / Rainbow UP / Rainbow DOWN / fenêtre d'analyse. */
    private int requiredPoints(AssetAffectation aff) {
        RainbowLiveTrendConfigs.Resolved cfg = configResolver.trendConfig(aff);
        int window = configResolver.analysisWindowMonths(aff);
        return Math.max(SimulationEligibility.requiredPoints(cfg.trend(), cfg.bull().tuning(), window),
                SimulationEligibility.requiredPoints(cfg.trend(), cfg.bear().tuning(), window));
    }

    private static ExpertApiException insufficient(int required, int available, String provider) {
        Map<String, Object> details = new HashMap<>();
        details.put("requiredPoints", required);
        details.put("availablePoints", available);
        details.put("provider", provider);
        return new ExpertApiException(ExpertApiException.Code.ELIGIBILITY_INSUFFICIENT,
                "Historique insuffisant : " + required + " bougies D1 requises (warm-up + plage), " + available + " disponibles"
                        + (provider == null ? "" : " chez " + provider), details);
    }

    private static double nz(Double v) {
        return v == null ? 0.0 : v;
    }
}
