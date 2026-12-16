package fr.ses10doigts.tradeIO5.service.mcp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.execution.PathLeg;
import fr.ses10doigts.tradeIO5.model.dto.execution.PathQuote;
import fr.ses10doigts.tradeIO5.model.dto.execution.PathStatus;
import fr.ses10doigts.tradeIO5.model.dto.portfolio.AutonomyDto;
import fr.ses10doigts.tradeIO5.model.dto.portfolio.HoldingsDto;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.security.mcp.McpPrincipal;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.connector.balance.BalanceUnavailableException;
import fr.ses10doigts.tradeIO5.service.connector.balance.CredentialRejectedException;
import fr.ses10doigts.tradeIO5.service.connector.fee.TradingFeeService;
import fr.ses10doigts.tradeIO5.service.connector.instrument.InstrumentLookupException;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.BindingPathQuoteService;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.LinkStateService;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.PathQuoteUnavailableException;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.RainbowLiveBindingService;
import fr.ses10doigts.tradeIO5.service.market.eligibility.AssetEligibilityDefaults;
import fr.ses10doigts.tradeIO5.service.market.eligibility.AssetEligibilityService;
import fr.ses10doigts.tradeIO5.service.portfolio.HomeOverviewService;
import fr.ses10doigts.tradeIO5.service.portfolio.PortfolioQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Tools MCP « cash » de l'utilisateur du token : {@code get_holdings}, {@code get_links}, {@code get_fees}. Lecture seule
 * (seules écritures : caches). L'utilisateur vient uniquement du {@link McpPrincipal}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PortfolioMcpTools {

    /** Montant servant à résoudre la route quand ni l'appelant ni un lien n'en donne : seuls les taux sont alors rendus. */
    private static final BigDecimal ROUTE_PROBE_USD = BigDecimal.valueOf(100);
    private static final double EPSILON = 1e-12;

    private final UserRepository users;
    private final HomeOverviewService homeService;
    private final PortfolioQueryService queryService;
    private final RainbowLiveBindingService bindingService;
    private final LinkStateService linkStates;
    private final BindingPathQuoteService pathQuoteService;
    private final AssetEligibilityService eligibility;
    private final TradingFeeService feeService;
    private final McpCallGuard guard;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Tool(name = "get_holdings", description = "Soldes de l'utilisateur, par wallet d'exchange, en USD. cashUsd = stablecoins "
            + "disponibles (cash pour acheter) ; assets = actifs détenus hors cash, valorisés au dernier cours journalier. "
            + "dailySpendUsd = dépense quotidienne moyenne prévue par les liens de ce wallet ; autonomyDays = cashUsd / "
            + "dailySpendUsd, nombre de jours d'achats couverts (absent sans lien). unreadable = wallets non lus et raison, "
            + "exclus des totaux. Réponse rejouée pendant 60 s.")
    public String getHoldings(@ToolParam(description = "Limiter à un wallet (id rendu par ce tool)", required = false) Long walletId) {
        return toJsonOrError("get_holdings", () -> {
            User user = currentUser();
            return guard.call(user.getId(), "holdings:" + walletId, () -> toJson(holdings(user, walletId)));
        });
    }

    @Tool(name = "get_links", description = "Liens d'achat automatique de l'utilisateur (un actif sur un wallet) : bagPercent = "
            + "part de la position confiée à la stratégie, priority = ordre de service du cash (petit = d'abord), baseAmountUsd = "
            + "montant de base d'un achat, executionMode (DISABLED, SIMULATION, ACTIVE), suspension et sa raison, route d'achat.")
    public String getLinks(@ToolParam(description = "Limiter à un actif, symbole nu (BTC, ETH)", required = false) String assetSymbol) {
        return toJsonOrError("get_links", () -> {
            User user = currentUser();
            String asset = assetSymbol == null || assetSymbol.isBlank() ? null : AssetEligibilityDefaults.normalizeSymbol(assetSymbol);
            List<Map<String, Object>> links = bindingService.list(user).stream()
                    .filter(b -> asset == null || b.getAssetSymbol().equals(asset))
                    .map(this::link)
                    .toList();
            return toJson(Map.of("links", links));
        });
    }

    @Tool(name = "get_fees", description = "Coût d'achat d'UN actif sur chaque wallet de l'utilisateur, lié ou non : éligibilité, "
            + "route, taux maker / taker en % avec leur date de lecture, et coût total estimé en % et en USD (frais taker + "
            + "spread + slippage). Le chiffrage suppose l'USDC déjà présent sur le wallet (les soldes réels sont donnés par "
            + "get_holdings). Sans amountUsd : montant de base du lien, sinon taux seuls. Appelle les exchanges : un actif par "
            + "appel, réponse rejouée 60 s, nombre d'appels par minute limité.")
    public String getFees(@ToolParam(description = "Symbole nu de l'actif, ex: BTC, ETH") String assetSymbol,
                          @ToolParam(description = "Montant d'achat en USD", required = false) Double amountUsd) {
        return toJsonOrError("get_fees", () -> {
            User user = currentUser();
            String asset = AssetEligibilityDefaults.normalizeSymbol(assetSymbol);
            if (amountUsd != null && !(amountUsd > 0 && Double.isFinite(amountUsd))) {
                throw new McpToolException("amountUsd doit être strictement positif");
            }
            BigDecimal amount = amountUsd == null ? null : BigDecimal.valueOf(amountUsd).setScale(2, RoundingMode.HALF_UP);
            return guard.call(user.getId(), "fees:" + asset + ":" + amount, () -> toJson(fees(user, asset, amount)));
        });
    }

    private Map<String, Object> holdings(User user, Long walletId) {
        HoldingsDto holdings = homeService.holdings(user, walletId);
        List<Long> unreadable = holdings.unavailable().stream().map(HoldingsDto.Unavailable::walletId).toList();
        List<Map<String, Object>> wallets = new ArrayList<>();
        for (Wallet w : bindingService.wallets(user)) {
            if ((walletId != null && !w.getId().equals(walletId)) || unreadable.contains(w.getId())) {
                continue;
            }
            double cash = 0, assetsValue = 0;
            List<Map<String, Object>> assets = new ArrayList<>();
            for (HoldingsDto.Line line : holdings.assets()) {
                for (HoldingsDto.Part part : line.parts()) {
                    if (!part.walletId().equals(w.getId())) {
                        continue;
                    }
                    if (line.stable()) {
                        cash += part.value() == null ? 0 : part.value();
                    } else {
                        assetsValue += part.value() == null ? 0 : part.value();
                        Map<String, Object> asset = new LinkedHashMap<>();
                        asset.put("asset", line.assetSymbol());
                        asset.put("quantity", BigDecimal.valueOf(part.quantity()).round(new MathContext(8)));
                        asset.put("valueUsd", usd(part.value()));   // nul : pas de cours, exclu des totaux
                        assets.add(asset);
                    }
                }
            }
            Map<String, Object> wallet = walletHeader(w.getId(), w.getName(), exchange(w));
            wallet.put("cashUsd", usd(cash));
            wallet.put("assets", assets);
            wallet.put("totalUsd", usd(cash + assetsValue));
            autonomy(wallet, queryService.autonomy(user, cash, w.getId()));
            wallets.add(wallet);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("readAt", holdings.fetchedAt().toString());
        out.put("cashUsd", usd(holdings.stable()));
        out.put("assetsUsd", usd(holdings.assetsValue()));
        out.put("totalUsd", usd(holdings.total()));
        autonomy(out, queryService.autonomy(user, holdings.stable(), walletId));
        if (holdings.partial()) {
            out.put("partial", "au moins un actif sans cours, exclu des totaux");
        }
        out.put("wallets", wallets);
        out.put("unreadable", holdings.unavailable().stream().map(u -> {
            Map<String, Object> wallet = walletHeader(u.walletId(), u.walletName(), u.exchange());
            wallet.put("reason", u.reason());
            return wallet;
        }).toList());
        return out;
    }

    private Map<String, Object> link(RainbowLiveBinding b) {
        LinkStateService.LinkState state = linkStates.of(b);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("asset", b.getAssetSymbol());
        out.put("walletId", b.getWallet().getId());
        out.put("wallet", b.getWallet().getName());
        out.put("exchange", exchange(b.getWallet()));
        out.put("bagPercent", b.getBagPercent());
        out.put("priority", b.getPriority());
        out.put("baseAmountUsd", baseAmount(b));
        out.put("executionMode", b.executionMode().name());
        out.put("suspended", state.suspended());
        if (state.blockMessage() != null) {
            out.put("blockReason", state.blockMessage());
        }
        out.put("route", b.getRouteKey());
        if (b.getPreferredRoute() != null) {
            out.put("preferredRoute", b.getPreferredRoute());
        }
        return out;
    }

    private Map<String, Object> fees(User user, String asset, BigDecimal requested) {
        List<RainbowLiveBinding> links = bindingService.list(user).stream().filter(b -> b.getAssetSymbol().equals(asset)).toList();
        List<Map<String, Object>> wallets = new ArrayList<>();
        for (Wallet w : bindingService.wallets(user)) {
            RainbowLiveBinding link = links.stream().filter(b -> b.getWallet().getId().equals(w.getId())).findFirst().orElse(null);
            wallets.add(walletFees(user, w, asset, requested, link));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("asset", asset);
        out.put("assumption", "USDC supposé disponible sur chaque wallet");
        out.put("wallets", wallets);
        return out;
    }

    private Map<String, Object> walletFees(User user, Wallet w, String asset, BigDecimal requested, RainbowLiveBinding link) {
        Map<String, Object> out = walletHeader(w.getId(), w.getName(), exchange(w));
        out.put("linked", link != null);
        BigDecimal amount = requested;
        String amountOrigin = "paramètre";
        if (amount == null) {
            Double base = link == null ? null : baseAmount(link);
            amount = base == null ? null : BigDecimal.valueOf(base);
            amountOrigin = base == null ? "aucun : taux seuls" : "montant de base du lien";
        }
        out.put("amountUsd", amount);
        out.put("amountOrigin", amountOrigin);
        try {
            if (w.getWebProvider() != null) {
                AssetEligibilityService.Result verdict = eligibility.check(asset, w.getWebProvider());
                out.put("eligible", verdict.eligible());
                if (!verdict.eligible()) {
                    out.put("ineligibleReason", verdict.reason().name());
                }
            }
            BindingPathQuoteService.Result result = pathQuoteService.quoteAssumingCash(user, w.getId(), asset,
                    amount == null ? ROUTE_PROBE_USD : amount, link == null ? null : link.getPreferredRoute());
            PathQuote quote = result.quote();
            if (quote.status() == PathStatus.NO_PATH) {
                out.put("unavailable", "Aucune route d'achat");
                return out;
            }
            out.put("route", quote.routeKey());
            out.put("legs", quote.legs().stream().map(leg -> leg(w, leg)).toList());
            if (amount != null) {
                out.put("costPct", quote.totalCostPct().setScale(3, RoundingMode.HALF_UP));
                out.put("costUsd", amount.multiply(quote.totalCostPct()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP));
                out.put("feeTest", quote.feeTestLevel() == null ? null : quote.feeTestLevel().name());
                if (result.warning() != null) {
                    out.put("warning", result.warning());
                }
            }
        } catch (PathQuoteUnavailableException e) {
            out.put("unavailable", e.getMessage());
        } catch (CredentialRejectedException e) {
            out.put("unavailable", "Clé de lecture rejetée par l'exchange");
        } catch (BalanceUnavailableException | InstrumentLookupException e) {
            log.warn("MCP get_fees : wallet={} actif={} indisponible : {}", w.getId(), asset, e.getMessage());
            out.put("unavailable", "Exchange momentanément indisponible");
        } catch (RuntimeException e) {
            log.error("MCP get_fees : wallet={} actif={}", w.getId(), asset, e);
            out.put("unavailable", "Erreur interne");
        }
        return out;
    }

    /** Taux de la jambe : lus dans le cache alimenté par le devis juste avant (un appel de plus seulement si la valeur est périmée). */
    private Map<String, Object> leg(Wallet w, PathLeg leg) {
        TradingFeeService.Lookup fee = feeService.getFeeRateLenient(w.getWebProviderCode(), w.getCredential(), leg.instId());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("instrument", leg.instId());
        out.put("side", leg.side().name());
        out.put("makerPct", fee.rate().makerPct());
        out.put("takerPct", fee.rate().takerPct());
        out.put("feeReadAt", fee.fetchedAt().toString());
        if (fee.stale()) {
            out.put("stale", true);
        }
        return out;
    }

    private Double baseAmount(RainbowLiveBinding binding) {
        try {
            return queryService.baseAmountOf(binding);
        } catch (IllegalStateException e) {
            log.warn("MCP : montant de base illisible binding={} : {}", binding.getId(), e.getMessage());
            return null;
        }
    }

    private static Map<String, Object> walletHeader(Long id, String name, String exchange) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("walletId", id);
        out.put("name", name);
        out.put("exchange", exchange);
        return out;
    }

    private static void autonomy(Map<String, Object> out, AutonomyDto autonomy) {
        if (autonomy.dailySpend() != null && autonomy.dailySpend() > EPSILON) {
            out.put("dailySpendUsd", usd(autonomy.dailySpend()));
            out.put("autonomyDays", Math.floor(autonomy.days()));
        }
    }

    private static BigDecimal usd(Double value) {
        return value == null ? null : BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static String exchange(Wallet w) {
        return w.getWebProviderCode() == null ? null : w.getWebProviderCode().name();
    }

    private User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof McpPrincipal principal)) {
            throw new McpToolException("Appel non authentifié");
        }
        return users.findById(principal.userId()).orElseThrow(() -> new McpToolException("Appel non authentifié"));
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize MCP tool result", e);
        }
    }

    /** Comme les autres tools, aucune exception ne sort ; mais ni pile ni message interne (données utilisateur). */
    private String toJsonOrError(String toolName, Supplier<String> supplier) {
        try {
            return supplier.get();
        } catch (McpToolException | IllegalArgumentException e) {
            return error(toolName, e.getMessage());
        } catch (ResponseStatusException e) {
            return error(toolName, e.getReason());
        } catch (Exception e) {
            log.error("❌ Tool MCP '{}' a échoué", toolName, e);
            return error(toolName, "Erreur interne");
        }
    }

    private String error(String toolName, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("error", true);
        error.put("tool", toolName);
        error.put("message", message);
        return toJson(error);
    }
}
