package fr.ses10doigts.tradeIO5.service.doctor.check;

import java.util.Optional;
import java.time.Instant;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlan;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlanAsset;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveExecutionService;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Surveillance du carry par utilisateur et par lien (STRATEGY, {@code decisions/carry-reliquat-reset-surveillance}). Un carry qui attend est
 * normal (sous le minimum d'achat, hors zone d'achat, ou trailing-stop d'achat armé) : sa durée n'est pas un signal. Trois anomalies, {@code min} = achat minimum du lien :
 * <ol>
 *   <li>carry perdu : une ligne ne reprend pas le carry sortant de la précédente (hors reset et changement de {@code baseAmount}) ;</li>
 *   <li>carry actuel &gt; {@code min} + N × {@code baseAmount} ({@code tradeio.doctor.carry-max-multiple}) : il aurait dû être acheté ;</li>
 *   <li>carry au-dessus de {@code min} et en hausse sur N valeurs successives ({@code tradeio.doctor.carry-growth-steps}).</li>
 * </ol>
 * Liens actifs et lignes réelles seulement. WARN soumis au seuil de persistance STRATEGY ({@link CheckResult#gated}).
 */
@Component
@RequiredArgsConstructor
public class CarryCheck implements DoctorCheck {

    private final RainbowLiveOrderPlanRepository plans;
    private final DomainClock clock;
    private final RainbowLiveBindingRepository bindings;

    /** Fenêtre de plans relus : une perte de carry reste signalée tant qu'elle y figure. */
    static final int LOOKBACK_DAYS = 14;
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    @Value(DoctorDefaults.CARRY_MAX_MULTIPLE)
    @Setter
    private int maxMultiple = 3;
    @Value(DoctorDefaults.CARRY_GROWTH_STEPS)
    @Setter
    private int growthSteps = 3;
    @Override
    public String id() {
        return "CARRY";
    }

    @Override
    public String label() {
        return "Carry : perdu, anormalement élevé ou en hausse";
    }

    @Override
    public DoctorFamily family() {
        return DoctorFamily.EXECUTION;
    }

    @Override
    public DoctorImpact impact() {
        return DoctorImpact.QUALITY;
    }

    @Override
    public AlarmCategory category() {
        return AlarmCategory.STRATEGY;
    }

    /** Ligne de plan d'un lien pour un jour (la plus récente du jour). */
    record Point(LocalDate day, BigDecimal carryIn, BigDecimal carry, BigDecimal base, Instant createdAt, boolean simulated) {
    }

    @Override
    @Transactional(readOnly = true)
    public List<CheckResult> run() {
        LocalDate today = RainbowLiveExecutionService.dayFor(clock.now());
        List<RainbowLiveOrderPlan> window = plans.findAdminPlans(PlanStatus.SUPERSEDED, today.minusDays(LOOKBACK_DAYS), today, null);
        Map<String, RainbowLiveBinding> links = new LinkedHashMap<>();
        bindings.findAllByOrderByUserIdAscPriorityAscAssetSymbolAsc().stream().filter(b -> b.getArchivedAt() == null)
                .forEach(b -> links.put(b.getUser().getId() + "|" + b.getWallet().getId() + "|" + b.getAssetSymbol(), b));
        // clé lien = user|wallet|actif ; par jour on garde la ligne du plan le plus récent (la liste est triée jour desc, création desc)
        Map<String, Map<LocalDate, Point>> byLink = new LinkedHashMap<>();
        Map<String, String> labels = new LinkedHashMap<>();
        Map<String, Long> owners = new LinkedHashMap<>();
        for (RainbowLiveOrderPlan plan : window) {
            for (RainbowLiveOrderPlanAsset a : plan.getAssets()) {
                String key = plan.getUser().getId() + "|" + a.getWalletId() + "|" + a.getAssetSymbol();
                if (!links.containsKey(key)) {
                    continue;
                }
                byLink.computeIfAbsent(key, k -> new TreeMap<>()).putIfAbsent(plan.getDay(), new Point(plan.getDay(),
                        orZero(a.getCarryInUsd()), orZero(a.getCarryOutUsd()), a.getBaseAmount(), plan.getCreatedAt(), a.isSimulated()));
                labels.putIfAbsent(key, a.getAssetSymbol() + "@" + a.getWalletId() + " " + plan.getUser().getUsername());
                owners.putIfAbsent(key, plan.getUser().getId());
            }
        }
        List<CheckResult> results = new ArrayList<>();
        byLink.forEach((key, days) -> {
            List<Point> series = new ArrayList<>(days.values());
            series.sort(Comparator.comparing(Point::day));
            RainbowLiveBinding link = links.get(key);
            BigDecimal minBuy = link.getMinBuyUsd() == null ? BigDecimal.ZERO : BigDecimal.valueOf(link.getMinBuyUsd());
            List<String> problems = evaluate(series, minBuy, link.getCarryResetAt());
            if (!problems.isEmpty()) {
                results.add(CheckResult.warn("carry " + labels.get(key), labels.get(key) + " : " + String.join(" ; ", problems))
                        .gated(null).forUser(owners.get(key)));
            }
        });
        return results;
    }

    /** Anomalies d'un lien (série triée par jour, la dernière valeur est le carry actuel). Vide = rien à signaler. */
    List<String> evaluate(List<Point> series, BigDecimal minBuy, Instant resetAt) {
        List<String> out = new ArrayList<>();
        if (series.isEmpty() || series.getLast().simulated()) {
            return out;
        }
        lost(series, resetAt).ifPresent(out::add);
        Point last = series.getLast();
        if (last.carry().signum() <= 0 || (resetAt != null && !last.createdAt().isAfter(resetAt))) {
            return out;
        }
        if (last.base() != null && last.base().signum() > 0
                && last.carry().compareTo(minBuy.add(last.base().multiply(BigDecimal.valueOf(maxMultiple)))) > 0) {
            out.add("carry " + usd(last.carry()) + " > minimum d'achat " + usd(minBuy) + " + " + maxMultiple
                    + " × le montant de base (" + usd(last.base()) + ")");
        }
        List<BigDecimal> distinct = new ArrayList<>();
        for (Point p : series) {
            if (p.carry().compareTo(minBuy) > 0 && (distinct.isEmpty() || distinct.getLast().compareTo(p.carry()) != 0)) {
                distinct.add(p.carry());
            } else if (p.carry().compareTo(minBuy) <= 0) {
                distinct.clear();
            }
        }
        if (distinct.size() >= growthSteps) {
            boolean rising = true;
            for (int i = distinct.size() - growthSteps + 1; i < distinct.size(); i++) {
                rising &= distinct.get(i).compareTo(distinct.get(i - 1)) > 0;
            }
            if (rising) {
                out.add("carry en hausse (" + String.join(" → ", distinct.subList(distinct.size() - growthSteps, distinct.size())
                        .stream().map(CarryCheck::usd).toList()) + ")");
            }
        }
        return out;
    }

    /** Dernière paire de jours réels où le carry sortant n'est pas repris. */
    private static Optional<String> lost(List<Point> series, Instant resetAt) {
        for (int i = series.size() - 1; i > 0; i--) {
            Point previous = series.get(i - 1);
            Point current = series.get(i);
            boolean reset = resetAt != null && !previous.createdAt().isAfter(resetAt);
            boolean baseChanged = previous.base() != null && current.base() != null && previous.base().compareTo(current.base()) != 0;
            if (!previous.simulated() && !current.simulated() && !reset && !baseChanged
                    && previous.carry().subtract(current.carryIn()).compareTo(TOLERANCE) > 0) {
                return Optional.of("carry non reporté le " + current.day() + " : " + usd(previous.carry()) + " attendus, "
                        + usd(current.carryIn()) + " repris");
            }
        }
        return Optional.empty();
    }

    private static BigDecimal orZero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String usd(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString() + " $";
    }
}
