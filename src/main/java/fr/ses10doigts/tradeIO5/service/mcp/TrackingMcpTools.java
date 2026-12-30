package fr.ses10doigts.tradeIO5.service.mcp;

import com.fasterxml.jackson.core.JsonProcessingException;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.AssetDto;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.PlanDto;
import fr.ses10doigts.tradeIO5.model.dto.portfolio.AssetPerformanceDto;
import fr.ses10doigts.tradeIO5.model.dto.portfolio.DecisionDto;
import fr.ses10doigts.tradeIO5.model.dto.portfolio.HoldingsDto;
import fr.ses10doigts.tradeIO5.model.dto.portfolio.PnlSummaryDto;
import fr.ses10doigts.tradeIO5.model.dto.portfolio.StrategyStateDto;
import fr.ses10doigts.tradeIO5.model.dto.portfolio.TradeLineDto;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ExposureLedger;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.RainbowLiveBindingService;
import fr.ses10doigts.tradeIO5.service.execution.plan.OrderPlanQueryService;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.market.eligibility.AssetEligibilityDefaults;
import fr.ses10doigts.tradeIO5.service.modulation.AssetBaseRateService;
import fr.ses10doigts.tradeIO5.service.portfolio.DecisionQueryService;
import fr.ses10doigts.tradeIO5.service.portfolio.HomeOverviewService;
import fr.ses10doigts.tradeIO5.service.portfolio.NextPassService;
import fr.ses10doigts.tradeIO5.service.portfolio.PortfolioPeriod;
import fr.ses10doigts.tradeIO5.service.portfolio.PortfolioQueryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Tools MCP « suivi » de l'utilisateur du token : {@code get_exposure}, {@code get_decisions}, {@code get_pnl},
 * {@code get_transactions}. Lecture seule (seules écritures : caches) : aucun import ni synchronisation, aucune instance créée.
 */
@Slf4j
@Component
public class TrackingMcpTools extends McpUserTools {

    private static final int DEFAULT_DAYS = 30;
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;
    /** Recul pour retrouver la dernière décision de chaque lien. */
    private static final int LATEST_DECISION_DAYS = 7;
    /** Clés du journal de modulation qui expliquent le montant. */
    private static final List<String> MODULATION_KEYS = List.of("signalBuyUsd", "signalSellQty", "power", "bias", "sideBuy",
            "sideSell", "macroMode", "macroScore", "macroBuy", "macroSell", "macroApplied", "bandMin", "bandMax",
            "exposureStatus", "exposureBefore", "bandBuy", "bandSell", "productBuy", "productSell", "productCapped", "hardCap",
            "modulatedBuyUsd", "modulatedSellQty", "cashBrakeFromUsd", "assetCapFromUsd");

    private final HomeOverviewService homeService;
    private final PortfolioQueryService portfolioService;
    private final DecisionQueryService decisionService;
    private final OrderPlanQueryService planService;
    private final RainbowLiveBindingService bindingService;
    private final UserTradingSettingsService settingsService;
    private final NextPassService nextPassService;
    private final AssetBaseRateService baseRates;
    private final McpCallGuard guard;
    private final DomainClock clock;

    public TrackingMcpTools(UserRepository users, HomeOverviewService homeService, PortfolioQueryService portfolioService,
                            DecisionQueryService decisionService,
                            OrderPlanQueryService planService, RainbowLiveBindingService bindingService,
                            UserTradingSettingsService settingsService, NextPassService nextPassService,
                            AssetBaseRateService baseRates, McpCallGuard guard,
                            DomainClock clock) {
        super(users);
        this.homeService = homeService;
        this.portfolioService = portfolioService;
        this.decisionService = decisionService;
        this.planService = planService;
        this.bindingService = bindingService;
        this.settingsService = settingsService;
        this.nextPassService = nextPassService;
        this.baseRates = baseRates;
        this.guard = guard;
        this.clock = clock;
    }

    // ---------- exposition ----------

    @Tool(name = "get_exposure", description = "Exposition actuelle (part des actifs hors cash dans la valeur), globale, par wallet et "
            + "par actif ; bande voulue par l'utilisateur (bandMinPct / bandMaxPct), réglages de modulation appliqués ; par lien : "
            + "montant de base, preset, régime, taux de base de référence (fraction du cash par jour selon le profil, "
            + "indicatif, sans effet sur les ordres) et exposition vue par la dernière passe (celle qui a dimensionné le montant : globale, "
            + "tous wallets réunis, actifs liés et cash USDC) ; la bande s'applique à cette exposition globale, celle par wallet est "
            + "indicative ; prochaine passe. Réponse rejouée 60 s.")
    public String getExposure(@ToolParam(description = "Limiter à un actif (BTC, ETH)", required = false) String assetSymbol,
                              @ToolParam(description = "Limiter à un wallet (id rendu par get_holdings)", required = false) Long walletId) {
        return toJsonOrError("get_exposure", () -> {
            User user = currentUser();
            String asset = asset(assetSymbol);
            checkWallet(user, walletId);
            return guard.call(user.getId(), "exposure:" + asset + ":" + walletId, () -> toJson(exposure(user, asset, walletId)));
        });
    }

