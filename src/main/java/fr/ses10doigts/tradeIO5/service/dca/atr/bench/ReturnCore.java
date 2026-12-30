package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import fr.ses10doigts.tradeIO5.service.modulation.ModulationDefaults;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cœur PUR du retour dans la bande d'exposition, partagé live / simulation (sans I/O, sans JPA, comme {@link SizingCore}) :
 * rythme quotidien, cible par prix limite avec cliquet, annulation, répartition au prorata, arbitrage avec le signal Rainbow.
 * Décisions : {@code docs/decisions/modulation-exposition-puissance.md}.
 * <p>
 * Écart en USD à la borne (cible = la borne elle-même) : vente {@code P − max·V}, achat {@code min·V − P} ({@code P} = valeur des
 * actifs, {@code V} = valeur totale, comme {@link ExposureLedger}). Ordre du jour =
 * {@code min(plafond restant, écart, max(écart / 2, marge USD))}, écart recalculé chaque jour sur l'exposition RÉELLE (rien n'est
 * consommé à l'avance). Mode prix limite X : l'écart est celui aux cibles de quantité du jour (interpolation vers X avec cliquet, par
 * actif), borné en plus par l'écart réel à la borne pour ne jamais dépasser la bande. L'ordre du wallet est ensuite réparti sur ses
 * liens au prorata de la valeur tradable ({@link #prorate}).
 */
public final class ReturnCore {

    private static final double EPSILON = 1e-9;

    private ReturnCore() {
    }

    /**
     * Jambe d'une demande en mode prix limite : un actif du wallet. {@code startPrice} = P0, {@code limitPrice} = X, {@code startQty} =
     * quantité de départ, {@code goalQty} = quantité qui ramène l'exposition à la borne quand les prix valent X ({@link #limitLegs}).
     */
    public record Leg(String asset, double startPrice, double limitPrice, double startQty, double goalQty) {
    }

    /**
     * Demande de retour (immuable) du wallet : {@code bandMin}/{@code bandMax} en %, jambes par actif (vides en mode immédiat).
     * Vente : X ≤ P0 ; achat : X ≥ P0 ; X = P0 ⇒ régulation immédiate.
     */
    public record Request(ReturnDirection direction, ReturnMode mode, double bandMin, double bandMax, List<Leg> legs) {

        public Request {
            if (direction == null || mode == null || bandMin < 0 || bandMax < bandMin || legs == null) {
                throw new IllegalArgumentException("demande de retour invalide");
            }
            if (mode == ReturnMode.LIMIT_PRICE && legs.isEmpty()) {
                throw new IllegalArgumentException("prix limite : au moins un actif");
            }
            for (Leg leg : legs) {
                boolean wrongSide = direction == ReturnDirection.SELL ? leg.limitPrice() > leg.startPrice()
                        : leg.limitPrice() < leg.startPrice();
                if (!(leg.startPrice() > 0) || !(leg.limitPrice() > 0) || wrongSide) {
                    throw new IllegalArgumentException("prix limite invalide (vente : X ≤ P0, achat : X ≥ P0)");
                }
            }
            legs = List.copyOf(legs);
        }

        /** Demande immédiate (aucun prix ni quantité de référence). */
        public static Request immediate(ReturnDirection direction, double bandMin, double bandMax) {
            return new Request(direction, ReturnMode.IMMEDIATE, bandMin, bandMax, List.of());
        }

        /** Demande à prix limite sur une seule jambe. */
        public static Request limit(ReturnDirection direction, double bandMin, double bandMax, Leg leg) {
            return new Request(direction, ReturnMode.LIMIT_PRICE, bandMin, bandMax, List.of(leg));
        }
    }

    /** Cours et quantité détenue d'un actif du wallet pour le jour. */
    public record Quote(double price, double heldQty) {
    }

    /** Marché du jour : valeur des actifs {@code P}, valeur totale {@code V} du wallet et cotation de chaque actif concerné. */
    public record Market(double assetsValue, double totalValue, Map<String, Quote> quotes) {
    }

    /**
     * Résultat du jour : {@code status} {@code DONE} si l'exposition est dans la bande (aucun ordre) ; {@code progress} et {@code fMax}
     * (cliquet à persister) par actif, {@code targetQty} = cible de quantité par actif (mode prix limite) ; {@code gapUsd} = écart
     * retenu ; {@code marginUsd} ; {@code orderUsd} = ordre du jour du wallet ; {@code capped} = plafond du jour appliqué.
     */
    public record Day(ReturnStatus status, Map<String, Double> progress, Map<String, Double> fMax, Map<String, Double> targetQty,
                      double gapUsd, double marginUsd, double orderUsd, boolean capped) {
    }

    /** Part d'un lien dans l'ordre de retour du jour : sens, montant USD et données de journal du wallet (écart, avancement, plafond). */
    public record LinkOrder(ReturnDirection direction, double usd, Map<String, Object> info) {
    }

    /**
     * Action retenue pour un lien : {@code fromReturn} = ordre d'origine {@code RETURN} ; {@code signalOpposite} = le signal voulait
     * l'inverse (journal ; la notification est hors lot).
     */
    public record Resolution(boolean fromReturn, RainbowLiveAction action, double amountUsd, boolean signalOpposite) {
    }

    /**
     * Jambes d'une demande à prix limite exprimé en % de mouvement (X = P0·(1 ∓ pct/100), vente / achat). Valeur du wallet quand
     * chaque actif vaut son X : {@code V(X) = cash0 + autres + Σ q·X} ({@code autres} = actifs sans jambe) ; valeur cible des actifs
     * {@code borne·V(X)} répartie entre jambes au prorata de leur valeur de départ (parts égales si toutes nulles) :
     * {@code goalQty = (borne·V(X) − autres)·part / X}. Un seul actif sans autre actif : {@code borne·(cash0 + q·X)/X}.
     *
     * @param bandPct  borne visée (max pour une vente, min pour un achat), en %
     * @param holdings actif → {cours de départ, quantité de départ}
     */
    public static List<Leg> limitLegs(ReturnDirection direction, double bandPct, double limitPct, Map<String, double[]> holdings,
                                      double cash0, double otherAssetsValue) {
        double sign = direction == ReturnDirection.SELL ? -1.0 : 1.0;
        double factor = 1.0 + sign * limitPct / ModulationDefaults.PERCENT;
        double valueAtLimit = cash0 + otherAssetsValue;
        double startValue = 0.0;
        for (double[] h : holdings.values()) {
            valueAtLimit += h[1] * h[0] * factor;
            startValue += h[1] * h[0];
        }
        double targetAssets = bandPct / ModulationDefaults.PERCENT * valueAtLimit - otherAssetsValue;
        List<Leg> legs = new ArrayList<>();
        for (Map.Entry<String, double[]> holding : holdings.entrySet()) {
            double price = holding.getValue()[0];
            double qty = holding.getValue()[1];
            double share = startValue <= EPSILON ? 1.0 / holdings.size() : qty * price / startValue;
            double limit = price * factor;
            legs.add(new Leg(holding.getKey(), price, limit, qty, Math.max(0.0, targetAssets * share / limit)));
        }
        return legs;
    }

    /** Écart en USD à la borne : vente {@code P − max·V}, achat {@code min·V − P} (plancher 0). */
    public static double bandGapUsd(ReturnDirection direction, double bandMin, double bandMax, double assetsValue, double totalValue) {
        double gap = direction == ReturnDirection.SELL
                ? assetsValue - bandMax / ModulationDefaults.PERCENT * totalValue
                : bandMin / ModulationDefaults.PERCENT * totalValue - assetsValue;
        return Math.max(0.0, gap);
    }

    /** Marge en USD : {@code marge% × (max − min) / 100 × V} (bande et marge en %). */
    public static double marginUsd(double marginPct, double bandMin, double bandMax, double totalValue) {
        return marginPct / ModulationDefaults.PERCENT * (bandMax - bandMin) / ModulationDefaults.PERCENT * totalValue;
    }

    /** Avancement {@code f ∈ [0, 1]} d'une jambe vers X (1 si X = P0) : vente {@code (P0 − P)/(P0 − X)}, achat {@code (P − P0)/(X − P0)}. */
    public static double progress(ReturnDirection direction, Leg leg, double price) {
        if (Math.abs(leg.startPrice() - leg.limitPrice()) <= EPSILON) {
            return ModulationDefaults.RETURN_FULL_PROGRESS;
        }
        double raw = direction == ReturnDirection.SELL
                ? (leg.startPrice() - price) / (leg.startPrice() - leg.limitPrice())
                : (price - leg.startPrice()) / (leg.limitPrice() - leg.startPrice());
        return Math.clamp(raw, 0.0, ModulationDefaults.RETURN_FULL_PROGRESS);
    }

    /** Vrai si la bande a changé : l'ancienne demande est annulée (une nouvelle peut être proposée). */
    public static boolean bandChanged(Request request, double bandMin, double bandMax) {
        return Math.abs(request.bandMin() - bandMin) > EPSILON || Math.abs(request.bandMax() - bandMax) > EPSILON;
    }

    /**
     * Calcul du jour sur l'exposition réelle. Exposition dans la bande (écart nul) ⇒ {@code DONE}, ordre nul. Sinon ordre
     * {@code min(plafond, écart, max(écart / 2, marge))}. Mode prix limite : écart = somme des écarts de quantité à la cible de chaque
     * actif (cible interpolée avec cliquet), borné par l'écart réel à la borne.
     *
     * @param previousFMax cliquet de la veille par actif (absent ⇒ 0)
     * @param marginPct    marge de régulation de l'utilisateur, en % de la largeur de bande
     * @param dayCapUsd    plafond de retour restant du jour (USD, ≥ 0)
     */
    public static Day compute(Request request, Map<String, Double> previousFMax, Market market, double marginPct, double dayCapUsd) {
        double bandGap = bandGapUsd(request.direction(), request.bandMin(), request.bandMax(), market.assetsValue(),
                market.totalValue());
        Map<String, Double> progress = new LinkedHashMap<>();
        Map<String, Double> fMax = new LinkedHashMap<>(previousFMax);
        Map<String, Double> targets = new LinkedHashMap<>();
        double qtyGapUsd = 0.0;
        for (Leg leg : request.legs()) {
            Quote quote = market.quotes().get(leg.asset());
            if (quote == null) {
                continue;
            }
            double f = progress(request.direction(), leg, quote.price());
            double kept = Math.max(fMax.getOrDefault(leg.asset(), 0.0), f);
            progress.put(leg.asset(), f);
            fMax.put(leg.asset(), kept);
            double target = leg.startQty() - kept * (leg.startQty() - leg.goalQty());
            targets.put(leg.asset(), target);
            double qtyGap = request.direction() == ReturnDirection.SELL ? quote.heldQty() - target : target - quote.heldQty();
            qtyGapUsd += Math.max(0.0, qtyGap) * quote.price();
        }
        if (bandGap <= EPSILON) {
            return new Day(ReturnStatus.DONE, progress, fMax, targets, 0.0, 0.0, 0.0, false);
        }
        double gap = request.mode() == ReturnMode.LIMIT_PRICE ? Math.min(bandGap, qtyGapUsd) : bandGap;
        double margin = marginUsd(marginPct, request.bandMin(), request.bandMax(), market.totalValue());
        double wanted = Math.min(gap, Math.max(gap * ModulationDefaults.RETURN_GAP_FRACTION, margin));
        double cap = Math.max(0.0, dayCapUsd);
        return new Day(ReturnStatus.ACTIVE, progress, fMax, targets, gap, margin, Math.min(cap, wanted), cap < wanted - EPSILON);
    }

    /**
     * Répartition d'un ordre de wallet entre ses liens AU PRORATA de leur valeur tradable ({@code weights} : lien → valeur tradable en
     * USD, dans l'ordre de service) ; l'ordre de service est celui de l'itération. {@code capToWeight} (vente) : la part d'un lien ne
     * dépasse pas sa valeur tradable (le reliquat est repris par le recalcul du lendemain). Somme des poids nulle : vente ⇒ tout à 0 ;
     * achat (aucune position encore) ⇒ parts égales.
     */
    public static <K> Map<K, Double> prorate(double totalUsd, Map<K, Double> weights, boolean capToWeight) {
        double sum = weights.values().stream().mapToDouble(w -> Math.max(0.0, w)).sum();
        Map<K, Double> shares = new LinkedHashMap<>();
        for (Map.Entry<K, Double> weight : weights.entrySet()) {
            double w = Math.max(0.0, weight.getValue());
            double share = sum > EPSILON ? totalUsd * w / sum : (capToWeight ? 0.0 : totalUsd / weights.size());
            shares.put(weight.getKey(), capToWeight ? Math.min(share, w) : share);
        }
        return shares;
    }

    /**
     * Répartition d'un ordre de wallet sur les SEULS liens éligibles (point unique live / rejeu / aperçu) : un lien dont la valeur
     * tradable est sous {@code minLinkValueUsd} est exclu du prorata ({@code excluded} : lien → valeur tradable) ; chaque part est
     * plafonnée à {@code orderCapUsd}. Seuil ≤ 0 ou tous les liens éligibles ⇒ résultat identique à {@link #prorate} seul.
     * {@code noEligible} : des liens existent mais aucun n'est éligible (la demande est alors annulée, aucun ordre).
     */
    public record Split<K>(Map<K, Double> shares, Map<K, Double> excluded, boolean noEligible) {
    }

    public static <K> Split<K> split(double totalUsd, Map<K, Double> weights, boolean capToWeight, double minLinkValueUsd,
                                     double orderCapUsd) {
        Map<K, Double> eligible = new LinkedHashMap<>();
        Map<K, Double> excluded = new LinkedHashMap<>();
        weights.forEach((link, weight) -> (minLinkValueUsd > 0.0 && weight < minLinkValueUsd ? excluded : eligible).put(link, weight));
        boolean noEligible = !weights.isEmpty() && eligible.isEmpty();
        Map<K, Double> shares = new LinkedHashMap<>();
        prorate(totalUsd, eligible, capToWeight).forEach((link, share) -> shares.put(link, Math.min(share, orderCapUsd)));
        return new Split<>(shares, excluded, noEligible);
    }

    /**
     * Achat : borne chaque part au cash restant du wallet du lien (aucun transfert entre wallets), dans l'ordre de service.
     *
     * @param walletOfLink lien → wallet
     * @param cashByWallet cash disponible par wallet
     */
    public static <K> Map<K, Double> capToCash(Map<K, Double> shares, Map<K, Long> walletOfLink, Map<Long, Double> cashByWallet) {
        Map<Long, Double> left = new LinkedHashMap<>(cashByWallet);
        Map<K, Double> capped = new LinkedHashMap<>();
        shares.forEach((link, share) -> {
            Long wallet = walletOfLink.get(link);
            double cash = Math.max(0.0, left.getOrDefault(wallet, 0.0));
            double usd = Math.min(share, cash);
            left.put(wallet, cash - usd);
            capped.put(link, usd);
        });
        return capped;
    }

    /**
     * Arbitrage avec le signal Rainbow du jour (lien, en USD) : sens opposé ⇒ le retour l'emporte et {@code signalOpposite} est vrai
     * (donnée du journal) ; même sens ⇒ le plus grand des deux, sans cumul ; pas de signal ⇒ le retour. Retour nul ⇒ le signal.
     *
     * @param signalAction {@code BUY}, {@code SELL} ou autre (aucun signal)
     */
    public static Resolution resolve(ReturnDirection direction, double returnUsd, RainbowLiveAction signalAction, double signalUsd) {
        RainbowLiveAction returnAction = direction == ReturnDirection.SELL ? RainbowLiveAction.SELL : RainbowLiveAction.BUY;
        boolean hasSignal = (signalAction == RainbowLiveAction.BUY || signalAction == RainbowLiveAction.SELL) && signalUsd > EPSILON;
        if (returnUsd <= EPSILON) {
            return new Resolution(false, hasSignal ? signalAction : RainbowLiveAction.NONE, hasSignal ? signalUsd : 0.0, false);
        }
        if (!hasSignal) {
            return new Resolution(true, returnAction, returnUsd, false);
        }
        if (signalAction != returnAction) {
            return new Resolution(true, returnAction, returnUsd, true);
        }
        return returnUsd >= signalUsd ? new Resolution(true, returnAction, returnUsd, false)
                : new Resolution(false, signalAction, signalUsd, false);
    }
}
