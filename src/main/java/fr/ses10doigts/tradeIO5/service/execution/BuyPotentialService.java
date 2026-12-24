package fr.ses10doigts.tradeIO5.service.execution;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BindingExecutionMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowAtrConfig;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.portfolio.PortfolioSnapshot;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveRunRepository;
import fr.ses10doigts.tradeIO5.repository.portfolio.PortfolioSnapshotRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveExecutionService;
import fr.ses10doigts.tradeIO5.service.execution.run.BuyCeiling;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.modulation.RainbowModulationControlService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Plus gros achat que chaque lien réel pourrait demander : DCA ({@link BuyCeiling}, sans carry) ou rachat au switch (% de rachat du
 * preset × valeur totale du wallet, pire cas tout en cash). Lecture seule, base uniquement (dernier instantané patrimoine).
 */
@Service
@RequiredArgsConstructor
public class BuyPotentialService {

    /** Part du plafond admin à partir de laquelle un potentiel est signalé. */
    public static final BigDecimal WARN_RATIO = new BigDecimal("0.8");
    private static final BigDecimal PROPOSAL_STEP = BigDecimal.TEN;

    private final RainbowLiveBindingRepository bindings;
    private final RainbowLiveRunRepository runs;
    private final PortfolioSnapshotRepository snapshots;
    private final RainbowModulationControlService modulation;
    private final DomainClock clock;

    public record Potential(Long bindingId, Long userId, String username, Long walletId, String asset, BigDecimal dcaUsd,
                            BigDecimal rebuyPct, BigDecimal walletTotalUsd, BigDecimal rebuyUsd) {
        public BigDecimal maxUsd() {
            return dcaUsd.max(rebuyUsd);
        }
    }

    /** Liens réels (actifs, non simulés) de tous les utilisateurs, du plus gros potentiel au plus petit. */
    @Transactional(readOnly = true)
    public List<Potential> all() {
        return of(bindings.findAllByOrderByUserIdAscPriorityAscAssetSymbolAsc());
    }

    @Transactional(readOnly = true)
    public List<Potential> ofUser(User user) {
        return of(bindings.findByUserOrderByPriorityAscAssetSymbolAsc(user));
    }

    /** Valeur proposée pour le plafond : ramène le potentiel à 80 %, arrondie à la dizaine supérieure, bornée. */
    public static BigDecimal proposedCap(BigDecimal maxPotentialUsd) {
        return maxPotentialUsd.divide(WARN_RATIO, 2, RoundingMode.CEILING)
                .divide(PROPOSAL_STEP, 0, RoundingMode.CEILING).multiply(PROPOSAL_STEP)
                .min(ExecutionControlService.MAX_ABSOLUTE_USD);
    }

    private List<Potential> of(List<RainbowLiveBinding> links) {
        LocalDate today = RainbowLiveExecutionService.dayFor(clock.now());
        double productMax = modulation.current().getModulationProductMax().doubleValue();
        List<Potential> out = new ArrayList<>();
        for (RainbowLiveBinding binding : links) {
            if (binding.executionMode() != BindingExecutionMode.ACTIVE || binding.getAffectation() == null || binding.getWallet() == null) {
                continue;
            }
            RainbowAtrConfig dayConfig = runs.findByAffectationAndDay(binding.getAffectation(), today).map(r -> r.getConfig()).orElse(null);
            List<RainbowAtrConfig> configs = BuyCeiling.playedConfigs(binding.getAffectation(), dayConfig);
            if (configs.isEmpty()) {
                continue;
            }
            BigDecimal linkBase = binding.getBaseAmount() != null && binding.getBaseAmount() > 0
                    ? BigDecimal.valueOf(binding.getBaseAmount()) : null;
            BigDecimal dca = BuyCeiling.of(configs, linkBase, productMax, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            double pct = configs.stream().mapToDouble(c -> Math.min(100.0,
                    c.getBullSwitchRebuyCashPct() + (c.isBullSwitchRebuyModulated() && c.getBullSwitchRebuyCashPct() > 0
                            ? c.getBullSwitchRebuyVariationPct() : 0.0))).max().orElse(0.0);
            BigDecimal total = walletTotal(binding.getUser().getId(), binding.getWallet().getId());
            BigDecimal rebuy = total.multiply(BigDecimal.valueOf(pct)).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
            out.add(new Potential(binding.getId(), binding.getUser().getId(), binding.getUser().getUsername(), binding.getWallet().getId(),
                    binding.getAssetSymbol(), dca, BigDecimal.valueOf(pct), total, rebuy));
        }
        out.sort(Comparator.comparing(Potential::maxUsd).reversed());
        return out;
    }

    /** Valeur totale du wallet au dernier instantané (à défaut son cash) ; 0 si aucun. */
    private BigDecimal walletTotal(Long userId, Long walletId) {
        for (PortfolioSnapshot s : snapshots.latestByUser(userId)) {
            if (walletId.equals(s.getWallet().getId())) {
                Double value = s.getTotalValue() != null ? s.getTotalValue() : s.getCashUsd();
                return value == null ? BigDecimal.ZERO : BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
            }
        }
        return BigDecimal.ZERO;
    }
}
