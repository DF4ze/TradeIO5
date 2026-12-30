package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.service.dca.atr.RebuyPlan;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * Cœur de dimensionnement PARTAGÉ live / simulation, sans I/O, sans entité JPA, sans exchange :
 * {@code (LiveDemand, position tradable, cash du pool, modulation) -> décision (action, montant, quantité, raison de blocage,
 * journal de modulation)}. Chaîne : modulation (puissance, biais, bande) des quantités demandées, vente plafonnée à la position
 * tradable, achat tout-ou-rien contre le {@link CashLedger}. Les ledgers fournis sont mis à jour par une action acceptée
 * (cash réservé, exposition). Le live ({@link LiveSizing}) l'appelle puis écrit son bloc ; la simulation l'appelle directement.
 */
@Slf4j
public final class SizingCore {

    private static final double EPSILON = 1e-9;
    /** Clé du bloc de journal du retour dans la bande ({@code return}) et son drapeau « ordre d'origine retour ». */
    public static final String RETURN_KEY = "return";
    public static final String APPLIED_KEY = "applied";

    /** Le journal JSON d'un bloc live porte un rachat au switch Bear -> Bull. */
    public static boolean rebuyIn(String journalJson) {
        return journalJson != null && journalJson.contains("\"switch\":\"REBUY\"");
    }

    /** Le journal JSON d'un bloc live porte une vente totale au switch Bull -> Bear. */
    public static boolean fullExitIn(String journalJson) {
        return journalJson != null && journalJson.contains("\"switch\":\"FULL_EXIT\"");
    }

    /** Le journal JSON d'un bloc live porte un ordre de retour appliqué ({@code "return":{...,"applied":true}}). */
    public static boolean returnAppliedIn(String journalJson) {
        return journalJson != null && journalJson.contains("\"" + RETURN_KEY + "\"") && journalJson.contains("\"" + APPLIED_KEY + "\":true");
    }
    private static final com.fasterxml.jackson.databind.ObjectMapper JOURNAL_MAPPER = new com.fasterxml.jackson.databind.ObjectMapper();

    private SizingCore() {
    }

    /**
     * Décision du jour pour un lien. {@code amountUsdc} / {@code quantity} sont {@code null} quand aucune quantité n'est retenue
     * (même contrat que le bloc live) ; {@code journal} est {@code null} sans modulation.
     */
    public record Decision(RainbowLiveAction action, LiveBlockReason blockReason, Double amountUsdc, Double quantity,
                           Map<String, Object> journal) {

        /** Vrai si l'ordre est un ordre de retour dans la bande (origine {@code RETURN}, journal {@code return.applied}). */
        public boolean fromReturn() {
            return journal != null && journal.get(RETURN_KEY) instanceof Map<?, ?> info && Boolean.TRUE.equals(info.get(APPLIED_KEY));
        }

        /** Journal sérialisé (JSON) ; {@code null} sans modulation. */
        public String journalJson() {
            if (journal == null) {
                return null;
            }
            try {
                return JOURNAL_MAPPER.writeValueAsString(journal);
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                log.warn("Dimensionnement : journal de modulation non sérialisable : {}", e.getMessage());
                return null;
            }
        }
    }

    /**
     * @param assetSymbol actif (logs)
     * @param demand      demande du signal, déjà redimensionnée au montant de base du lien
     * @param tradable    position tradable (réelle ou simulée) du lien
     * @param ledger      pool de cash du wallet ; l'achat accepté y est réservé
     * @param modulation  modulation du lien ({@code null} ⇒ aucune)
     */
    public static Decision decide(String assetSymbol, LiveDemand demand, double tradable, CashLedger ledger,
                                  LiveModulation modulation) {
        return decide(assetSymbol, demand, tradable, ledger, modulation, null);
    }

    /**
     * Idem avec la part du lien dans l'ordre de retour dans la bande du jour ({@code null} ⇒ strictement la décision sans retour).
     * Retour prioritaire si sens opposé au signal ; même sens : le plus grand des deux, sans cumul ({@link ReturnCore#resolve}) ; les
     * ordres de switch (vente totale, rachat) restent prioritaires et ignorent le retour. Le bloc {@code return} du journal indique
     * l'ordre, s'il a été appliqué et si le signal voulait l'inverse.
     */
    public static Decision decide(String assetSymbol, LiveDemand demand, double tradable, CashLedger ledger,
                                  LiveModulation modulation, ReturnCore.LinkOrder returnOrder) {
        boolean switchOrder = demand.fullExit() || (demand.isRebuy() && demand.sellQty(tradable) <= 0);
        if (returnOrder == null || switchOrder) {
            return decideSignal(assetSymbol, demand, tradable, ledger, modulation);
        }
        Decision returned = decideReturn(assetSymbol, demand, tradable, ledger, modulation, returnOrder);
        if (returned != null) {
            return returned;
        }
        Decision signal = decideSignal(assetSymbol, demand, tradable, ledger, modulation);
        Map<String, Object> journal = signal.journal() == null ? new java.util.LinkedHashMap<>() : signal.journal();
        journal.put(RETURN_KEY, returnJournal(returnOrder, false, false, 0.0));
        return new Decision(signal.action(), signal.blockReason(), signal.amountUsdc(), signal.quantity(), journal);
    }

