package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService.ReturnLimits;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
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
        return requests.active(userId).isEmpty() ? null : new Pass(userId, limits.maxOrderUsd().doubleValue(),
                limits.maxDayUsd().doubleValue(), limits.minLinkValueUsd().doubleValue());
    }

    /** État d'un utilisateur pour la passe : plafond de jour restant et ordres par lien, calculés une seule fois. */
    public final class Pass {
        private final Long userId;
        private final double orderCapUsd;
        private final double minLinkValueUsd;
        private double dayLeftUsd;
        private ReturnRequestService.DayPlan plan;
        private boolean planned;

        private Pass(Long userId, double orderCapUsd, double dayCapUsd, double minLinkValueUsd) {
            this.userId = userId;
            this.orderCapUsd = orderCapUsd;
            this.minLinkValueUsd = minLinkValueUsd;
            this.dayLeftUsd = dayCapUsd;
        }

        /** Ordre de retour d'un lien : le plan global est calculé au premier appel (prorata sur les liens), puis réutilisé. */
        ReturnCore.LinkOrder orderFor(Long bindingId, LocalDate day, double bandMin, double bandMax, double marginPct,
                                      double assetsValue, double totalValue, Map<Long, PortfolioReading> readings,
                                      Map<String, Double> closes, Iterable<LiveSlot> slots) {
            if (!planned) {
                planned = true;
                plan = requests.planDay(userId, day, bandMin, bandMax,
                        new ReturnRequestService.Holdings(assetsValue, totalValue, readings), closes, linksOf(slots), marginPct,
                        dayLeftUsd, orderCapUsd, minLinkValueUsd);
                if (plan != null) {
                    dayLeftUsd = Math.max(0.0, dayLeftUsd - plan.totalUsd());
                }
            }
            return plan == null ? null : plan.orders().get(bindingId);
        }

        /** Rejeu d'un lien déjà journalisé : son ordre de retour reste décompté du plafond de jour. */
        void noteReplayed(double usd) {
            dayLeftUsd = Math.max(0.0, dayLeftUsd - usd);
        }

        private Map<Long, ReturnRequestService.LinkRef> linksOf(Iterable<LiveSlot> slots) {
            Map<Long, ReturnRequestService.LinkRef> links = new LinkedHashMap<>();
            for (LiveSlot slot : slots) {
                links.put(slot.bindingId(), new ReturnRequestService.LinkRef(slot.walletId(), slot.assetSymbol(), slot.bagPercent()));
            }
            return links;
        }
    }
}
