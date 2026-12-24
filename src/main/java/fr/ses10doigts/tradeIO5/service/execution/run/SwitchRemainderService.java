package fr.ses10doigts.tradeIO5.service.execution.run;

import fr.ses10doigts.tradeIO5.model.entity.execution.PlanOrigin;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlan;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.market.instrument.ExecutionDefaults;
import fr.ses10doigts.tradeIO5.service.notification.NotificationEvent;
import fr.ses10doigts.tradeIO5.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Suivi des reliquats de switch : les sorties sont relancées périodiquement (le kill switch reste prioritaire), tout reliquat
 * (sortie ou rachat à valider) est signalé aux admins, et le signal est clos dès qu'il n'y en a plus.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SwitchRemainderService {

    private static final String KEY_PREFIX = "SWITCH_REMAINDER:";

    private final OrderExecutor executor;
    private final RainbowLiveOrderPlanRepository plans;
    private final NotificationService notifications;
    private final DomainClock clock;

    @Scheduled(fixedDelayString = ExecutionDefaults.EXIT_RETRY_DELAY, initialDelayString = ExecutionDefaults.EXIT_RETRY_DELAY)
    public void run() {
        LocalDate today = LocalDate.ofInstant(clock.now(), ZoneOffset.UTC);
        for (RainbowLiveOrderPlan plan : plans.findAdminPlans(PlanStatus.SUPERSEDED,
                today.minusDays(ExecutionDefaults.REMAINDER_LOOKBACK_DAYS), today, null)) {
            try {
                follow(plan.getId());
            } catch (RuntimeException e) {
                log.error("Reliquat de switch : échec du suivi du plan {}", plan.getId(), e);
            }
        }
    }

    void follow(Long planId) {
        List<OrderExecutor.Pending> pending = executor.pendingRemainders(planId);
        if (pending.stream().anyMatch(p -> p.origin() == PlanOrigin.SWITCH_EXIT)) {
            executor.resume(planId, Set.of(PlanOrigin.SWITCH_EXIT));
            pending = executor.pendingRemainders(planId);
        }
        String key = KEY_PREFIX + planId;
        if (pending.isEmpty()) {
            notifications.clearForAdmins(key);
            return;
        }
        boolean exit = pending.stream().anyMatch(p -> p.origin() == PlanOrigin.SWITCH_EXIT);
        String detail = pending.stream().map(p -> p.asset() + " (" + (p.origin() == PlanOrigin.SWITCH_EXIT ? "sortie" : "rachat") + ", "
                + p.ratio().multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP) + " % restant)")
                .collect(Collectors.joining(", "));
        notifications.publishToAdmins(new NotificationEvent(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM,
                exit ? NotificationSeverity.ERROR : NotificationSeverity.WARNING, key,
                "Switch incomplet, plan " + planId + " : " + detail
                        + (exit ? " — relance automatique (kill switch prioritaire)" : " — à valider dans l'admin"), null));
    }
}