    /** Signal du jour modulé, sans effet de bord : {@code {action, montant USD}} (la vente l'emporte sur l'achat, comme ci-dessous). */
    private static ReturnSignal signalOf(String assetSymbol, LiveDemand demand, double tradable, CashLedger ledger, LiveModulation modulation) {
        double buyAmount = demand.buyAmount();
        double signalSell = demand.sellQty(tradable);
        double sellQty = signalSell;
        if (modulation != null && (buyAmount > EPSILON || signalSell > 0)) {
            LiveModulation.Outcome modulated = modulation.modulate(buyAmount, signalSell, demand.close());
            buyAmount = modulated.buyAmount();
            sellQty = modulated.sellQty();
        }
        if (signalSell > 0) {
            double qty = Math.min(sellQty, tradable);
            return new ReturnSignal(qty > EPSILON ? RainbowLiveAction.SELL : RainbowLiveAction.NONE, qty * demand.close());
        }
        if (modulation != null && buyAmount > EPSILON) {
            buyAmount = modulation.brakeBuy(modulation.capBuyToAsset(assetSymbol, buyAmount), ledger.remaining());
        }
        if (demand.buyAmount() > EPSILON && buyAmount > EPSILON) {
            return new ReturnSignal(RainbowLiveAction.BUY, buyAmount);
        }
        return new ReturnSignal(RainbowLiveAction.NONE, 0.0);
    }

    private record ReturnSignal(RainbowLiveAction action, double usd) {
    }

    /** Décision d'origine retour, ou {@code null} si le signal l'emporte (ou si le retour ne peut rien placer). */
    private static Decision decideReturn(String assetSymbol, LiveDemand demand, double tradable, CashLedger ledger,
                                         LiveModulation modulation, ReturnCore.LinkOrder order) {
        double close = demand.close();
        boolean sell = order.direction() == ReturnDirection.SELL;
        double wanted = sell ? Math.min(order.usd(), tradable * close)
                : (modulation == null ? order.usd() : modulation.capBuyToAsset(assetSymbol, modulation.capBuyToBand(order.usd())));
        if (wanted <= EPSILON) {
            return null;
        }
        ReturnSignal signal = signalOf(assetSymbol, demand, tradable, ledger, modulation);
        ReturnCore.Resolution resolution = ReturnCore.resolve(order.direction(), wanted, signal.action(), signal.usd());
        if (!resolution.fromReturn()) {
            return null;
        }
        double amount = resolution.amountUsd();
        double quantity = amount / close;
        Map<String, Object> journal = new java.util.LinkedHashMap<>();
        journal.put(RETURN_KEY, returnJournal(order, true, resolution.signalOpposite(), amount));
        journal.put("action", resolution.action().name());
        journal.put("finalAmountUsd", amount);
        journal.put("finalQuantity", quantity);
        if (sell) {
            applyToExposure(modulation, RainbowLiveAction.SELL, assetSymbol, amount);
            log.debug("Bench Rainbow live : retour dans la bande, vente de {} : {} USD", assetSymbol, amount);
            return withExposure(new Decision(RainbowLiveAction.SELL, LiveBlockReason.NONE, amount, quantity, journal), modulation);
        }
        if (!ledger.tryReserve(amount)) {
            log.debug("Bench Rainbow live : retour dans la bande, achat {} USD de {} bloqué, cash restant {} USD", amount, assetSymbol,
                    ledger.remaining());
            journal.put("action", RainbowLiveAction.BLOCKED.name());
            return new Decision(RainbowLiveAction.BLOCKED, LiveBlockReason.INSUFFICIENT_CASH, amount, quantity, journal);
        }
        applyToExposure(modulation, RainbowLiveAction.BUY, assetSymbol, amount);
        log.debug("Bench Rainbow live : retour dans la bande, achat de {} : {} USD", assetSymbol, amount);
        return withExposure(new Decision(RainbowLiveAction.BUY, LiveBlockReason.NONE, amount, quantity, journal), modulation);
    }

    private static Decision withExposure(Decision decision, LiveModulation modulation) {
        ExposureLedger exposure = modulation == null ? null : modulation.exposure();
        if (exposure != null && exposure.isKnown()) {
            decision.journal().put("exposureAfter", Math.round(exposure.exposurePct() * 1e6) / 1e6);
        }
        return decision;
    }

