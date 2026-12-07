package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService.ReturnLimits;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Point d'entrée du retour dans la bande pour la passe live de 23:55 : interrupteur admin ({@code returnEnabled}, défaut coupé) et
 * plafonds dédiés lus à chaque passe. Interrupteur coupé ou aucune demande {@code ACTIVE} ⇒ {@link #begin} rend {@code null} et la
 * passe est strictement celle d'avant.
 */
@Service
@RequiredArgsConstructor
public class ReturnLiveService {

    private final ExecutionControlService control;
    private final ReturnRequestService requests;

    /** Passe d'un utilisateur ; {@code null} si le retour est coupé ou si l'utilisateur n'a aucune demande {@code ACTIVE}. */
    public Pass begin(Long userId) {
        ReturnLimits limits = ReturnLimits.of(control.current());
        if (!limits.enabled()) {
            return null;
        }
        Map<Long, ReturnRequest> active = requests.activeByWallet(userId);
        return active.isEmpty() ? null : new Pass(userId, active, limits.maxOrderUsd().doubleValue(), limits.maxDayUsd().doubleValue(),
                limits.minLinkValueUsd().doubleValue());
    }

    /** État d'un utilisateur pour la passe : plafond de jour restant (partagé entre ses wallets) et ordres par wallet (calculés une fois). */
    public final class Pass {
        private final Long userId;
        private final Map<Long, ReturnRequest> active;
        private final double orderCapUsd;
        private final double minLinkValueUsd;
        private double dayLeftUsd;
        private final Map<Long, ReturnRequestService.DayPlan> plans = new HashMap<>();
        private final Map<Long, Boolean> planned = new HashMap<>();

        private Pass(Long userId, Map<Long, ReturnRequest> active, double orderCapUsd, double dayCapUsd, double minLinkValueUsd) {
            this.userId = userId;
            this.active = active;
            this.orderCapUsd = orderCapUsd;
            this.minLinkValueUsd = minLinkValueUsd;
            this.dayLeftUsd = dayCapUsd;
        }

        boolean concerns(Long walletId) {
            return active.containsKey(walletId);
        }

        /** Ordre de retour d'un lien : le wallet est calculé à la première lecture exploitable (prorata sur ses liens), puis réutilisé. */
        ReturnCore.LinkOrder orderFor(Long bindingId, Long walletId, LocalDate day, double bandMin, double bandMax, double marginPct,
                                      PortfolioReading reading, Map<String, Double> closes,
                                      Map<Long, ReturnRequestService.LinkRef> walletLinks) {
            if (!concerns(walletId) || !reading.isOk()) {
                return null;
            }
            if (planned.putIfAbsent(walletId, Boolean.TRUE) == null) {
                ReturnRequestService.DayPlan plan = requests.planDay(userId, walletId, day, bandMin, bandMax, reading, closes,
                        walletLinks, marginPct, dayLeftUsd, orderCapUsd, minLinkValueUsd);
                if (plan != null) {
                    plans.put(walletId, plan);
                    dayLeftUsd = Math.max(0.0, dayLeftUsd - plan.totalUsd());
                }
            }
            ReturnRequestService.DayPlan plan = plans.get(walletId);
            return plan == null ? null : plan.orders().get(bindingId);
        }

        /** Rejeu d'un lien déjà journalisé : son ordre de retour reste décompté du plafond de jour. */
        void noteReplayed(double usd) {
            dayLeftUsd = Math.max(0.0, dayLeftUsd - usd);
        }

        Map<Long, ReturnRequestService.LinkRef> linksOf(Long walletId, Iterable<LiveSlot> slots) {
            Map<Long, ReturnRequestService.LinkRef> links = new LinkedHashMap<>();
            for (LiveSlot slot : slots) {
                if (walletId.equals(slot.walletId())) {
                    links.put(slot.bindingId(), new ReturnRequestService.LinkRef(slot.assetSymbol(), slot.bagPercent()));
                }
            }
            return links;
        }
    }
}
