package fr.ses10doigts.tradeIO5.service.expert.simulation;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnDirection;
import fr.ses10doigts.tradeIO5.model.enumerate.MacroMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import fr.ses10doigts.tradeIO5.model.entity.modulation.RainbowModulationControl;
import fr.ses10doigts.tradeIO5.service.dca.atr.AthCap;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrPresets;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService.ModulationSettings;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.CashLedger;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ExposureLedger;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveModulation;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.LiveSlot;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.PortfolioReading;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ReturnCore;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.SizingCore;
import fr.ses10doigts.tradeIO5.service.expert.simulation.policy.DayState;
import fr.ses10doigts.tradeIO5.service.expert.simulation.policy.ModulationPolicy;
import fr.ses10doigts.tradeIO5.service.modulation.ModulationDefaults;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Rejeu complet MULTI-LIENS d'UN wallet, sans I/O : N liens (actifs) partagent le même cash USDC et l'exposition globale
 * ({@link OutsideWallets} = autres wallets), comme la
 * passe quotidienne live ({@code RainbowLiveExecutionService#runLinks}). Par jour : signal de chaque lien ({@link LinkSignalReplay}),
 * puis liens servis dans l'ordre {@link LiveSlot#SERVICE_ORDER} : achat accepté ⇒ cash réservé (tout-ou-rien), les ventes ne
 * créditent PAS le cash le jour même, chaque action acceptée met à jour l'exposition ({@code P}) du lien suivant ({@code V} constant).
 * Le wallet n'est mis à jour qu'une fois tous les liens du jour décidés. Exposition valorisée aux cours des demandes du jour ; un actif
 * détenu sans prix ce jour-là ⇒ exposition inconnue (règle de {@link ExposureLedger#of}). Mono-lien = cas particulier
 * ({@link FullReplayEngine} délègue ici). Avec {@link Costs} : frais / spread / slippage, minimum d'ordre du lien et carry via {@link OrderReplay} (même calcul de route
 * que le plan d'ordres) ; sans : comportement des lots 1-2 (ni frais, ni minimum, ni carry).
 * <p>
 * Politique de modulation facultative ({@link ModulationPolicy}) : par jour, elle reçoit l'état du wallet ({@link DayState}, rien
 * de postérieur au jour) et les réglages de base, et renvoie les réglages du jour, bornés par les limites admin
 * ({@link UserTradingSettingsService#clamp}). Sans politique, comportement strictement inchangé.
 * <p>
 * Demande de retour dans la bande facultative ({@link ReturnReplay}) : le même {@link ReturnCore} que le live calcule chaque jour
 * l'ordre du wallet, réparti sur les liens au prorata de leur valeur tradable puis arbitré avec le signal par {@link SizingCore}.
 * Sans demande ({@code null}), comportement strictement inchangé.
 */
public final class MultiLinkReplayEngine {

    private static final double EPSILON = 1e-9;

    private MultiLinkReplayEngine() {
    }

    /** Un lien du wallet : identité de service (priorité, actif, bag), signal et position initiale de son actif. */
    public record Link(LiveSlot slot, LinkSignalReplay.Config signal, double qty0) {
    }

    /**
     * Wallet imposé en début de jour (snapshots live) : cash, quantité par actif et cash déjà réservé par les liens servis avant
     * chaque lien ({@code bindingId -> reserved}). Isole la parité de la DÉCISION du jour sans cascade d'un écart antérieur.
     */
    public record Pin(double cash, Map<String, Double> qty, Map<Long, Double> reservedBefore) {
    }

    /**
     * @param links        liens du wallet (ordre quelconque : le service suit {@link LiveSlot#SERVICE_ORDER})
     * @param cash0        cash USDC de départ du wallet
     * @param settings     réglages de modulation par défaut ; {@code settingsByDay} (journal live) les remplace jour par jour
     * @param pinned       wallet imposé par jour (parité « recalé ») ; vide ⇒ wallet simulé en continu
     * @param frozenQty    actifs détenus SANS lien : valorisés (exposition) mais jamais traités
     * @param frozenCloses cours par actif gelé et par jour ; jour sans cours ⇒ exposition inconnue (comme le live)
     * @param policy       politique de modulation dans le temps ; {@code null} ⇒ réglages du jour inchangés
     * @param athCap       plafond de mise ATH, global à l'utilisateur : transmis à tous les liens ; {@code null} ⇒ aucun (live)
     */
    public record Input(List<Link> links, double cash0, ModulationSettings settings, RainbowModulationControl limits,
                        Map<LocalDate, ModulationSettings> settingsByDay, Map<LocalDate, Pin> pinned,
                        Map<String, Double> frozenQty, Map<String, Map<LocalDate, Double>> frozenCloses, Costs costs,
                        ModulationPolicy policy, AthCap athCap, SwitchCut cut, ReturnReplay returnReplay,
                        Map<LocalDate, Double> macroScores, OutsideWallets outside) {

        public Input {
            macroScores = macroScores == null ? Map.of() : macroScores;
            outside = outside == null ? OutsideWallets.NONE : outside;
        }

        /** Sans score macro. */
        public Input(List<Link> links, double cash0, ModulationSettings settings, RainbowModulationControl limits,
                     Map<LocalDate, ModulationSettings> settingsByDay, Map<LocalDate, Pin> pinned,
                     Map<String, Double> frozenQty, Map<String, Map<LocalDate, Double>> frozenCloses, Costs costs,
                     ModulationPolicy policy, AthCap athCap, SwitchCut cut, ReturnReplay returnReplay) {
            this(links, cash0, settings, limits, settingsByDay, pinned, frozenQty, frozenCloses, costs, policy, athCap, cut,
                    returnReplay, Map.of(), OutsideWallets.NONE);
        }

        /** Même demande avec le score macro jour par jour (jour absent = aucun effet). */
        public Input withMacroScores(Map<LocalDate, Double> scores) {
            return new Input(links, cash0, settings, limits, settingsByDay, pinned, frozenQty, frozenCloses, costs, policy,
                    athCap, cut, returnReplay, scores, outside);
        }

        /** Même demande avec la part des autres wallets dans l'exposition globale. */
        public Input withOutside(OutsideWallets others) {
            return new Input(links, cash0, settings, limits, settingsByDay, pinned, frozenQty, frozenCloses, costs, policy,
                    athCap, cut, returnReplay, macroScores, others);
        }

        /** Sans demande de retour dans la bande. */
        public Input(List<Link> links, double cash0, ModulationSettings settings, RainbowModulationControl limits,
                     Map<LocalDate, ModulationSettings> settingsByDay, Map<LocalDate, Pin> pinned,
                     Map<String, Double> frozenQty, Map<String, Map<LocalDate, Double>> frozenCloses, Costs costs,
                     ModulationPolicy policy, AthCap athCap, SwitchCut cut) {
            this(links, cash0, settings, limits, settingsByDay, pinned, frozenQty, frozenCloses, costs, policy, athCap, cut, null);
        }

        /** Sans coupure au switch. */
        public Input(List<Link> links, double cash0, ModulationSettings settings, RainbowModulationControl limits,
                     Map<LocalDate, ModulationSettings> settingsByDay, Map<LocalDate, Pin> pinned,
                     Map<String, Double> frozenQty, Map<String, Map<LocalDate, Double>> frozenCloses, Costs costs,
                     ModulationPolicy policy, AthCap athCap) {
            this(links, cash0, settings, limits, settingsByDay, pinned, frozenQty, frozenCloses, costs, policy, athCap, null);
        }

        /** Sans plafond ATH. */
        public Input(List<Link> links, double cash0, ModulationSettings settings, RainbowModulationControl limits,
                     Map<LocalDate, ModulationSettings> settingsByDay, Map<LocalDate, Pin> pinned,
                     Map<String, Double> frozenQty, Map<String, Map<LocalDate, Double>> frozenCloses, Costs costs,
                     ModulationPolicy policy) {
            this(links, cash0, settings, limits, settingsByDay, pinned, frozenQty, frozenCloses, costs, policy, null, null);
        }

        /** Sans politique. */
        public Input(List<Link> links, double cash0, ModulationSettings settings, RainbowModulationControl limits,
                     Map<LocalDate, ModulationSettings> settingsByDay, Map<LocalDate, Pin> pinned,
                     Map<String, Double> frozenQty, Map<String, Map<LocalDate, Double>> frozenCloses, Costs costs) {
            this(links, cash0, settings, limits, settingsByDay, pinned, frozenQty, frozenCloses, costs, null);
        }

        /** Sans coûts (lots 1-2). */
        public Input(List<Link> links, double cash0, ModulationSettings settings, RainbowModulationControl limits,
                     Map<LocalDate, ModulationSettings> settingsByDay, Map<LocalDate, Pin> pinned,
                     Map<String, Double> frozenQty, Map<String, Map<LocalDate, Double>> frozenCloses) {
            this(links, cash0, settings, limits, settingsByDay, pinned, frozenQty, frozenCloses, null);
        }
    }

    /**
     * Demande de retour dans la bande (simulation) : à partir de {@code startDay}, ramener l'exposition dans {@code [bandMin, bandMax]}
     * (en %) en {@code direction} ; {@code limitPct} = prix limite X en % de mouvement par actif (vente : −, achat : +), 0 = régulation
     * immédiate (le mode {@code IMMEDIATE} ignore {@code limitPct}). Plafonds de retour dédiés : {@code dayCapUsd} par jour (wallet),
     * {@code orderCapUsd} par ordre de lien. Petits montants : un lien de valeur tradable sous {@code minLinkValueUsd} est exclu du prorata
     * ({@link ReturnCore#split}, comme le live) ; aucun lien éligible ⇒ annulée. Annulée aussi si la bande de l'utilisateur change,
     * terminée quand l'exposition est dans la bande.
     */
    public record ReturnReplay(ReturnDirection direction, ReturnMode mode, LocalDate startDay, double limitPct, double bandMin,
                               double bandMax, double dayCapUsd, double orderCapUsd, double minLinkValueUsd) {

        public ReturnReplay {
            if (direction == null || mode == null || startDay == null || limitPct < 0 || bandMin < 0 || bandMax < bandMin
                    || bandMax > ModulationDefaults.EXPOSURE_CEILING_PCT || dayCapUsd < 0 || orderCapUsd < 0 || minLinkValueUsd < 0) {
                throw new IllegalArgumentException("demande de retour invalide");
            }
        }
    }

    /** Coûts : calcul d'ordre, achat minimum et route imposée par lien ({@code bindingId}). */
    public record Costs(OrderReplay orders, Map<Long, Double> minBuyUsd, Map<Long, String> preferredRoute) {
    }

    /**
     * Ordre réellement passé par un lien un jour donné (avec coûts) : {@code outcome} du plan ({@code OK}, {@code BELOW_MIN} ou
     * blocage), mise effective (jour + carry), carry entrant / sortant, route, coût % et USDC, niveau Fee Test, cash et quantité
     * réellement échangés, frais cumulés sur la période.
     */
    public record CostDay(Long bindingId, String asset, LocalDate day, String outcome, double effectiveAmount, double carryIn,
                          double carryOut, String route, double costPct, double costUsdc, String feeTestLevel, double cashDelta,
                          double qtyDelta, double cumulativeCostUsdc) {
    }

    /**
     * Décision d'un lien un jour donné. {@code cashBefore}/{@code qtyBefore} = wallet en début de jour (comparable au snapshot live) ;
     * {@code cashReservedBefore} = cash réservé par les liens servis avant ; {@code cashAfter}/{@code qtyAfter}/{@code totalValue} =
     * wallet en fin de journée (tous liens appliqués).
     */
    public record LinkDay(Long bindingId, String asset, LocalDate day, int index, double price, double dayClose, String setName,
                          String regime, double cashBefore, double qtyBefore, double cashReservedBefore, double tradableQty,
                          double virtualPosition, RainbowLiveAction action, LiveBlockReason blockReason, Double amountUsdc,
                          Double quantity, RainbowLiveAction wantedAction, double wantedAmountUsdc, double cashAfter,
                          double qtyAfter, double assetsValue, double totalValue, Map<String, Object> modulation) {
    }

    /** Wallet en fin de journée : cash, quantités et valeurs par actif, total, et DCA fixe de référence (mêmes bases, cash commun). */
    public record WalletDay(LocalDate day, double cash, Map<String, Double> qty, Map<String, Double> value, double assetsValue,
                            double totalValue, double fixedCash, Map<String, Double> fixedQty, double fixedValue) {
    }

    /**
     * Échange réellement effectué par un lien un jour donné (net de frais), pour la stratégie ({@code qtyDelta}/{@code cashDelta}/
     * {@code costUsdc}) et pour le DCA fixe de référence ({@code fixed*}) ; {@code zone} = zone Rainbow du jour (-1 : bornes non
     * calculables), {@code regime} = null pour une barre inactive. Sert à la timeline des épisodes ({@link EpisodeTimeline}).
     */
    public record TradeDay(Long bindingId, String asset, LocalDate day, int zone, String regime, double price, double qtyDelta,
                           double cashDelta, double costUsdc, double fixedQtyDelta, double fixedCashDelta, double fixedCostUsdc) {
    }

    /** Bornes, ATH, réserve moon et signal du jour d'un lien : alimente le graphique Rainbow de l'actif (aucun effet sur la décision). */
    public record SignalDay(Long bindingId, LocalDate day, LinkSignalReplay.Audit audit) {
    }

    /** Réglages réellement appliqués un jour donné par la politique (après bornes admin), avec l'exposition et le drawdown vus. */
    public record PolicyDay(LocalDate day, ModulationSettings applied, Double exposurePct, double drawdownPct) {
    }

    /**
     * Mises d'achat sur la plage : {@code maxStakeMultiple} = max des achats du signal / base AVANT modulation (après plafond ATH),
     * {@code maxFinalStakeMultiple} = max des achats réellement décidés / base APRÈS modulation, {@code cappedBuys} = achats du signal
     * réduits par le plafond ATH.
     */
    public record StakeStats(double maxStakeMultiple, double maxFinalStakeMultiple, long cappedBuys) {
    }

    /** {@code policyDays} : un élément par jour rejoué avec politique ; vide sans politique. */
    public record Result(List<LinkDay> linkDays, List<WalletDay> walletDays, double cash0, Map<String, Double> qty0,
                         double finalValue, double fixedFinalValue, List<CostDay> costDays, double totalCostUsdc,
                         double fixedTotalCostUsdc, List<TradeDay> trades, List<SignalDay> signals, List<PolicyDay> policyDays,
                         StakeStats stakeStats, List<CutEvent> cuts) {
    }

    /**
     * Coupure au switch (étape E1) : au passage du jeu Bull au jeu Bear d'un lien, vente de {@code sellFraction} (0..1) de la position de
     * l'actif (crédit le lendemain comme toute vente) ; au passage Bear → Bull, achat de {@code reentryPct} % du capital initial
     * ({@code cash0}), borné au cash disponible. Les achats Rainbow habituels continuent. {@code null} ⇒ aucune coupure.
     */
    public record SwitchCut(double sellFraction, double reentryPct) {
        public SwitchCut {
            if (sellFraction < 0 || sellFraction > 1 || reentryPct < 0) {
                throw new IllegalArgumentException("coupure invalide");
            }
        }
    }

    /** Ordre de coupure exécuté : {@code SELL} (switch Bull → Bear) ou {@code BUY} (ré-entrée Bear → Bull). */
    public record CutEvent(LocalDate day, String asset, String kind, double price, double qty, double cashDelta, double costUsdc) {
    }

    /** Régime courant d'un actif et nombre de jours consécutifs dans ce régime (compteur de {@link DayState}). */
    private record RegimeRun(String regime, int days) {
    }

    public static Result run(Input in) {
        List<Link> links = in.links().stream().sorted((a, b) -> LiveSlot.SERVICE_ORDER.compare(a.slot(), b.slot())).toList();
        Map<Long, LinkSignalReplay> replays = new HashMap<>();
        Map<Long, Map<LocalDate, Integer>> indexByDay = new HashMap<>();
        TreeSet<LocalDate> days = new TreeSet<>();
        Map<String, Double> qty = new LinkedHashMap<>();
        Map<String, Double> fixedQty = new LinkedHashMap<>();
        for (Link link : links) {
            Long id = link.slot().bindingId();
            LinkSignalReplay replay = new LinkSignalReplay(in.athCap() == null ? link.signal() : link.signal().withAthCap(in.athCap()));
            replays.put(id, replay);
            Map<LocalDate, Integer> byDay = new HashMap<>();
            for (int i = link.signal().startIdx(); i <= link.signal().endIdx(); i++) {
                LocalDate d = replay.dayAt(i);
                byDay.put(d, i);
                days.add(d);
            }
            indexByDay.put(id, byDay);
            qty.putIfAbsent(link.slot().assetSymbol(), link.qty0());
            fixedQty.putIfAbsent(link.slot().assetSymbol(), link.qty0());
        }
        Map<String, Double> qty0 = new LinkedHashMap<>(qty);
        double cash = in.cash0();
        double fixedCash = in.cash0();
        Map<String, Double> lastPrice = new HashMap<>();
        List<LinkDay> linkDays = new ArrayList<>();
        List<WalletDay> walletDays = new ArrayList<>();
        List<CostDay> costDays = new ArrayList<>();
        List<TradeDay> trades = new ArrayList<>();
        List<SignalDay> signals = new ArrayList<>();
        List<PolicyDay> policyDays = new ArrayList<>();
        Map<String, RegimeRun> regimeRuns = new HashMap<>();
        Map<Long, String> prevSet = new HashMap<>();
        List<CutEvent> cutEvents = new ArrayList<>();
        double peak = in.cash0();
        double lastAssets = 0.0;
        Map<Long, Double> carry = new HashMap<>();
        Map<Long, Double> lastBase = new HashMap<>();
        double totalCost = 0.0;
        double fixedCost = 0.0;
        Map<Long, Double> fixedCarry = new HashMap<>(); // mise DCA fixe reportée tant qu'elle est sous le minimum
        Costs costs = in.costs();
        double maxStake = 0.0;
        double maxFinalStake = 0.0;
        long cappedBuys = 0;
        ReturnReplay returnReplay = in.returnReplay();
        ReturnCore.Request returnRequest = null;
        ReturnStatus returnStatus = returnReplay == null ? null : ReturnStatus.ACTIVE;
        Map<String, Double> returnFMax = new HashMap<>();
        double[] returnBand = null; // bande de l'utilisateur au départ de la demande : tout changement ultérieur l'annule

        for (LocalDate day : days) {
            Pin pin = in.pinned().get(day);
            if (pin != null) {
                cash = pin.cash();
                qty.putAll(pin.qty());
            }
            Map<Long, LinkSignalReplay.Prepared> prepared = new LinkedHashMap<>();
            Map<String, Double> closes = new HashMap<>();
            for (Link link : links) {
                Long id = link.slot().bindingId();
                Integer idx = indexByDay.get(id).get(day);
                if (idx != null) {
                    LinkSignalReplay.Prepared p = replays.get(id).prepare(idx);
                    prepared.put(id, p);
                    closes.putIfAbsent(link.slot().assetSymbol(), p.price());
                }
            }
            double cutSold = 0.0; // produit des ventes de coupure : crédité en fin de journée, comme toute vente
            if (in.cut() != null) {
                for (Link link : links) {
                    Long id = link.slot().bindingId();
                    LinkSignalReplay.Prepared p = prepared.get(id);
                    if (p == null) {
                        continue;
                    }
                    String before = prevSet.put(id, p.setName());
                    String bear = link.signal().sets()[RainbowAtrPresets.BEAR].name();
                    String bull = link.signal().sets()[RainbowAtrPresets.BULL].name();
                    if (before == null || before.equals(p.setName())) {
                        continue;
                    }
                    String asset = link.slot().assetSymbol();
                    boolean toBear = before.equals(bull) && p.setName().equals(bear);
                    boolean toBull = before.equals(bear) && p.setName().equals(bull);
                    if (toBear) {
                        double q = qty.getOrDefault(asset, 0.0) * in.cut().sellFraction();
                        if (q <= EPSILON) {
                            continue;
                        }
                        if (costs == null) {
                            cutSold += q * p.price();
                            qty.merge(asset, -q, Double::sum);
                            cutEvents.add(new CutEvent(day, asset, "SELL", p.price(), q, q * p.price(), 0.0));
                            continue;
                        }
                        OrderReplay.Executed e = costs.orders().execute(new OrderReplay.Request(asset, RainbowLiveAction.SELL, 0.0, q, 0.0,
                                cash, null, costs.preferredRoute().get(id), closes));
                        if (e.executed()) {
                            cutSold += e.cashDelta();
                            qty.put(asset, Math.max(0.0, qty.getOrDefault(asset, 0.0) + e.qtyDelta()));
                            totalCost += e.costUsdc();
                            cutEvents.add(new CutEvent(day, asset, "SELL", p.price(), -e.qtyDelta(), e.cashDelta(), e.costUsdc()));
                        }
                    } else if (toBull) {
                        double amount = Math.min(cash, in.cut().reentryPct() / 100.0 * in.cash0());
                        if (amount <= EPSILON) {
                            continue;
                        }
                        if (costs == null) {
                            cash -= amount;
                            qty.merge(asset, amount / p.price(), Double::sum);
                            cutEvents.add(new CutEvent(day, asset, "BUY", p.price(), amount / p.price(), -amount, 0.0));
                            continue;
                        }
                        OrderReplay.Executed e = costs.orders().execute(new OrderReplay.Request(asset, RainbowLiveAction.BUY, amount, 0.0, 0.0,
                                cash, costs.minBuyUsd().get(id), costs.preferredRoute().get(id), closes));
                        if (e.executed()) {
                            cash += e.cashDelta();
                            qty.merge(asset, e.qtyDelta(), Double::sum);
                            totalCost += e.costUsdc();
                            cutEvents.add(new CutEvent(day, asset, "BUY", p.price(), e.qtyDelta(), e.cashDelta(), e.costUsdc()));
                        }
                    }
                }
            }
            Map<String, Double> positions = new HashMap<>(qty);
            in.frozenQty().forEach(positions::putIfAbsent);
            in.frozenCloses().forEach((asset, byDay) -> {
                Double c = byDay.get(day);
                if (c != null) {
                    closes.putIfAbsent(asset, c);
                }
            });
            ModulationSettings settings = in.settingsByDay().getOrDefault(day, in.settings());
            ModulationSettings userSettings = settings;
            if (in.policy() != null) {
                DayState state = dayState(day, cash, positions, closes, in.outside().at(day), peak, lastAssets, prepared, links, regimeRuns);
                settings = UserTradingSettingsService.clamp(in.policy().settingsFor(state, settings), in.limits());
                policyDays.add(new PolicyDay(day, settings, state.exposurePct(), state.drawdownPct()));
            }
            Double dayScore = settings.macro().ceilingMode() && settings.macro().mode().smoothed()
                    ? smoothedScore(in.macroScores(), day) : in.macroScores().get(day);
            boolean ceiling = settings.macro().ceilingMode() && dayScore != null;
            double ceilingMax = settings.exposureMax();
            if (ceiling) {
                ceilingMax = settings.macro().ceilingPct(settings.exposureMin(), settings.exposureMax(), dayScore,
                        ModulationDefaults.EXPOSURE_CEILING_PCT);
                settings = new ModulationSettings(settings.exposureMin(), ceilingMax, settings.power(), settings.bias(),
                        settings.regulationMarginPct(), settings.macro(), settings.assetCaps());
            }
            OutsideWallets.Outside outside = in.outside().at(day);
            double cashBefore = cash;
            Map<String, Double> qtyBefore = new HashMap<>(qty);

            Map<Long, ReturnCore.LinkOrder> returnOrders = Map.of();
            if (returnStatus == ReturnStatus.ACTIVE && !day.isBefore(returnReplay.startDay()) && !prepared.isEmpty()) {
                ExposureLedger start = globalExposure(cash, positions, closes, outside);
                if (returnBand != null && (Math.abs(returnBand[0] - userSettings.exposureMin()) > EPSILON
                        || Math.abs(returnBand[1] - userSettings.exposureMax()) > EPSILON)) {
                    returnStatus = ReturnStatus.CANCELLED; // changement de bande : ancienne demande annulée
                } else if (start.isKnown()) {
                    if (returnRequest == null) {
                        returnRequest = returnRequestOf(returnReplay, links, prepared, qty, positions, closes, cash, outside);
                        returnBand = new double[]{userSettings.exposureMin(), userSettings.exposureMax()};
                    }
                    ReturnOutcome outcome = returnOrdersOf(returnReplay, returnRequest, returnFMax, start, links, prepared, qty, closes,
                            LiveModulation.marginPct(userSettings, in.limits()), cash);
                    returnOrders = outcome.orders();
                    if (outcome.status() != ReturnStatus.ACTIVE) {
                        returnStatus = outcome.status();
                    }
                }
            }
            if (ceiling && settings.macro().mode().sellsSurplus() && returnOrders.isEmpty() && !prepared.isEmpty()) {
                returnOrders = ceilingSellOrders(ceilingMax, links, prepared, qty, globalExposure(cash, positions, closes, outside), closes);
            }
            CashLedger ledger = null;
            ExposureLedger exposure = null;
            Map<Long, SizingCore.Decision> decisions = new HashMap<>();
            Map<Long, double[]> audit = new HashMap<>(); // {reservedBefore, tradable}
            for (Link link : links) {
                Long id = link.slot().bindingId();
                LinkSignalReplay.Prepared p = prepared.get(id);
                if (p == null) {
                    continue;
                }
                if (ledger == null) {
                    ledger = new CashLedger(cash);
                    exposure = globalExposure(cash, positions, closes, outside);
                }
                if (pin != null) {
                    double wanted = pin.reservedBefore().getOrDefault(id, 0.0);
                    if (wanted > ledger.reserved()) {
                        ledger.forceReserve(wanted - ledger.reserved());
                    }
                }
                String asset = link.slot().assetSymbol();
                double tradable = qty.getOrDefault(asset, 0.0) * link.slot().bagPercent() / 100.0;
                double reservedBefore = ledger.reserved();
                decisions.put(id, SizingCore.decide(asset, p.demand(), tradable, ledger,
                        new LiveModulation(settings, in.limits(), exposure, in.macroScores().get(day), true),
                        returnOrders.get(id)));
                audit.put(id, new double[]{reservedBefore, tradable});
            }
            // wallet mis à jour une fois tous les liens du jour décidés
            Map<Long, double[]> tradeOf = new HashMap<>(); // {qtyDelta, cashDelta, cost, fQty, fCash, fCost}
            double cashLeft = cash; // cash utilisable par les achats du jour (les ventes ne créditent pas le jour même)
            double soldCash = 0.0;
            for (Link link : links) {
                SizingCore.Decision d = decisions.get(link.slot().bindingId());
                if (d == null) {
                    continue;
                }
                String asset = link.slot().assetSymbol();
                if (costs == null) {
                    double[] t = tradeOf.computeIfAbsent(link.slot().bindingId(), k -> new double[6]);
                    if (d.action() == RainbowLiveAction.BUY) {
                        cash -= d.amountUsdc();
                        qty.merge(asset, d.quantity(), Double::sum);
                        t[0] = d.quantity();
                        t[1] = -d.amountUsdc();
                    } else if (d.action() == RainbowLiveAction.SELL) {
                        double before = qty.getOrDefault(asset, 0.0);
                        cash += d.amountUsdc();
                        qty.put(asset, Math.max(0.0, before - d.quantity()));
                        t[0] = qty.get(asset) - before;
                        t[1] = d.amountUsdc();
                    }
                    continue;
                }
                Long id = link.slot().bindingId();
                LinkSignalReplay.Prepared p = prepared.get(id);
                double carryIn = carry.getOrDefault(id, 0.0);
                Double prevBase = lastBase.put(id, p.fixedBase());
                if (prevBase != null && Math.abs(prevBase - p.fixedBase()) > EPSILON) {
                    carryIn = 0.0; // base_amount du preset changé : carry remis à zéro (comme le live)
                }
                double storedCarry = carryIn;
                if (d.fromReturn()) {
                    carryIn = 0.0; // ordre de retour : recalculé chaque jour sur l'exposition réelle, aucun reliquat reporté
                }
                OrderReplay.Executed e = costs.orders().execute(new OrderReplay.Request(asset, d.action(),
                        d.amountUsdc() == null ? 0.0 : d.amountUsdc(), d.quantity() == null ? 0.0 : d.quantity(), carryIn,
                        cashLeft, costs.minBuyUsd().get(id), costs.preferredRoute().get(id), closes));
                if (d.action() == RainbowLiveAction.BUY || d.action() == RainbowLiveAction.SELL) {
                    carry.put(id, d.fromReturn() ? storedCarry : e.carryOut());
                } else {
                    carry.put(id, carryIn);
                }
                if (e.executed()) {
                    double[] t = tradeOf.computeIfAbsent(id, k -> new double[6]);
                    t[1] = e.cashDelta();
                    t[2] = e.costUsdc();
                    if (d.action() == RainbowLiveAction.BUY) {
                        t[0] = e.qtyDelta();
                        cash += e.cashDelta();
                        cashLeft += e.cashDelta();
                        qty.merge(asset, e.qtyDelta(), Double::sum);
                    } else {
                        double before = qty.getOrDefault(asset, 0.0);
                        soldCash += e.cashDelta();
                        qty.put(asset, Math.max(0.0, before + e.qtyDelta()));
                        t[0] = qty.get(asset) - before;
                    }
                    totalCost += e.costUsdc();
                }
                if (d.action() == RainbowLiveAction.BUY || d.action() == RainbowLiveAction.SELL) {
                    costDays.add(new CostDay(id, asset, day, e.outcome(), e.effectiveAmount(), carryIn, e.carryOut(), e.route(),
                            e.costPct(), e.executed() ? e.costUsdc() : 0.0,
                            e.feeTestLevel() == null ? null : e.feeTestLevel().name(), e.cashDelta(), e.qtyDelta(), totalCost));
                }
            }
            cash += soldCash + cutSold;
            // DCA fixe de référence : base de chaque lien sur ses barres actives, cash commun, tout-ou-rien, carry sous le minimum, même ordre de service
            for (Link link : links) {
                LinkSignalReplay.Prepared p = prepared.get(link.slot().bindingId());
                if (p != null && p.active() && fixedCash + EPSILON >= p.fixedBase()) {
                    double[] t = tradeOf.computeIfAbsent(link.slot().bindingId(), k -> new double[6]);
                    if (costs == null) {
                        fixedCash -= p.fixedBase();
                        fixedQty.merge(link.slot().assetSymbol(), p.fixedBase() / p.price(), Double::sum);
                        t[3] = p.fixedBase() / p.price();
                        t[4] = -p.fixedBase();
                    } else { // mêmes frais / minimum d'ordre que la stratégie, avec carry
                        OrderReplay.Executed fe = costs.orders().execute(new OrderReplay.Request(link.slot().assetSymbol(),
                                RainbowLiveAction.BUY, p.fixedBase(), 0.0,
                                fixedCarry.getOrDefault(link.slot().bindingId(), 0.0), fixedCash, null,
                                costs.preferredRoute().get(link.slot().bindingId()), closes));
                        fixedCarry.put(link.slot().bindingId(), fe.carryOut()); // 0 si exécuté
                        if (fe.executed()) {
                            fixedCash += fe.cashDelta();
                            fixedQty.merge(link.slot().assetSymbol(), fe.qtyDelta(), Double::sum);
                            fixedCost += fe.costUsdc();
                            t[3] = fe.qtyDelta();
                            t[4] = fe.cashDelta();
                            t[5] = fe.costUsdc();
                        }
                    }
                }
            }
            prepared.forEach((id, p) -> lastPrice.put(assetOf(links, id), p.price()));
            in.frozenCloses().forEach((asset, byDay) -> {
                Double c = byDay.get(day);
                if (c != null) {
                    lastPrice.put(asset, c);
                }
            });
            Map<String, Double> value = new LinkedHashMap<>();
            double assets = 0.0;
            for (Map.Entry<String, Double> e : qty.entrySet()) {
                double v = e.getValue() * lastPrice.getOrDefault(e.getKey(), 0.0);
                value.put(e.getKey(), v);
                assets += v;
            }
            double fixedAssets = 0.0;
            for (Map.Entry<String, Double> e : fixedQty.entrySet()) {
                fixedAssets += e.getValue() * lastPrice.getOrDefault(e.getKey(), 0.0);
            }
            double total = cash + assets;
            peak = Math.max(peak, total);
            lastAssets = assets;
            for (Link link : links) {
                Long id = link.slot().bindingId();
                LinkSignalReplay.Prepared p = prepared.get(id);
                if (p == null) {
                    continue;
                }
                SizingCore.Decision d = decisions.get(id);
                String asset = link.slot().assetSymbol();
                double[] a = audit.get(id);
                maxStake = Math.max(maxStake, p.stakeMultiple());
                cappedBuys += p.buyCapped() ? 1 : 0;
                if (d.action() == RainbowLiveAction.BUY && d.amountUsdc() != null && p.demand().baseAmount() > 0) {
                    maxFinalStake = Math.max(maxFinalStake, d.amountUsdc() / p.demand().baseAmount());
                }
                linkDays.add(new LinkDay(id, asset, day, p.index(), p.price(), p.dayClose(), p.setName(), p.regime(), cashBefore,
                        qtyBefore.getOrDefault(asset, 0.0), a[0], a[1], p.virtualPosition(), d.action(), d.blockReason(),
                        d.amountUsdc(), d.quantity(), p.wantedAction(), p.wantedAmountUsdc(), cash, qty.getOrDefault(asset, 0.0),
                        value.getOrDefault(asset, 0.0), total, d.journal()));
                double[] t = tradeOf.getOrDefault(id, new double[6]);
                signals.add(new SignalDay(id, day, p.audit()));
                trades.add(new TradeDay(id, asset, day, p.zone(), p.active() ? p.regime() : null, p.price(), t[0], t[1], t[2],
                        t[3], t[4], t[5]));
            }
            walletDays.add(new WalletDay(day, cash, new LinkedHashMap<>(qty), value, assets, total, fixedCash,
                    new LinkedHashMap<>(fixedQty), fixedCash + fixedAssets));
            for (Long id : prepared.keySet()) {
                replays.get(id).commit();
            }
        }
        double finalValue = walletDays.isEmpty() ? in.cash0() : walletDays.getLast().totalValue();
        double fixedFinal = walletDays.isEmpty() ? in.cash0() : walletDays.getLast().fixedValue();
        return new Result(linkDays, walletDays, in.cash0(), qty0, finalValue, fixedFinal, costDays, totalCost, fixedCost, trades, signals,
                policyDays, new StakeStats(maxStake, maxFinalStake, cappedBuys), cutEvents);
    }

    /**
     * Demande figée au premier jour exploitable : prix et quantités de départ de chaque actif, valeur des actifs sans lien (constante) et
     * cash ; immédiate ⇒ aucune jambe.
     */
    private static ReturnCore.Request returnRequestOf(ReturnReplay replay, List<Link> links,
                                                      Map<Long, LinkSignalReplay.Prepared> prepared, Map<String, Double> qty,
                                                      Map<String, Double> positions, Map<String, Double> closes, double cash,
                                                      OutsideWallets.Outside outside) {
        if (replay.mode() == ReturnMode.IMMEDIATE) {
            return ReturnCore.Request.immediate(replay.direction(), replay.bandMin(), replay.bandMax());
        }
        Map<String, double[]> holdings = new LinkedHashMap<>();
        for (Link link : links) {
            LinkSignalReplay.Prepared p = prepared.get(link.slot().bindingId());
            String asset = link.slot().assetSymbol();
            if (p != null && !holdings.containsKey(asset)) {
                holdings.put(asset, new double[]{closes.get(asset), qty.getOrDefault(asset, 0.0)});
            }
        }
        double other = outside.assetsValue();
        for (Map.Entry<String, Double> position : positions.entrySet()) {
            if (!holdings.containsKey(position.getKey())) {
                other += position.getValue() * closes.getOrDefault(position.getKey(), 0.0);
            }
        }
        double bandPct = replay.direction() == ReturnDirection.SELL ? replay.bandMax() : replay.bandMin();
        return new ReturnCore.Request(replay.direction(), ReturnMode.LIMIT_PRICE, replay.bandMin(), replay.bandMax(),
                ReturnCore.limitLegs(replay.direction(), bandPct, replay.limitPct(), holdings, cash + outside.cash(), other));
    }

    /** Moyenne des scores disponibles sur les {@link MacroMode#SMOOTH_DAYS} derniers jours (jour inclus) ; aucun score ⇒ {@code null}. */
    private static Double smoothedScore(Map<LocalDate, Double> scores, LocalDate day) {
        double sum = 0.0;
        int n = 0;
        for (int i = 0; i < MacroMode.SMOOTH_DAYS; i++) {
            Double s = scores.get(day.minusDays(i));
            if (s != null) {
                sum += s;
                n++;
            }
        }
        return n == 0 ? null : sum / n;
    }

    /**
     * Vente immédiate du surplus d'exposition au-dessus du plafond macro du jour (modes E/F de test), répartie au prorata de la valeur
     * tradable des liens ; aucun ordre si l'exposition est connue et sous le plafond.
     */
    private static Map<Long, ReturnCore.LinkOrder> ceilingSellOrders(double ceilingPct, List<Link> links,
                                                                       Map<Long, LinkSignalReplay.Prepared> prepared,
                                                                       Map<String, Double> qty, ExposureLedger ledger,
                                                                       Map<String, Double> closes) {
        if (!ledger.isKnown()) {
            return Map.of();
        }
        double surplus = ReturnCore.bandGapUsd(ReturnDirection.SELL, 0.0, ceilingPct, ledger.assetsValue(), ledger.totalValue());
        if (surplus <= EPSILON) {
            return Map.of();
        }
        Map<Long, Double> weights = new LinkedHashMap<>();
        for (Link link : links) {
            Long id = link.slot().bindingId();
            String asset = link.slot().assetSymbol();
            if (prepared.get(id) != null) {
                weights.put(id, qty.getOrDefault(asset, 0.0) * link.slot().bagPercent() / ModulationDefaults.PERCENT * closes.get(asset));
            }
        }
        ReturnCore.Split<Long> split = ReturnCore.split(surplus, weights, true, 0.0, Double.MAX_VALUE);
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", "MACRO_CEILING");
        info.put("ceilingPct", ceilingPct);
        info.put("surplusUsd", surplus);
        Map<Long, ReturnCore.LinkOrder> orders = new HashMap<>();
        split.shares().forEach((id, usd) -> {
            if (usd > EPSILON) {
                orders.put(id, new ReturnCore.LinkOrder(ReturnDirection.SELL, usd, info));
            }
        });
        return orders;
    }

    /** Résultat du jour : {@code DONE} (exposition revenue dans la bande), {@code CANCELLED} (aucun lien éligible) ou {@code ACTIVE}. */
    private record ReturnOutcome(ReturnStatus status, Map<Long, ReturnCore.LinkOrder> orders) {
    }

    /**
     * Ordres de retour du jour par lien (prorata des liens éligibles via {@link ReturnCore#split}, plafond d'ordre appliqué). Le
     * cliquet {@code fMax} est mis à jour en place.
     */
    private static ReturnOutcome returnOrdersOf(ReturnReplay replay, ReturnCore.Request request,
                                                                  Map<String, Double> fMax, ExposureLedger start, List<Link> links,
                                                                  Map<Long, LinkSignalReplay.Prepared> prepared,
                                                                  Map<String, Double> qty, Map<String, Double> closes,
                                                                  double marginPct, double cash) {
        Map<String, ReturnCore.Quote> quotes = new HashMap<>();
        Map<Long, Double> weights = new LinkedHashMap<>();
        for (Link link : links) {
            Long id = link.slot().bindingId();
            String asset = link.slot().assetSymbol();
            if (prepared.get(id) == null) {
                continue;
            }
            double price = closes.get(asset);
            quotes.putIfAbsent(asset, new ReturnCore.Quote(price, qty.getOrDefault(asset, 0.0)));
            if (request.direction() == ReturnDirection.BUY && !(cash > 0.0)) {
                continue;
            }
            weights.put(id, qty.getOrDefault(asset, 0.0) * link.slot().bagPercent() / ModulationDefaults.PERCENT * price);
        }
        ReturnCore.Day day = ReturnCore.compute(request, fMax, new ReturnCore.Market(start.assetsValue(), start.totalValue(), quotes),
                marginPct, replay.dayCapUsd());
        fMax.putAll(day.fMax());
        if (day.status() == ReturnStatus.DONE) {
            return new ReturnOutcome(ReturnStatus.DONE, Map.of());
        }
        if (weights.isEmpty()) {
            return new ReturnOutcome(ReturnStatus.ACTIVE, Map.of());
        }
        ReturnCore.Split<Long> split = ReturnCore.split(day.orderUsd(), weights, request.direction() == ReturnDirection.SELL,
                replay.minLinkValueUsd(), replay.orderCapUsd());
        if (split.noEligible()) {
            return new ReturnOutcome(ReturnStatus.CANCELLED, Map.of());
        }
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", request.mode().name());
        info.put("gapUsd", day.gapUsd());
        info.put("marginUsd", day.marginUsd());
        info.put("walletOrderUsd", day.orderUsd());
        info.put("dayCapUsd", replay.dayCapUsd());
        info.put("orderCapUsd", replay.orderCapUsd());
        info.put("capped", day.capped());
        info.put("progress", day.progress());
        info.put("fMax", day.fMax());
        if (!split.excluded().isEmpty()) {
            info.put("minLinkValueUsd", replay.minLinkValueUsd());
            info.put("excludedLinks", split.excluded());
        }
        Map<Long, ReturnCore.LinkOrder> orders = new HashMap<>();
        double cashLeft = cash;
        for (Map.Entry<Long, Double> share : split.shares().entrySet()) {
            double usd = share.getValue();
            if (request.direction() == ReturnDirection.BUY) { // achat borné au cash du wallet (ReturnCore.capToCash en live)
                usd = Math.min(usd, Math.max(0.0, cashLeft));
                cashLeft -= usd;
            }
            orders.put(share.getKey(), new ReturnCore.LinkOrder(request.direction(), usd, info));
        }
        return new ReturnOutcome(ReturnStatus.ACTIVE, orders);
    }

    /**
     * État du jour pour la politique : exposition via {@link ExposureLedger#of} (inconnue ⇒ valeurs d'actifs de la veille), plus haut
     * des fins de journée passées, régimes des liens actifs et compteur de jours consécutifs dans le régime (tenu ici, mis à jour
     * pour les barres actives seulement).
     */
    private static DayState dayState(LocalDate day, double cash, Map<String, Double> positions, Map<String, Double> closes,
                                     OutsideWallets.Outside outside, double peak, double lastAssets, Map<Long, LinkSignalReplay.Prepared> prepared, List<Link> links,
                                     Map<String, RegimeRun> regimeRuns) {
        ExposureLedger ledger = ExposureLedger.of(new PortfolioReading(cash, positions, null, PortfolioStatus.OK, 0L), closes);
        double assets = ledger.isKnown() ? ledger.assetsValue() : lastAssets;
        double total = ledger.isKnown() ? ledger.totalValue() : cash + lastAssets;
        Map<String, String> regimeByAsset = new LinkedHashMap<>();
        Map<String, Integer> daysByAsset = new LinkedHashMap<>();
        for (Link link : links) {
            LinkSignalReplay.Prepared p = prepared.get(link.slot().bindingId());
            String asset = link.slot().assetSymbol();
            if (p == null || !p.active() || p.regime() == null || regimeByAsset.containsKey(asset)) {
                continue;
            }
            RegimeRun previous = regimeRuns.get(asset);
            RegimeRun current = previous != null && previous.regime().equals(p.regime())
                    ? new RegimeRun(p.regime(), previous.days() + 1) : new RegimeRun(p.regime(), 1);
            regimeRuns.put(asset, current);
            regimeByAsset.put(asset, current.regime());
            daysByAsset.put(asset, current.days());
        }
        double drawdown = peak > 0 ? Math.min(0.0, 100.0 * (total / peak - 1.0)) : 0.0;
        ExposureLedger global = globalExposure(cash, positions, closes, outside);
        Double exposurePct = global.isKnown() ? global.exposurePct() : null;
        return new DayState(day, cash, assets, total, peak, drawdown, exposurePct, regimeByAsset,
                daysByAsset);
    }

    /** Exposition globale du jour : wallet rejoué + autres wallets ; inconnue si un actif détenu n'a pas de prix. */
    private static ExposureLedger globalExposure(double cash, Map<String, Double> positions, Map<String, Double> closes,
                                                 OutsideWallets.Outside outside) {
        double assets = 0.0;
        Map<String, Double> byAsset = new HashMap<>(outside.byAsset());
        for (Map.Entry<String, Double> position : positions.entrySet()) {
            if (position.getValue() <= 0.0) {
                continue;
            }
            Double close = closes.get(position.getKey());
            if (close == null || !(close > 0.0)) {
                return ExposureLedger.unknown();
            }
            assets += position.getValue() * close;
            byAsset.merge(position.getKey(), position.getValue() * close, Double::sum);
        }
        return ExposureLedger.ofValues(assets + outside.assetsValue(), assets + cash + outside.assetsValue() + outside.cash(), byAsset);
    }

    private static String assetOf(List<Link> links, Long id) {
        for (Link link : links) {
            if (link.slot().bindingId().equals(id)) {
                return link.slot().assetSymbol();
            }
        }
        throw new IllegalStateException("lien inconnu " + id);
    }
}