    private static Map<String, Object> returnJournal(ReturnCore.LinkOrder order, boolean applied, boolean signalOpposite, double amount) {
        Map<String, Object> info = new java.util.LinkedHashMap<>(order.info());
        info.put("direction", order.direction().name());
        info.put("linkOrderUsd", order.usd());
        info.put(APPLIED_KEY, applied);
        info.put("signalOpposite", signalOpposite);
        info.put("appliedUsd", applied ? amount : 0.0);
        return info;
    }

    private static Decision decideSignal(String assetSymbol, LiveDemand demand, double tradable, CashLedger ledger,
                                         LiveModulation modulation) {
        if (demand.fullExit()) {
            return fullExit(assetSymbol, demand, tradable, modulation);
        }
        if (demand.isRebuy() && demand.sellQty(tradable) <= 0) {
            return rebuy(assetSymbol, demand, ledger, modulation);
        }
        double buyAmount = demand.buyAmount();
        double close = demand.close();
        RainbowLiveAction action = RainbowLiveAction.NONE;
        LiveBlockReason reason = LiveBlockReason.NONE;
        Double amount = null;
        Double quantity = null;

        double signalSell = demand.sellQty(tradable);
        double sellQty = signalSell;
        LiveModulation.Outcome modulated = null;
        if (modulation != null && (buyAmount > EPSILON || signalSell > 0)) {
            modulated = modulation.modulate(buyAmount, signalSell, close);
            buyAmount = modulated.buyAmount();
            sellQty = modulated.sellQty();
        }
        double uncapped = buyAmount;
        if (modulation != null && buyAmount > EPSILON) {
            buyAmount = modulation.capBuyToAsset(assetSymbol, buyAmount);
        }
        boolean assetCapped = buyAmount < uncapped - EPSILON;
        double unbraked = buyAmount;
        if (modulation != null && buyAmount > EPSILON) {
            buyAmount = modulation.brakeBuy(buyAmount, ledger.remaining());
        }
        if (buyAmount > 0 && signalSell > 0) {
            log.warn("Bench Rainbow live : achat ET vente sur la même bougie pour {} : la vente l'emporte", assetSymbol);
        }
        if (signalSell > 0) {
            double qty = Math.min(sellQty, tradable);
            if (qty > EPSILON) {
                action = RainbowLiveAction.SELL;
                quantity = qty;
                amount = qty * close;
                applyToExposure(modulation, RainbowLiveAction.SELL, assetSymbol, qty * close);
            } else if (modulated != null) {
                reason = LiveBlockReason.BAND_LIMIT;
            }
        } else if (demand.buyAmount() > EPSILON) {
            if (buyAmount > EPSILON) {
                amount = buyAmount;
                quantity = buyAmount / close;
                if (ledger.tryReserve(buyAmount)) {
                    action = RainbowLiveAction.BUY;
                    applyToExposure(modulation, RainbowLiveAction.BUY, assetSymbol, buyAmount);
                } else {
                    action = RainbowLiveAction.BLOCKED;
                    reason = LiveBlockReason.INSUFFICIENT_CASH;
                }
            } else if (modulated != null) {
                reason = modulation.exposure() != null && modulation.exposure().isBuyBlocked()
                        ? LiveBlockReason.EXPOSURE_UNKNOWN
                        : assetCapped && unbraked <= EPSILON ? LiveBlockReason.ASSET_CAP : LiveBlockReason.BAND_LIMIT;
            }
        }
        Map<String, Object> journal = null;
        if (modulated != null) {
            journal = modulated.journal();
            journal.put("action", action.name());
            journal.put("finalAmountUsd", amount);
            journal.put("finalQuantity", quantity);
            if (buyAmount < unbraked - EPSILON && signalSell <= 0) {
                journal.put("cashBrakeFromUsd", Math.round(unbraked * 1e6) / 1e6);
            }
            if (assetCapped && signalSell <= 0) {
                journal.put("assetCapFromUsd", Math.round(uncapped * 1e6) / 1e6);
            }
            ExposureLedger exposure = modulation.exposure();
            if (exposure != null && exposure.isKnown()) {
                journal.put("exposureAfter", Math.round(exposure.exposurePct() * 1e6) / 1e6);
            }
        }
        return new Decision(action, reason, amount, quantity, journal);
    }

    /** Vente totale au switch : toute la position tradable, sans modulation (ni puissance, ni biais, ni bande). */
    private static Decision fullExit(String assetSymbol, LiveDemand demand, double tradable, LiveModulation modulation) {
        if (tradable <= EPSILON) {
            return new Decision(RainbowLiveAction.NONE, LiveBlockReason.NONE, null, null, null);
        }
        double amount = tradable * demand.close();
        applyToExposure(modulation, RainbowLiveAction.SELL, assetSymbol, amount);
        log.debug("Bench Rainbow live : switch Bull -> Bear, vente totale de {} ({})", assetSymbol, tradable);
        return new Decision(RainbowLiveAction.SELL, LiveBlockReason.NONE, amount, tradable,
                switchJournal("FULL_EXIT", RainbowLiveAction.SELL, amount, tradable));
    }

