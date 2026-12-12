package fr.ses10doigts.tradeIO5.service.expert.simulation;

import fr.ses10doigts.tradeIO5.model.dto.expert.ExpertSimulationDtos.CellDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.ExpertSimulationDtos.ResultLineDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.DrawdownDto;
import fr.ses10doigts.tradeIO5.model.dto.expert.FullSimulationDtos.DrawdownVerdictDto;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.LiveBlockReason;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveAction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Tableau récapitulatif du simulateur complet, fonction PURE : lignes groupées par thème, total du wallet et détail par actif. Le
 * cash USDC est commun aux actifs : capital, cash, rendement sur capital et drawdown n'ont pas de détail par actif.
 * <p>
 * PnL d'un actif = valeur finale de sa position + flux de cash de ses ordres (départ sans position) ; Σ actifs = valeur finale du
 * wallet − capital.
 */
final class ResultTable {

    private static final double EPSILON = 1e-9;
    private static final double PERCENT = 100.0;

    private static final String VALUE = "Capital & valeur";
    private static final String PERF = "Performance";
    private static final String POSITION = "Position & exposition";
    private static final String ORDERS = "Ordres & flux";
    private static final String FEES = "Frais";
    private static final String RISK = "Risque";

    /** Cumuls d'un actif (ou du wallet) sur la plage simulée. */
    private static final class Acc {
        double bought;
        double boughtQty;
        double sold;
        double cashFlow;
        double fees;
        double fixedBought;
        double fixedBoughtQty;
        double fixedCashFlow;
        double fixedFees;
        double fixedQty;
        double lastPrice;
        double exposureSum;
        long buys;
        long sells;
        long blockedCash;
        long belowMin;
    }

    private final List<ResultLineDto> lines = new ArrayList<>();
    private final Map<String, Acc> assets = new LinkedHashMap<>();

    private ResultTable() {
    }

    static List<ResultLineDto> build(MultiLinkReplayEngine.Result result, DrawdownDto drawdown, boolean withCosts) {
        ResultTable table = new ResultTable();
        table.fill(result, withCosts);
        table.risk(drawdown);
        return table.lines;
    }

    private void fill(MultiLinkReplayEngine.Result result, boolean withCosts) {
        result.trades().forEach(t -> {
            Acc a = acc(t.asset());
            a.lastPrice = t.price();
            a.cashFlow += t.cashDelta();
            a.fees += t.costUsdc();
            if (t.cashDelta() < 0) {
                a.bought -= t.cashDelta();
                a.boughtQty += t.qtyDelta();
            } else {
                a.sold += t.cashDelta();
            }
            a.fixedCashFlow += t.fixedCashDelta();
            a.fixedFees += t.fixedCostUsdc();
            a.fixedBought -= t.fixedCashDelta();
            a.fixedBoughtQty += t.fixedQtyDelta();
            a.fixedQty += t.fixedQtyDelta();
        });
        result.linkDays().forEach(d -> {
            Acc a = acc(d.asset());
            if (d.action() == RainbowLiveAction.BUY) {
                a.buys++;
            } else if (d.action() == RainbowLiveAction.SELL) {
                a.sells++;
            } else if (d.wantedAction() != RainbowLiveAction.NONE && d.blockReason() == LiveBlockReason.INSUFFICIENT_CASH) {
                a.blockedCash++;
            }
        });
        result.costDays().stream().filter(c -> "BELOW_MIN".equals(c.outcome())).forEach(c -> acc(c.asset()).belowMin++);
        result.walletDays().forEach(w -> assets.forEach((asset, a) -> a.exposureSum +=
                w.totalValue() > EPSILON ? PERCENT * w.value().getOrDefault(asset, 0.0) / w.totalValue() : 0.0));

        MultiLinkReplayEngine.WalletDay last = result.walletDays().getLast();
        double cash0 = result.cash0();
        double fin = result.finalValue();
        double fix = result.fixedFinalValue();
        Acc total = total();
        int days = result.walletDays().size();
        Function<String, Double> value = asset -> last.value().getOrDefault(asset, 0.0);
        Function<String, Double> fixedValue = asset -> assets.get(asset).fixedQty * assets.get(asset).lastPrice;
        Function<String, Double> pnl = asset -> value.apply(asset) + assets.get(asset).cashFlow;
        Function<String, Double> fixedPnl = asset -> fixedValue.apply(asset) + assets.get(asset).fixedCashFlow;

        add(VALUE, "capital", "Capital de départ", "$", cash0, null, null);
        add(VALUE, "final", "Valeur finale du wallet (stratégie)", "$", fin, null, value);
        add(VALUE, "finalCash", "dont cash USDC", "$", last.cash(), null, null);
        add(VALUE, "fixedFinal", "Valeur finale DCA fixe (même budget)", "$", fix, null, fixedValue);
        add(VALUE, "fixedFinalCash", "dont cash USDC (DCA fixe)", "$", last.fixedCash(), null, null);

        add(PERF, "pnl", "PnL stratégie", "$", fin - cash0, null, pnl);
        add(PERF, "fixedPnl", "PnL DCA fixe", "$", fix - cash0, null, fixedPnl);
        add(PERF, "gain", "Gain vs DCA fixe", "$", fin - fix, null, asset -> pnl.apply(asset) - fixedPnl.apply(asset));
        add(PERF, "gainPct", "Gain vs DCA fixe (% du DCA fixe)", "%", ratio(fin - fix, fix), null, null);
        add(PERF, "return", "Rendement stratégie", "%", ratio(fin - cash0, cash0), null, null);
        add(PERF, "fixedReturn", "Rendement DCA fixe", "%", ratio(fix - cash0, cash0), null, null);
        add(PERF, "returnOnBought", "PnL / montant acheté", "%", ratio(fin - cash0, total.bought), null,
                asset -> ratio(pnl.apply(asset), assets.get(asset).bought));

        add(POSITION, "finalQty", "Quantité détenue en fin", "q", null, null, asset -> last.qty().getOrDefault(asset, 0.0));
        add(POSITION, "avgBuy", "Prix d'achat moyen (frais inclus)", "px", null, null,
                asset -> divide(assets.get(asset).bought, assets.get(asset).boughtQty));
        add(POSITION, "fixedAvgBuy", "Prix d'achat moyen DCA fixe", "px", null, null,
                asset -> divide(assets.get(asset).fixedBought, assets.get(asset).fixedBoughtQty));
        add(POSITION, "lastPrice", "Dernier cours", "px", null, null, asset -> assets.get(asset).lastPrice);
        add(POSITION, "finalExposure", "Exposition finale", "%", ratio(last.assetsValue(), last.totalValue()), null,
                asset -> ratio(value.apply(asset), last.totalValue()));
        add(POSITION, "avgExposure", "Exposition moyenne", "%", total.exposureSum / days, null,
                asset -> assets.get(asset).exposureSum / days);

        lines.add(line("orders", "Ordres passés", null, orders(total), null, ORDERS,
                cells(a -> new CellDto(null, orders(assets.get(a))))));
        add(ORDERS, "bought", "Montant acheté", "$", total.bought, null, asset -> assets.get(asset).bought);
        add(ORDERS, "sold", "Montant vendu", "$", total.sold, null, asset -> assets.get(asset).sold);
        add(ORDERS, "blockedCash", "Ordres bloqués par manque de cash", "j", (double) total.blockedCash, null,
                asset -> (double) assets.get(asset).blockedCash);
        if (withCosts) {
            add(ORDERS, "belowMin", "Ordres sous le minimum (reportés)", "", (double) total.belowMin, null,
                    asset -> (double) assets.get(asset).belowMin);
        }

        add(FEES, "fees", "Frais totaux stratégie", "$", result.totalCostUsdc(), feesText(result.totalCostUsdc(), fin, withCosts),
                asset -> assets.get(asset).fees);
        add(FEES, "fixedFees", "Frais totaux DCA fixe", "$", result.fixedTotalCostUsdc(),
                feesText(result.fixedTotalCostUsdc(), fix, withCosts), asset -> assets.get(asset).fixedFees);
    }