    private Map<String, Object> exposure(User user, String asset, Long walletId) {
        Map<Long, Wallet> wallets = walletsById(user);
        HoldingsDto holdings = homeService.holdings(user, walletId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("readAt", holdings.fetchedAt().toString());
        boolean incomplete = holdings.partial() || !holdings.unavailable().isEmpty();
        out.put("exposurePct", holdings.partial() ? null : pct(holdings.assetsValue(), holdings.total()));
        out.put("totalUsd", usd(holdings.total()));

        Map<Long, double[]> byWallet = new LinkedHashMap<>();   // {actifs, total, sans cours}
        for (HoldingsDto.Line line : holdings.assets()) {
            for (HoldingsDto.Part part : line.parts()) {
                double[] v = byWallet.computeIfAbsent(part.walletId(), k -> new double[3]);
                if (part.value() == null) {
                    v[2] = 1;
                    continue;
                }
                v[1] += part.value();
                if (!line.stable()) {
                    v[0] += part.value();
                }
            }
        }
        out.put("wallets", byWallet.entrySet().stream().map(e -> {
            Map<String, Object> wallet = new LinkedHashMap<>();
            putWallet(wallet, e.getKey(), wallets);
            wallet.put("exposurePct", e.getValue()[2] > 0 ? null : pct(e.getValue()[0], e.getValue()[1]));
            wallet.put("totalUsd", usd(e.getValue()[1]));
            return wallet;
        }).toList());
        out.put("assets", holdings.assets().stream()
                .filter(l -> !l.stable() && (asset == null || l.assetSymbol().equals(asset)))
                .map(l -> {
                    Map<String, Object> line = new LinkedHashMap<>();
                    line.put("asset", l.assetSymbol());
                    line.put("valueUsd", usd(l.value()));
                    line.put("sharePct", round1(l.sharePct()));
                    return line;
                }).toList());

        var settings = settingsService.effectiveSettings(user);
        Map<String, Object> modulation = new LinkedHashMap<>();
        modulation.put("bandMinPct", settings.exposureMin());
        modulation.put("bandMaxPct", settings.exposureMax());
        modulation.put("power", settings.power());
        modulation.put("bias", settings.bias());
        modulation.put("regulationMarginPct", settings.regulationMarginPct());
        modulation.put("macroMode", settings.macro().mode() == null ? null : settings.macro().mode().name());
        modulation.put("macroIntensity", settings.macro().intensity());
        out.put("settings", modulation);

        LocalDate today = today();
        List<DecisionDto> recent = decisionService.decisions(user, today.minusDays(LATEST_DECISION_DAYS), today, asset, walletId);
        out.put("links", bindingService.list(user).stream()
                .filter(b -> asset == null || b.getAssetSymbol().equals(asset))
                .filter(b -> walletId == null || b.getWallet().getId().equals(walletId))
                .map(b -> linkExposure(b, recent.stream().filter(d -> d.bindingId().equals(b.getId())).findFirst().orElse(null)))
                .toList());
        var next = nextPassService.next();
        out.put("nextPassAt", next.nextRunAt() == null ? null : next.nextRunAt().toString());
        if (incomplete) {
            out.put("notCovered", "wallet illisible ou actif sans cours : exposition partielle ou absente");
            out.put("unreadableWallets", holdings.unavailable().stream().map(u -> {
                Map<String, Object> w = new LinkedHashMap<>();
                w.put("walletId", u.walletId());
                w.put("wallet", u.walletName());
                w.put("exchange", u.exchange());
                return w;
            }).toList());
        }
        return out;
    }

    private Map<String, Object> linkExposure(RainbowLiveBinding b, DecisionDto latest) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("asset", b.getAssetSymbol());
        out.put("walletId", b.getWallet().getId());
        out.put("wallet", b.getWallet().getName());
        out.put("exchange", exchange(b.getWallet()));
        out.put("executionMode", b.executionMode().name());
        out.put("preset", b.getAffectation().label());
        out.put("baseAmountUsd", baseAmount(b));
        var rates = baseRates.rates(b.getAssetSymbol());
        out.put("baseRates", Map.of("prudent", rates.rates().prudent(), "balanced", rates.rates().balanced(),
                "dynamic", rates.rates().dynamic(), "full", rates.rates().full(), "calibrated", rates.calibrated()));
        if (latest != null) {
            out.put("lastPassDay", latest.day().toString());
            StrategyStateDto state = latest.strategyState();
            if (state != null) {
                out.put("activeSet", state.activeSet());
                out.put("trendRegime", state.trendRegime());
            }
            Map<String, Object> modulation = modulation(latest.modulation());
            if (modulation.containsKey("exposureBefore")) {
                out.put("lastPassExposurePct", modulation.get("exposureBefore"));
            }
        }
        return out;
    }