    /** Rachat au switch : % du cash restant, sans puissance ni biais, plafonné par l'exposition max de l'utilisateur. */
    private static Decision rebuy(String assetSymbol, LiveDemand demand, CashLedger ledger, LiveModulation modulation) {
        double cash = ledger.remaining();
        if (demand.buyCashPct() <= 0) {
            log.debug("Bench Rainbow live : rachat au switch de {} ramené à 0 % par le score Trend", assetSymbol);
            return rebuyDecision(demand, cash, RainbowLiveAction.NONE, LiveBlockReason.NONE, 0.0, null, null);
        }
        double wanted = cash * Math.min(demand.buyCashPct(), 100.0) / 100.0;
        if (wanted <= EPSILON) {
            return rebuyDecision(demand, cash, RainbowLiveAction.BLOCKED, LiveBlockReason.INSUFFICIENT_CASH, wanted, null, null);
        }
        double amount = modulation == null ? wanted : modulation.capBuyToBand(wanted);
        if (amount <= EPSILON) {
            log.debug("Bench Rainbow live : rachat au switch de {} ramené à 0 par la bande d'exposition", assetSymbol);
            LiveBlockReason why = modulation.exposure() != null && modulation.exposure().isBuyBlocked()
                    ? LiveBlockReason.EXPOSURE_UNKNOWN : LiveBlockReason.BAND_LIMIT;
            return rebuyDecision(demand, cash, RainbowLiveAction.NONE, why, wanted, null, null);
        }
        amount = modulation == null ? amount : modulation.capBuyToAsset(assetSymbol, amount);
        if (amount <= EPSILON) {
            return rebuyDecision(demand, cash, RainbowLiveAction.NONE, LiveBlockReason.ASSET_CAP, wanted, null, null);
        }
        double quantity = amount / demand.close();
        if (!ledger.tryReserve(amount)) {
            return rebuyDecision(demand, cash, RainbowLiveAction.BLOCKED, LiveBlockReason.INSUFFICIENT_CASH, wanted, amount, quantity);
        }
        applyToExposure(modulation, RainbowLiveAction.BUY, assetSymbol, amount);
        log.debug("Bench Rainbow live : switch Bear -> Bull, rachat de {} : {} % du cash = {} USD", assetSymbol,
                demand.buyCashPct(), amount);
        return rebuyDecision(demand, cash, RainbowLiveAction.BUY, LiveBlockReason.NONE, wanted, amount, quantity);
    }

    private static Decision rebuyDecision(LiveDemand demand, double cash, RainbowLiveAction action, LiveBlockReason reason,
                                          double wanted, Double amount, Double quantity) {
        Map<String, Object> journal = switchJournal("REBUY", action, amount, quantity);
        RebuyPlan plan = demand.rebuy();
        if (plan != null) {
            Map<String, Object> rebuy = new java.util.LinkedHashMap<>();
            rebuy.put("mode", plan.modulated() ? "TREND_SCORE" : "FIXED");
            rebuy.put("basePct", plan.basePct());
            rebuy.put("variationPct", plan.variationPct());
            rebuy.put("score", plan.score());
            rebuy.put("scoreFallback", plan.scoreFallback());
            rebuy.put("demandedPct", plan.demandedPct());
            rebuy.put("cashUsd", cash);
            rebuy.put("wantedUsd", wanted);
            rebuy.put("blockReason", reason.name());
            rebuy.put("capped", amount != null && amount < wanted - EPSILON);
            journal.put("rebuy", rebuy);
        }
        return new Decision(action, reason, amount, quantity, journal);
    }

    private static Map<String, Object> switchJournal(String kind, RainbowLiveAction action, Double amount, Double quantity) {
        Map<String, Object> journal = new java.util.LinkedHashMap<>();
        journal.put("switch", kind);
        journal.put("action", action.name());
        journal.put("finalAmountUsd", amount);
        journal.put("finalQuantity", quantity);
        return journal;
    }

    /** Met à jour l'exposition du wallet pour le lien suivant (action acceptée uniquement). */
    private static void applyToExposure(LiveModulation modulation, RainbowLiveAction type, String asset, double amountUsd) {
        ExposureLedger exposure = modulation == null ? null : modulation.exposure();
        if (exposure == null) {
            return;
        }
        if (type == RainbowLiveAction.BUY) {
            exposure.applyBuy(asset, amountUsd);
        } else {
            exposure.applySell(asset, amountUsd);
        }
    }
}
