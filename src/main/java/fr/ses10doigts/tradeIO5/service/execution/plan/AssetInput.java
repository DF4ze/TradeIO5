package fr.ses10doigts.tradeIO5.service.execution.plan;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.exchange.ApiCredential;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Entrées du plan pour un actif : binding (priorité, activation, wallet) et bloc live de la passe en base (statut de
 * lecture, action figée, montant USD nominal, quantité, cash par membre du groupe USD du pool au moment de la passe) et stock en transit actif du wallet visant cet actif
 * (devise -> quantité, jambe 2 à terminer avant tout nouvel achat). {@code carryInUsd} : montants d'achat reportés (sous le minimum
 * du provider) à ajouter à la mise du jour ; {@code baseAmount} : base amount du preset au jour du plan (instantané).
 * {@code preferredRoute} : route d'achat imposée par l'utilisateur sur le lien (nulle = la moins chère).
 * {@code status} nul : aucun snapshot live pour la passe. {@code simulated} : lien en simulation (plan chiffré complet, tagué, jamais
 * exécuté) ; {@code holdReason} : lien suspendu ou en attente de validation (nul sinon), un lien en mode ACTIF est alors planifié sans étape (DISABLED)
 * avec cette raison, jamais d'ordre réel ; {@code bindingId} : ancienneté du lien (départage l'ordre du cash après la priorité). {@code origin} : {@code RETURN} pour un ordre de retour dans la bande (mise sans carry entrant, carry stocké inchangé), nul sinon. {@code minBuyUsd} : achat minimum de l'utilisateur (nul = aucun), un achat (mise + carry) en dessous est reporté.
 */
public record AssetInput(String assetSymbol, int priority, boolean executionEnabled, Long walletId, WebProviderCode provider,
                         ApiCredential credential, PortfolioStatus status, RainbowLiveAction action, BigDecimal amountUsd,
                         BigDecimal quantity, Map<String, BigDecimal> cashByMember,
                         Map<String, BigDecimal> transitStock, BigDecimal carryInUsd, BigDecimal baseAmount,
                         String preferredRoute, boolean simulated, BigDecimal minBuyUsd, String holdReason, Long bindingId,
                         PlanOrigin origin) {

    public AssetInput {
        carryInUsd = carryInUsd == null ? BigDecimal.ZERO : carryInUsd;
    }

    /** Sans origine (ordre ordinaire). */
    public AssetInput(String assetSymbol, int priority, boolean executionEnabled, Long walletId, WebProviderCode provider,
                      ApiCredential credential, PortfolioStatus status, RainbowLiveAction action, BigDecimal amountUsd,
                      BigDecimal quantity, Map<String, BigDecimal> cashByMember,
                      Map<String, BigDecimal> transitStock, BigDecimal carryInUsd, BigDecimal baseAmount,
                      String preferredRoute, boolean simulated, BigDecimal minBuyUsd, String holdReason, Long bindingId) {
        this(assetSymbol, priority, executionEnabled, walletId, provider, credential, status, action, amountUsd, quantity,
                cashByMember, transitStock, carryInUsd, baseAmount, preferredRoute, simulated, minBuyUsd, holdReason, bindingId, null);
    }

    /** Sans raison de blocage ni identifiant de lien. */
    public AssetInput(String assetSymbol, int priority, boolean executionEnabled, Long walletId, WebProviderCode provider,
                      ApiCredential credential, PortfolioStatus status, RainbowLiveAction action, BigDecimal amountUsd,
                      BigDecimal quantity, Map<String, BigDecimal> cashByMember,
                      Map<String, BigDecimal> transitStock, BigDecimal carryInUsd, BigDecimal baseAmount,
                      String preferredRoute, boolean simulated, BigDecimal minBuyUsd) {
        this(assetSymbol, priority, executionEnabled, walletId, provider, credential, status, action, amountUsd, quantity,
                cashByMember, transitStock, carryInUsd, baseAmount, preferredRoute, simulated, minBuyUsd, null, null);
    }

    /** Sans simulation ni achat minimum. */
    public AssetInput(String assetSymbol, int priority, boolean executionEnabled, Long walletId, WebProviderCode provider,
                      ApiCredential credential, PortfolioStatus status, RainbowLiveAction action, BigDecimal amountUsd,
                      BigDecimal quantity, Map<String, BigDecimal> cashByMember, Map<String, BigDecimal> transitStock,
                      BigDecimal carryInUsd, BigDecimal baseAmount, String preferredRoute) {
        this(assetSymbol, priority, executionEnabled, walletId, provider, credential, status, action, amountUsd, quantity,
                cashByMember, transitStock, carryInUsd, baseAmount, preferredRoute, false, null);
    }

    /** Sans route imposée. */
    public AssetInput(String assetSymbol, int priority, boolean executionEnabled, Long walletId, WebProviderCode provider,
                      ApiCredential credential, PortfolioStatus status, RainbowLiveAction action, BigDecimal amountUsd,
                      BigDecimal quantity, Map<String, BigDecimal> cashByMember, Map<String, BigDecimal> transitStock,
                      BigDecimal carryInUsd, BigDecimal baseAmount) {
        this(assetSymbol, priority, executionEnabled, walletId, provider, credential, status, action, amountUsd, quantity,
                cashByMember, transitStock, carryInUsd, baseAmount, null);
    }

    /** Sans carry ni base amount. */
    public AssetInput(String assetSymbol, int priority, boolean executionEnabled, Long walletId, WebProviderCode provider,
                      ApiCredential credential, PortfolioStatus status, RainbowLiveAction action, BigDecimal amountUsd,
                      BigDecimal quantity, Map<String, BigDecimal> cashByMember, Map<String, BigDecimal> transitStock) {
        this(assetSymbol, priority, executionEnabled, walletId, provider, credential, status, action, amountUsd, quantity,
                cashByMember, transitStock, BigDecimal.ZERO, null);
    }

    /** Sans stock en transit. */
    public AssetInput(String assetSymbol, int priority, boolean executionEnabled, Long walletId, WebProviderCode provider,
                      ApiCredential credential, PortfolioStatus status, RainbowLiveAction action, BigDecimal amountUsd,
                      BigDecimal quantity, Map<String, BigDecimal> cashByMember) {
        this(assetSymbol, priority, executionEnabled, walletId, provider, credential, status, action, amountUsd, quantity,
                cashByMember, Map.of(), BigDecimal.ZERO, null);
    }
}
