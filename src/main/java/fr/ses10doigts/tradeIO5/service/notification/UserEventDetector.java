package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.PlanDto;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.AssetAffectation;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BindingExecutionMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBindingRun;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLivePassBlock;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveRun;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRunRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveRunRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.execution.plan.OrderPlanQueryService;
import fr.ses10doigts.tradeIO5.service.execution.run.ExecutionBlockReason;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Événements du flux user qui ne sont pas des alertes affichées en bannière : ordre limité au plafond, borne d'exposition atteinte, changement de
 * jeu Bull / Bear. Lecture en base uniquement, aucun appel exchange.
 */
@Component
@RequiredArgsConstructor
public class UserEventDetector {

    private final OrderPlanQueryService planQuery;
    private final RainbowLiveBindingRepository bindings;
    private final RainbowLiveBindingRunRepository bindingRuns;
    private final RainbowLiveRunRepository runs;
    private final DomainClock clock;

    @Transactional(readOnly = true)
    public List<NotificationEvent> events(User user) {
        LocalDate today = LocalDate.ofInstant(clock.now(), ZoneOffset.UTC);
        List<RainbowLiveBinding> active = bindings.findByUserOrderByPriorityAscAssetSymbolAsc(user).stream()
                .filter(b -> b.executionMode() != BindingExecutionMode.DISABLED).toList();
        List<NotificationEvent> out = new ArrayList<>();
        planQuery.latest(user).flatMap(UserEventDetector::clamped).ifPresent(out::add);
        out.addAll(bandLimits(user, active, today));
        out.addAll(regimeSwitches(active, today));
        return out;
    }

    static Optional<NotificationEvent> clamped(PlanDto plan) {
        String reason = plan.executionBlockReason();
        if (reason == null || !reason.contains(ExecutionBlockReason.CLAMPED_SUFFIX)) {
            return Optional.empty();
        }
        return Optional.of(event(NotificationType.ORDER_CLAMPED, plan.day().toString(), "Ordre limité au plafond (" + reason + ")", null));
    }

    /**
     * Borne atteinte : sur la fenêtre récente, le dernier fait marquant du lien est un ordre ramené à zéro par la bande, et non un ordre passé.
     * La condition ne clignote donc pas les jours sans signal ; elle disparaît après une action ou la fenêtre écoulée.
     */
    private List<NotificationEvent> bandLimits(User user, List<RainbowLiveBinding> active, LocalDate today) {
        Map<Long, RainbowLiveBinding> wanted = new LinkedHashMap<>();
        active.forEach(b -> wanted.put(b.getId(), b));
        Map<Long, Boolean> verdict = new LinkedHashMap<>();
        for (RainbowLiveBindingRun run : bindingRuns.findByBindingUserAndDayBetweenOrderByDayDesc(user,
                today.minusDays(NotificationDefaults.BAND_LIMIT_WINDOW_DAYS), today)) {
            Long id = run.getBinding().getId();
            if (!wanted.containsKey(id) || verdict.containsKey(id) || run.getLive() == null) {
                continue;
            }
            if (run.getLive().getBlockReason() == LiveBlockReason.BAND_LIMIT) {
                verdict.put(id, true);
            } else if (run.getLive().getActionType() == RainbowLiveAction.BUY || run.getLive().getActionType() == RainbowLiveAction.SELL) {
                verdict.put(id, false);
            }
        }
        return verdict.entrySet().stream().filter(Map.Entry::getValue).map(e -> {
            String asset = wanted.get(e.getKey()).getAssetSymbol();
            return event(NotificationType.BAND_LIMIT, e.getKey().toString(), "Borne d'exposition atteinte sur " + asset + " : ordre ramené à zéro", asset);
        }).toList();
    }

    private List<NotificationEvent> regimeSwitches(List<RainbowLiveBinding> active, LocalDate today) {
        Map<Long, AssetAffectation> affectations = new LinkedHashMap<>();
        active.stream().map(RainbowLiveBinding::getAffectation).filter(Objects::nonNull).forEach(a -> affectations.put(a.getId(), a));
        List<NotificationEvent> out = new ArrayList<>();
        for (AssetAffectation affectation : affectations.values()) {
            List<RainbowLiveRun> recent = runs.findByAffectationAndDayBetweenOrderByDayAsc(affectation, today.minusDays(2), today);
            if (recent.size() < 2) {
                continue;
            }
            regimeSwitch(affectation.getId(), affectation.getAssetSymbol(), recent.get(recent.size() - 2), recent.getLast(), today).ifPresent(out::add);
        }
        return out;
    }

    /** Switch : deux jours consécutifs, config inchangée (un réglage modifié n'est pas un switch), jeu actif différent ; dernier run récent. */
    static Optional<NotificationEvent> regimeSwitch(Long affectationId, String asset, RainbowLiveRun before, RainbowLiveRun last, LocalDate today) {
        RainbowLivePassBlock a = before.getSignal();
        RainbowLivePassBlock b = last.getSignal();
        if (a == null || b == null || last.getDay().isBefore(today.minusDays(1)) || !before.getDay().plusDays(1).equals(last.getDay())
                || a.getActiveSet() == null || b.getActiveSet() == null || a.getActiveSet().equals(b.getActiveSet())
                || !Objects.equals(a.getConfigHash(), b.getConfigHash())) {
            return Optional.empty();
        }
        return Optional.of(event(NotificationType.REGIME_SWITCH, affectationId + ":" + last.getDay(),
                "Changement de régime sur " + asset + " : « " + a.getActiveSet() + " » → « " + b.getActiveSet() + " »", asset));
    }

    private static NotificationEvent event(NotificationType type, String target, String message, String asset) {
        return new NotificationEvent(NotificationFlow.USER, type, NotificationSeverity.INFO, type + ":" + target, message, asset);
    }
}