    private void risk(DrawdownDto dd) {
        add(RISK, "maxDrawdown", "Drawdown max stratégie", "%", dd.strategyMeasure().maxPct(), null, null);
        add(RISK, "fixedMaxDrawdown", "Drawdown max DCA fixe", "%", dd.fixedMeasure().maxPct(), null, null);
        if (dd.defaultProfile() != null) {
            DrawdownVerdictDto v = dd.verdicts().stream().filter(x -> x.profile().equals(dd.defaultProfile())).findFirst().orElseThrow();
            add(RISK, "drawdownVerdict", "Plafond de drawdown du profil (" + v.profile() + ", " + v.capPct() + " %)", null, null,
                    v.respected() ? "respecté" : "dépassé le " + v.firstBreachDay(), null);
        }
    }

    private Acc acc(String asset) {
        return assets.computeIfAbsent(asset, k -> new Acc());
    }

    private Acc total() {
        Acc t = new Acc();
        assets.values().forEach(a -> {
            t.bought += a.bought;
            t.sold += a.sold;
            t.exposureSum += a.exposureSum;
            t.buys += a.buys;
            t.sells += a.sells;
            t.blockedCash += a.blockedCash;
            t.belowMin += a.belowMin;
        });
        return t;
    }

    private void add(String theme, String key, String label, String unit, Double value, String text, Function<String, Double> perAsset) {
        lines.add(line(key, label, value, text, unit, theme,
                perAsset == null ? Map.of() : cells(asset -> new CellDto(perAsset.apply(asset), null))));
    }

    private Map<String, CellDto> cells(Function<String, CellDto> cell) {
        Map<String, CellDto> out = new LinkedHashMap<>();
        assets.keySet().forEach(asset -> out.put(asset, cell.apply(asset)));
        return out;
    }

    private ResultLineDto line(String key, String label, Double value, String text, String unit, String theme,
                               Map<String, CellDto> perAsset) {
        return new ResultLineDto(lines.size() + 1, key, label, value, text, unit, theme, perAsset);
    }

    private static String orders(Acc a) {
        return a.buys + " achats / " + a.sells + " ventes";
    }

    private static Double divide(double numerator, double denominator) {
        return denominator > EPSILON ? numerator / denominator : null;
    }

    private static Double ratio(double numerator, double denominator) {
        return denominator > EPSILON ? PERCENT * numerator / denominator : null;
    }

    /** Poids des frais cumulés dans la valeur finale du wallet (nul si le wallet final est vide). */
    private static String feesText(double fees, double finalValue, boolean withCosts) {
        if (!withCosts) {
            return "non simulés";
        }
        return finalValue > EPSILON ? String.format(Locale.FRANCE, "%.2f %% du wallet final", PERCENT * fees / finalValue) : null;
    }
}