    private Double baseAmount(RainbowLiveBinding binding) {
        try {
            return portfolioService.baseAmountOf(binding);
        } catch (IllegalStateException e) {
            log.warn("MCP : montant de base illisible binding={} : {}", binding.getId(), e.getMessage());
            return null;
        }
    }

    // ---------- décisions ----------

    @Tool(name = "get_decisions", description = "Décisions quotidiennes par lien (passe de 23:55 UTC), du plus récent au plus ancien : "
            + "action (BUY, SELL, NONE), amountUsd, quantity, blockReason ; why = état de la stratégie (WATCHING, BUY_TRAILING, "
            + "SELL_TRAILING, COOLDOWN, LOCKED_UNTIL_DOWN2, MOON_ACTIVE), zone de prix (0 très bas … 5 très haut), multiplicateurs de "
            + "zone et d'ATH, modulation (signal => montant final) ; execution = REAL_EXECUTED, REAL_NOT_EXECUTED, SIMULATION ou "
            + "NO_ORDER. Une décision n'est pas un trade : seul execution le dit. Défaut : 30 derniers jours, 50 lignes.")
    public String getDecisions(@ToolParam(description = "Premier jour AAAA-MM-JJ", required = false) String from,
                               @ToolParam(description = "Dernier jour AAAA-MM-JJ", required = false) String to,
                               @ToolParam(description = "Limiter à un actif (BTC, ETH)", required = false) String assetSymbol,
                               @ToolParam(description = "Limiter à un wallet", required = false) Long walletId,
                               @ToolParam(description = "Lignes par page (max 200)", required = false) Integer limit,
                               @ToolParam(description = "Page, à partir de 1", required = false) Integer page) {
        return toJsonOrError("get_decisions", () -> {
            User user = currentUser();
            checkWallet(user, walletId);
            Range range = range(from, to);
            List<DecisionDto> all = decisionService.decisions(user, range.from(), range.to(), asset(assetSymbol), walletId);
            int size = limit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(limit, MAX_LIMIT));
            int number = page(page);
            List<DecisionDto> slice = all.stream().skip((long) (number - 1) * size).limit(size).toList();
            Map<Long, Wallet> wallets = walletsById(user);
            List<PlanDto> plans = slice.isEmpty() ? List.of() : planService.plans(user, slice.getLast().day(), slice.getFirst().day());
            Map<String, Object> out = header(range, all.size(), number, size);
            out.put("decisions", slice.stream().map(d -> decision(d, plans, wallets)).toList());
            return toJson(out);
        });
    }

    private Map<String, Object> decision(DecisionDto d, List<PlanDto> plans, Map<Long, Wallet> wallets) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("day", d.day().toString());
        out.put("asset", d.assetSymbol());
        putWallet(out, d.walletId(), wallets);
        out.put("action", d.action());
        out.put("amountUsd", usd(d.amountUsdc()));
        out.put("quantity", d.quantity());
        if (d.blockReason() != null) {
            out.put("blockReason", d.blockReason());
        }
        if (!"OK".equals(d.status())) {
            out.put("walletReadStatus", d.status());
        }
        Map<String, Object> why = new LinkedHashMap<>();
        StrategyStateDto s = d.strategyState();
        if (s != null) {
            why.put("state", s.kind());
            why.put("zone", s.zone());
            why.put("activeSet", s.activeSet());
            why.put("trendRegime", s.trendRegime());
            why.put("buyKind", s.buyKind());
            why.put("sellKind", s.sellKind());
            why.put("zoneMultiplier", s.multZone());
            why.put("athBuyFactor", s.buyFactor());
            why.put("athSellFactor", s.sellFactor());
        }
        Map<String, Object> modulation = modulation(d.modulation());
        if (!modulation.isEmpty()) {
            why.put("modulation", modulation);
        }
        out.put("why", why);
        execution(out, d, plans);
        return out;
    }

    private static void execution(Map<String, Object> out, DecisionDto d, List<PlanDto> plans) {
        for (PlanDto plan : plans) {
            if (!plan.day().equals(d.day())) {
                continue;
            }
            for (AssetDto a : plan.assets()) {
                if (!a.assetSymbol().equals(d.assetSymbol()) || (a.walletId() != null && !a.walletId().equals(d.walletId()))
                        || a.steps().isEmpty()) {
                    continue;
                }
                boolean simulated = a.simulated() || !"LIVE".equals(plan.mode());
                boolean executed = a.steps().stream().anyMatch(step -> step.status().executed());
                out.put("execution", simulated ? "SIMULATION" : executed ? "REAL_EXECUTED" : "REAL_NOT_EXECUTED");
                out.put("planStatus", plan.status().name());
                return;
            }
        }
        out.put("execution", "NO_ORDER");
    }

    private Map<String, Object> modulation(String json) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (json == null) {
            return out;
        }
        try {
            var node = objectMapper.readTree(json);
            MODULATION_KEYS.stream().filter(node::has).forEach(k -> out.put(k, node.get(k)));
        } catch (JsonProcessingException e) {
            log.warn("MCP : journal de modulation illisible : {}", e.getMessage());
        }
        return out;
    }

    // ---------- PnL ----------

    @Tool(name = "get_pnl", description = "Profits et pertes en USD (prix moyen pondéré) : latent (unrealized), réalisé cumulé (realized) "
            + "et sur la période (realizedInPeriod), frais, total ; détail par actif (cumulé, pas limité à la période). La période ne "
            + "porte que sur realizedInPeriod, sellsInPeriod et feesInPeriod. Calculé sur les trades connus de TradeIO (dernier "
            + "import) ; les dépôts et retraits ne sont pas suivis. Réponse rejouée 60 s.")
    public String getPnl(@ToolParam(description = "Limiter à un wallet", required = false) Long walletId,
                         @ToolParam(description = "7d, 30d (défaut), 90d, 1y ou all", required = false) String period) {
        return toJsonOrError("get_pnl", () -> {
            User user = currentUser();
            checkWallet(user, walletId);
            PortfolioPeriod p = period == null || period.isBlank() ? PortfolioPeriod.D30 : PortfolioPeriod.of(period.trim());
            return guard.call(user.getId(), "pnl:" + walletId + ":" + p.code(), () -> toJson(pnl(user, walletId, p)));
        });
    }

    private Map<String, Object> pnl(User user, Long walletId, PortfolioPeriod period) {
        PnlSummaryDto s = homeService.pnlSummary(user, walletId, period);
        List<AssetPerformanceDto> assets = homeService.assetPerformance(user, walletId);
        HoldingsDto holdings = homeService.holdings(user, walletId);   // soldes en cache court : pas de second appel exchange
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("readAt", holdings.fetchedAt().toString());
        out.put("period", s.period());
        out.put("periodFrom", s.from().toString());
        out.put("unrealizedUsd", usd(s.unrealized()));
        out.put("unrealizedPct", round1(s.unrealizedPct()));
        out.put("realizedUsd", usd(s.realized()));
        out.put("realizedInPeriodUsd", usd(s.realizedInPeriod()));
        out.put("sellsInPeriod", s.sellsInPeriod());
        out.put("totalUsd", usd(s.total()));
        out.put("totalPct", round1(s.totalPct()));
        out.put("feesUsd", usd(s.fees()));
        out.put("feesInPeriodUsd", usd(s.feesInPeriod()));
        out.put("assets", assets.stream().map(a -> {
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("asset", a.assetSymbol());
            line.put("quantity", a.quantity());
            line.put("price", a.price());
            line.put("avgBuyPrice", a.avgBuyPrice());
            line.put("unrealizedUsd", usd(a.pnl()));
            line.put("realizedUsd", usd(a.realizedPnl()));
            line.put("totalUsd", usd(a.totalPnl()));
            line.put("feesUsd", usd(a.fees()));
            if (a.incomplete()) {
                line.put("incomplete", true);
            }
            return line;
        }).toList());
        List<String> notCovered = new ArrayList<>(List.of("dépôts et retraits non suivis", "trades jusqu'au dernier import seulement"));
        if (s.incomplete()) {
            notCovered.add("historique incomplet : des ventes dépassent les achats connus");
        }
        if (s.partial()) {
            notCovered.add("au moins un actif détenu sans PnL latent (cours ou prix d'achat inconnu)");
        }
        if (!holdings.unavailable().isEmpty()) {
            notCovered.add("wallets illisibles, latent absent : "
                    + holdings.unavailable().stream().map(u -> u.exchange() + " (" + u.walletName() + ")").toList());
        }
        out.put("notCovered", notCovered);
        return out;
    }

    // ---------- trades ----------

    @Tool(name = "get_transactions", description = "Trades connus de TradeIO (achats / ventes réellement exécutés, TradeIO ou manuels), "
            + "du plus récent au plus ancien, avec frais. Aucune synchronisation : état du dernier import. Défaut : 30 derniers "
            + "jours, 50 par page ; total et nextPage indiqués. Pour tout l'historique : from=2000-01-01.")
    public String getTransactions(@ToolParam(description = "Limiter à un wallet", required = false) Long walletId,
                                  @ToolParam(description = "Limiter à un actif (BTC, ETH)", required = false) String assetSymbol,
                                  @ToolParam(description = "Premier jour AAAA-MM-JJ", required = false) String from,
                                  @ToolParam(description = "Dernier jour AAAA-MM-JJ", required = false) String to,
                                  @ToolParam(description = "Page, à partir de 1", required = false) Integer page) {
        return toJsonOrError("get_transactions", () -> {
            User user = currentUser();
            checkWallet(user, walletId);
            Range range = range(from, to);
            int number = page(page);
            var result = homeService.transactionsPage(user, walletId, asset(assetSymbol), range.from(), range.to(),
                    number - 1, DEFAULT_LIMIT);
            Map<Long, Wallet> wallets = walletsById(user);
            Map<String, Object> out = header(range, result.total(), number, DEFAULT_LIMIT);
            out.put("lastKnownTradeAt", result.lastTradeAt() == null ? null : result.lastTradeAt().toString());
            out.put("transactions", result.items().stream().map(t -> trade(t, wallets)).toList());
            return toJson(out);
        });
    }

    private static Map<String, Object> trade(TradeLineDto t, Map<Long, Wallet> wallets) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("at", t.timestamp().toString());
        out.put("side", t.side());
        out.put("asset", t.assetSymbol());
        out.put("quantity", t.quantity());
        out.put("price", t.price());
        out.put("quoteCurrency", t.quoteCurrency());
        out.put("fee", t.fee());
        out.put("feeCurrency", t.feeCurrency());
        out.put("feeUsd", usd(t.feeUsd()));
        putWallet(out, t.walletId(), wallets);
        out.put("origin", t.origin());
        return out;
    }

    // ---------- outils ----------

    private record Range(LocalDate from, LocalDate to) {
    }

    private Range range(String from, String to) {
        LocalDate end = day(to, today());
        LocalDate start = day(from, end.minusDays(DEFAULT_DAYS - 1L));
        if (start.isAfter(end)) {
            throw new McpToolException("from doit précéder to");
        }
        return new Range(start, end);
    }

    private static LocalDate day(String value, LocalDate fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new McpToolException("Date invalide (AAAA-MM-JJ attendu) : " + value);
        }
    }

    private LocalDate today() {
        return clock.now().atOffset(ZoneOffset.UTC).toLocalDate();
    }

    private static int page(Integer page) {
        return page == null ? 1 : Math.max(1, page);
    }

    private static Map<String, Object> header(Range range, long total, int page, int size) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", range.from().toString());
        out.put("to", range.to().toString());
        out.put("total", total);
        out.put("page", page);
        if ((long) page * size < total) {
            out.put("nextPage", page + 1);
        }
        return out;
    }

    private Map<Long, Wallet> walletsById(User user) {
        return bindingService.wallets(user).stream().collect(Collectors.toMap(Wallet::getId, w -> w, (a, b) -> a));
    }

    /** Wallet d'autrui, désactivé ou inexistant : même réponse. */
    private void checkWallet(User user, Long walletId) {
        if (walletId != null && bindingService.wallets(user).stream().map(Wallet::getId).noneMatch(walletId::equals)) {
            throw new McpToolException("Wallet inconnu : " + walletId);
        }
    }

    private static String asset(String symbol) {
        return symbol == null || symbol.isBlank() ? null : AssetEligibilityDefaults.normalizeSymbol(symbol);
    }

    private static BigDecimal pct(double assets, double total) {
        ExposureLedger ledger = ExposureLedger.ofValues(assets, total);
        return ledger.isKnown() ? round1(ledger.exposurePct()) : null;
    }

    private static BigDecimal round1(Double value) {
        return value == null ? null : BigDecimal.valueOf(value).setScale(1, java.math.RoundingMode.HALF_UP);
    }
}
