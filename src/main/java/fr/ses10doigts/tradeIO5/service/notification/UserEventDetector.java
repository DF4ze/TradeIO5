package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.execution.OrderPlanDtos.AssetDto;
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
import fr.ses10doigts.tradeIO5.repository.dca.bench.ReturnRequestRepository;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ReturnRequestService;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.SizingCore;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRunRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveRunRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.execution.plan.OrderPlanQueryService;
import fr.ses10doigts.tradeIO5.service.execution.run.ExecutionBlockReason;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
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
 * jeu Bull / Bear, achat reporté (carry). Lecture en base uniquement, aucun appel exchange.
 */
@Component
@RequiredArgsConstructor
public class UserEventDetector {

    private final OrderPlanQueryService planQuery;
    private final RainbowLiveBindingRepository bindings;
    private final RainbowLiveBindingRunRepository bindingRuns;
    private final RainbowLiveRunRepository runs;
    private final DomainClock clock;
    private final ReturnRequestRepository returnRequests;
    private final fr.ses10doigts.tradeIO5.repository.WalletRepository wallets;

    @Transactional(readOnly = true)
    public List<NotificationEvent> events(User user) {
        LocalDate today = LocalDate.ofInstant(clock.now(), ZoneOffset.UTC);
        List<RainbowLiveBinding> active = bindings.findByUserOrderByPriorityAscAssetSymbolAsc(user).stream()
                .filter(b -> b.executionMode() != BindingExecutionMode.DISABLED).toList();
        List<NotificationEvent> out = new ArrayList<>();
        Optional<PlanDto> latest = planQuery.latest(user);
        latest.flatMap(UserEventDetector::clamped).ifPresent(out::add);
        latest.ifPresent(plan -> out.addAll(carries(plan, this::providerOfWallet)));
        out.addAll(bandLimits(user, active, today));
        out.addAll(regimeSwitches(active, today));
        out.addAll(returnEnds(user));
        out.addAll(returnSignalOpposite(user, active, today));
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
     * Carry : une notification par ligne d'actif du dernier plan dont le report sortant est positif (état dérivé du plan, pas de compteur). Les
     * lignes en simulation sont ignorées (rien n'est réellement reporté). Clé par lien (wallet × actif) : elle disparaît, donc la notification
     * se clôt, dès que le carry retombe à 0 (achat passé). Le montant du message est celui du report à l'ouverture.
     */
    static List<NotificationEvent> carries(PlanDto plan) {
        return carries(plan, walletId -> null);
    }

    /** Idem, avec le provider du wallet de chaque ligne. */
    static List<NotificationEvent> carries(PlanDto plan, java.util.function.Function<Long, String> providerOfWallet) {
        return plan.assets().stream().filter(a -> !a.simulated() && a.carryOutUsd() != null && a.carryOutUsd().signum() > 0)
                .map(a -> event(NotificationType.CARRY, a.walletId() + ":" + a.assetSymbol(), carryMessage(a), a.assetSymbol(),
                        a.walletId() == null ? null : providerOfWallet.apply(a.walletId()))).toList();
    }

    private String providerOfWallet(Long walletId) {
        return wallets.findById(walletId).map(w -> w.getWebProviderCode() == null ? null : w.getWebProviderCode().name()).orElse(null);
    }

    private static String providerOf(RainbowLiveBinding b) {
        return b.getWallet() == null || b.getWallet().getWebProviderCode() == null ? null : b.getWallet().getWebProviderCode().name();
    }

    private static String carryMessage(AssetDto a) {
        return "Achat de " + a.carryOutUsd().setScale(2, RoundingMode.HALF_UP).toPlainString() + " USDC reporté sur " + a.assetSymbol()
                + " (sous le minimum du provider)";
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
            RainbowLiveBinding b = wanted.get(e.getKey());
            String asset = b.getAssetSymbol();
            return event(NotificationType.BAND_LIMIT, e.getKey().toString(), "Borne d'exposition atteinte sur " + asset + " : ordre ramené à zéro", asset,
                    providerOf(b));
        }).toList();
    }

    /**
     * Retour dans la bande terminé (exposition revenue dans la bande) ou annulé automatiquement (bande modifiée), sur la fenêtre
     * {@link NotificationDefaults#RETURN_END_WINDOW_DAYS}. Une annulation voulue par l'utilisateur ne notifie pas ; le motif d'une
     * annulation automatique est dans le texte. Clé par demande.
     */
    List<NotificationEvent> returnEnds(User user) {
        List<NotificationEvent> out = new ArrayList<>();
        for (ReturnRequest r : returnRequests.findByUserIdAndEndedAtAfter(user.getId(),
                clock.now().minus(java.time.Duration.ofDays(NotificationDefaults.RETURN_END_WINDOW_DAYS)))) {
            if (r.getStatus() == ReturnStatus.DONE) {
                out.add(event(NotificationType.RETURN_DONE, r.getId().toString(), "Retour dans la bande terminé : l'exposition est dans la bande", null));
            } else if (r.getStatus() == ReturnStatus.CANCELLED && !ReturnRequestService.END_CANCELLED.equals(r.getEndReason())) {
                out.add(event(NotificationType.RETURN_CANCELLED, r.getId().toString(), ReturnRequestService.END_NO_ELIGIBLE_LINK.equals(r.getEndReason()) ? NotificationDefaults.RETURN_CANCELLED_NO_ELIGIBLE_LINK
                        : NotificationDefaults.RETURN_CANCELLED_BAND_CHANGED, null));
            }
        }
        return out;
    }

    /** Signal opposé : le dernier jour d'un lien porte un retour appliqué alors que le signal voulait l'inverse. Clé par lien et jour. */
    List<NotificationEvent> returnSignalOpposite(User user, List<RainbowLiveBinding> active, LocalDate today) {
        Map<Long, RainbowLiveBinding> wanted = new LinkedHashMap<>();
        active.forEach(b -> wanted.put(b.getId(), b));
        List<NotificationEvent> out = new ArrayList<>();
        for (RainbowLiveBindingRun run : bindingRuns.findByBindingUserAndDayBetweenOrderByDayDesc(user, today.minusDays(1), today)) {
            if (!wanted.containsKey(run.getBinding().getId()) || run.getLive() == null) {
                continue;
            }
            String journal = run.getLive().getModulation();
            if (SizingCore.returnAppliedIn(journal) && journal.contains("\"signalOpposite\":true")) {
                RainbowLiveBinding b = wanted.get(run.getBinding().getId());
                String asset = b.getAssetSymbol();
                out.add(event(NotificationType.RETURN_SIGNAL_OPPOSITE, run.getBinding().getId() + ":" + run.getDay(),
                        "Retour dans la bande prioritaire sur " + asset + " : le signal du jour allait à l'inverse", asset, providerOf(b)));
            }
        }
        return out;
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
        return event(type, target, message, asset, null);
    }

    private static NotificationEvent event(NotificationType type, String target, String message, String asset, String provider) {
        return new NotificationEvent(NotificationFlow.USER, type, NotificationSeverity.INFO, type + ":" + target, message, asset, provider);
    }
}
