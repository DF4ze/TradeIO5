package fr.ses10doigts.tradeIO5.service.preferences;

import fr.ses10doigts.tradeIO5.model.dto.AlertDto;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveWalletDtos.LiveAssetDto;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveWalletDtos.LiveSnapshotDto;
import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.PlanDto;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.RainbowLiveWalletQueryService;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.execution.plan.OrderPlanQueryService;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.NotificationCatalog;
import fr.ses10doigts.tradeIO5.service.notification.NotificationPreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Alertes de l'utilisateur, <b>dérivées</b> des statuts déjà en base (dernier snapshot de chaque lien, état de route, dernier
 * plan d'ordres) : aucun état propre, aucun appel exchange. {@link #derive} les donne toutes (source des notifications) ;
 * {@link #alerts} ne garde que celles que l'utilisateur veut dans l'app (bannières).
 */
@Service
@RequiredArgsConstructor
public class UserAlertService {

    private static final String WARNING = "WARNING";
    private static final String ERROR = "ERROR";

    private final RainbowLiveWalletQueryService walletQuery;
    private final OrderPlanQueryService planQuery;
    private final NotificationPreferenceService preferences;
    private final DomainClock clock;

    public List<AlertDto> alerts(User user) {
        Map<NotificationCatalog, Set<PreferenceChannel>> matrix = preferences.matrix(user);
        return derive(user).stream()
                .filter(a -> matrix.get(NotificationCatalog.valueOf(a.type().name())).contains(PreferenceChannel.ON_APP)).toList();
    }

    public List<AlertDto> derive(User user) {
        List<AlertDto> all = new ArrayList<>();
        for (LiveAssetDto asset : walletQuery.liveAssets(user)) {
            assetAlerts(asset, all);
        }
        planQuery.latest(user).ifPresent(plan -> planAlerts(plan, clock.now(), all));
        return all;
    }

    private static void assetAlerts(LiveAssetDto a, List<AlertDto> out) {
        LiveSnapshotDto s = a.snapshot();
        if ("CREDENTIAL_INVALID".equals(a.tradability()) || "BALANCE_UNAVAILABLE".equals(a.tradability())) {
            out.add(alert(AlertType.CREDENTIAL_PROBLEM, ERROR, a, s, "Clé rejetée ou soldes illisibles sur " + a.exchange()));
        }
        if ("NOT_TRADABLE_WITHOUT_FIAT".equals(a.tradability()) || (s != null && s.status() == PortfolioStatus.NOT_TRADABLE)) {
            out.add(alert(AlertType.NOT_TRADABLE, WARNING, a, s, a.assetSymbol() + " non tradable sur " + a.exchange()
                    + " sans monnaie fiat : aucune action"));
        }
        if (s != null && s.status() == PortfolioStatus.UNAVAILABLE) {
            out.add(alert(AlertType.DATA_UNAVAILABLE, WARNING, a, s, "Données indisponibles pour " + a.assetSymbol()
                    + " : aucune action"));
        }
        if (s != null && s.liveActionType() == RainbowLiveAction.BLOCKED) {
            out.add(alert(AlertType.BUY_BLOCKED, WARNING, a, s, "Achat " + a.assetSymbol() + " bloqué (" + s.blockReason() + ")"));
        }
        if (a.transit() != null && !a.transit().isEmpty()) {
            out.add(alert(AlertType.TRANSIT_STOCK, WARNING, a, s, "Stock intermédiaire en transit pour " + a.assetSymbol()
                    + " : jambe 2 en attente"));
        }
    }

    private static void planAlerts(PlanDto plan, Instant now, List<AlertDto> out) {
        String status = "Dernier plan d'ordres " + plan.status() + (plan.blockReason() == null ? "" : " (" + plan.blockReason() + ")");
        switch (plan.status()) {
            case BLOCKED, FAILED -> out.add(planAlert(AlertType.PLAN_PROBLEM, ERROR, plan, status));
            case PARTIAL -> {
                if (!simulationOnly(plan)) {
                    out.add(planAlert(AlertType.PLAN_INCOMPLETE, WARNING, plan, status));
                }
            }
            case EXPIRED -> {
                if (realStepLeft(plan)) {
                    out.add(planAlert(AlertType.PLAN_INCOMPLETE, WARNING, plan, status));
                }
            }
            default -> { }
        }
        if (unknownOutcome(plan, now)) {
            out.add(planAlert(AlertType.ORDER_UNKNOWN, ERROR, plan, "Ordre réel à l'issue inconnue : vérifier sur l'exchange"));
        }
    }

    /** Plan partiel sans motif d'exécution (plafond...) dont seuls des actifs en simulation restent : rien de réel n'est empêché. */
    private static boolean simulationOnly(PlanDto plan) {
        return plan.unexecutedOnlySimulated() && (plan.executionBlockReason() == null || plan.executionBlockReason().isBlank());
    }

    /** Une étape réelle (hors simulation) n'a pas été remplie ; un plan qui n'avait rien à faire peut expirer sans bruit. */
    private static boolean realStepLeft(PlanDto plan) {
        return plan.assets().stream().filter(a -> !a.simulated())
                .anyMatch(a -> a.steps().stream().anyMatch(s -> s.status() != StepStatus.FILLED));
    }

    /** Étape {@code UNKNOWN}, ou exécution sans fin : tant que le plan s'exécute, la réconciliation automatique a d'abord son délai. */
    private static boolean unknownOutcome(PlanDto plan, Instant now) {
        boolean stuck = plan.executionStartedAt() != null
                && plan.executionStartedAt().isBefore(now.minus(Duration.ofMinutes(DoctorDefaults.PLAN_STUCK_MINUTES)));
        if (plan.status() == PlanStatus.EXECUTING) {
            return stuck;
        }
        return plan.assets().stream().anyMatch(a -> a.steps().stream().anyMatch(s -> s.status() == StepStatus.UNKNOWN));
    }

    private static AlertDto planAlert(AlertType type, String severity, PlanDto plan, String message) {
        return new AlertDto(type, severity, null, null, message, plan.day());
    }

    private static AlertDto alert(AlertType type, String severity, LiveAssetDto a, LiveSnapshotDto s, String message) {
        return new AlertDto(type, severity, a.assetSymbol(), a.bindingId(), message, s == null ? null : s.day(), a.exchange());
    }
}
