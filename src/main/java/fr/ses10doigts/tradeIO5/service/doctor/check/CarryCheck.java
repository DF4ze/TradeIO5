package fr.ses10doigts.tradeIO5.service.doctor.check;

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
 * Surveillance du carry par utilisateur et par lien (STRATEGY, {@code decisions/carry-reliquat-reset-surveillance}). Un carry est normal ;
 * c'est sa dérive qui inquiète (plafond trop bas, minimum jamais atteint). Trois signaux, seuils relatifs au {@code baseAmount} du lien (3 $
 * de carry sur 3 $ visés est normal, 300 $ ne l'est pas) :
 * <ol>
 *   <li>carry actuel &gt; N × {@code baseAmount} ({@code tradeio.doctor.carry-max-multiple}) ;</li>
 *   <li>carry en hausse sur N valeurs successives (30 puis 40 puis 50 ; {@code tradeio.doctor.carry-growth-steps}) ;</li>
 *   <li>carry non nul depuis plus de N jours consécutifs ({@code tradeio.doctor.carry-max-age-days}).</li>
 * </ol>
 * Lignes simulées ignorées. WARN soumis au seuil de persistance STRATEGY ({@link CheckResult#gated}). Le reset du carry (lien ou global)
 * remet la série à zéro (plans créés avant le reset non lus : leur carry sortant n'est plus repris, mais l'historique reste ; la dérive
 * disparaît au plan suivant).
 */
@Component
@RequiredArgsConstructor
public class CarryCheck implements DoctorCheck {

    private final RainbowLiveOrderPlanRepository plans;
    private final DomainClock clock;

    @Value(DoctorDefaults.CARRY_MAX_MULTIPLE)
    @Setter
    private int maxMultiple = 3;
    @Value(DoctorDefaults.CARRY_GROWTH_STEPS)
    @Setter
    private int growthSteps = 3;
    @Value(DoctorDefaults.CARRY_MAX_AGE_DAYS)
    @Setter
    private int maxAgeDays = DoctorDefaults.CARRY_MAX_AGE_DAYS_DEFAULT;

    @Override
    public String id() {
        return "CARRY";
    }

    @Override
    public String label() {
        return "Carry : montant anormal, en hausse ou reporté trop longtemps";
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
    record Point(LocalDate day, BigDecimal carry, BigDecimal base) {
    }

    @Override
    @Transactional(readOnly = true)
    public List<CheckResult> run() {
        LocalDate today = RainbowLiveExecutionService.dayFor(clock.now());
        int lookback = Math.max(maxAgeDays, growthSteps * 3) + 2;
        List<RainbowLiveOrderPlan> window = plans.findAdminPlans(PlanStatus.SUPERSEDED, today.minusDays(lookback), today, null);
        // clé lien = user|wallet|actif ; par jour on garde la ligne du plan le plus récent (la liste est triée jour desc, création desc)
        Map<String, Map<LocalDate, Point>> byLink = new LinkedHashMap<>();
        Map<String, String> labels = new LinkedHashMap<>();
        Map<String, Long> owners = new LinkedHashMap<>();
        for (RainbowLiveOrderPlan plan : window) {
            for (RainbowLiveOrderPlanAsset a : plan.getAssets()) {
                if (a.isSimulated()) {
                    continue;
                }
                String key = plan.getUser().getId() + "|" + a.getWalletId() + "|" + a.getAssetSymbol();
                BigDecimal carry = a.getCarryOutUsd() == null ? BigDecimal.ZERO : a.getCarryOutUsd();
                byLink.computeIfAbsent(key, k -> new TreeMap<>()).putIfAbsent(plan.getDay(), new Point(plan.getDay(), carry, a.getBaseAmount()));
                labels.putIfAbsent(key, a.getAssetSymbol() + (a.getWalletId() == null ? "" : "@" + a.getWalletId()) + " " + plan.getUser().getUsername());
                owners.putIfAbsent(key, plan.getUser().getId());
            }
        }
        List<CheckResult> results = new ArrayList<>();
        byLink.forEach((key, days) -> {
            List<Point> series = new ArrayList<>(days.values());
            series.sort(Comparator.comparing(Point::day));
            List<String> problems = evaluate(series);
            if (!problems.isEmpty()) {
                results.add(CheckResult.warn("carry " + labels.get(key), labels.get(key) + " : " + String.join(" ; ", problems))
                        .gated(null).forUser(owners.get(key)));
            }
        });
        return results;
    }

    /** Signaux de dérive d'un lien (série triée par jour, la dernière valeur est le carry actuel). Vide = rien à signaler. */
    List<String> evaluate(List<Point> series) {
        List<String> out = new ArrayList<>();
        if (series.isEmpty()) {
            return out;
        }
        Point last = series.getLast();
        if (last.carry().signum() <= 0) {
            return out;
        }
        if (last.base() != null && last.base().signum() > 0
                && last.carry().compareTo(last.base().multiply(BigDecimal.valueOf(maxMultiple))) > 0) {
            out.add("carry " + usd(last.carry()) + " > " + maxMultiple + " × le montant de base (" + usd(last.base()) + ")");
        }
        List<BigDecimal> distinct = new ArrayList<>();
        for (Point p : series) {
            if (p.carry().signum() > 0 && (distinct.isEmpty() || distinct.getLast().compareTo(p.carry()) != 0)) {
                distinct.add(p.carry());
            } else if (p.carry().signum() <= 0) {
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
        int age = 0;
        for (int i = series.size() - 1; i >= 0 && series.get(i).carry().signum() > 0; i--) {
            age++;
        }
        if (age > maxAgeDays) {
            out.add("reporté depuis " + age + " jours");
        }
        return out;
    }

    private static String usd(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString() + " $";
    }
}
