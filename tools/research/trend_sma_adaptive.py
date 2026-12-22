"""Changer uniquement la branche SMA du Mix, régression Java à confirmation fixe."""
import json
from collections import Counter

from tools.research import trend_adaptive as a, trend_timing as t

BANDS = ("Original", "HalfATR", "Center", "Variable")
CONTROLS = ("F1", "F3", "F5", "F10")


def band_hit(close, low, k):
    down, up = low < -k, close > k
    if down and up:
        return 1 if close >= 0 else -1
    return -1 if down else 1 if up else 0


def simulate(history, band, rule):
    # Le test porte uniquement sur la SMA. Les données de la régression
    # et sa confirmation restent inchangées. On garde le premier franchissement.
    ma = streak = 0
    period = band[-2:] if band.endswith(("50", "75")) else ""
    band = band.removesuffix(period)
    candles, trace = [], []
    for row in history:
        if period:
            row = dict(row, priceInAtr=float(row["close" + period] or 0),
                       lowInAtr=row["low" + period], ref10="", SMA=0)
        if row["lowInAtr"] == "":
            candles.append(row)
            continue
        close, low, k = row["priceInAtr"], float(row["lowInAtr"]), float(row["k"])
        days, strength, risk = a.confirmation(row, ma or 1, rule)
        if ma:
            k = {"Original": k, "HalfATR": .5, "Center": 0.,
                 "Variable": (.25 + strength) * (1 - risk)}[band]
        else:
            days = 1
        wanted = band_hit(close, low, k)
        before = ma
        streak = streak + 1 if wanted and wanted != ma else 0
        attempts = streak
        if streak >= days:
            ma = wanted
            streak = 0
        if not period and band == "Original" and rule == "F1" and ma != row["SMA"]:
            raise ValueError(f"SMA différente du Java {row['date']}")
        check = row["mix" + period] if period and band == "Original" and rule == "F1" else ""
        candles.append(dict(row, SMA=ma, ref10=check))
        if row["date"] >= t.DAYS[0]:
            trace.append(dict(date=row["date"], previousSma=before, sma=ma, requested=wanted,
                              force=round(strength, 5), reversalIndex=round(risk, 5), k=round(k, 5),
                              required=days, streak=attempts, closeInAtr=round(close, 5),
                              lowInAtr=round(low, 5)))
    if any(r["confirm"] != "10" for r in history):
        raise ValueError("Le témoin doit conserver la confirmation à 10 jours")
    signal, logs = a.replay(candles, "Mix", "F10")
    for step, log in zip(trace, logs, strict=True):
        cause = log["trigger"]
        if cause == "SMA":
            cause = "cross" if step["previousSma"] != step["sma"] else "fallback"
        step.update(regime=log["regime"], cause=cause)
    return signal, trace


def breakdown(logs):
    counts = Counter(r["cause"] for r in logs)
    wick_only = sum(r["cause"] == "cross" and r["sma"] == -1 and r["closeInAtr"] >= -r["k"]
                    for r in logs)
    return dict(cross=counts["cross"], fallback=counts["fallback"], regression=counts["regression"],
                wickOnly=wick_only)


def run(length_check=False):
    bands = (tuple(b + suffix for suffix in ("", "50", "75") for b in ("Original", "HalfATR"))
             if length_check else BANDS)
    cm = t.rows(t.ROOT / "coinmetrics.csv")
    events, totals, scores, decisions, table, pairs = [], [], [], [], [], []
    for asset, (swing, major) in t.THRESHOLDS.items():
        local, history = a.inputs(asset)
        baseline = [int(x["Mix"]) for x in local]
        signals, logs = {}, {}
        for band in bands:
            for rule in CONTROLS + a.ADAPT + ("F2",):
                method = band + "_" + rule
                values, audit = simulate(history, band, rule)
                if method == "Original_F1" and values != baseline:
                    raise ValueError("Mix de référence non reproduit")
                if simulate(history[:-365], band, rule)[0] != values[:-365]:
                    raise ValueError("Fuite temporelle")
                signals[method], logs[method] = values, audit
        cm_asset = {r["time"][:10]: float(r["PriceUSD"]) for r in cm
                    if r["asset"] == asset.lower() and r["PriceUSD"]}
        yf = json.loads((t.ROOT / f"{asset}-yahoo.json").read_text(encoding="utf-8"))
        for source, ref in [("CoinMetrics", cm_asset), ("Yahoo", yf)]:
            for scale, pct in [("swing", swing), ("major", major)]:
                t.compare(signals, source, asset, ref, scale, pct, events, totals, scores)
        best = a.choose(scores, asset, bands, a.ADAPT)
        selected_band = best.split("_")[0]
        picks = {"Mix": "Original_F1", "MixAdaptive": a.choose(scores, asset, ["Original"], a.ADAPT),
                 "Adaptive": best, "FixedSame": a.choose(scores, asset, [selected_band], CONTROLS),
                 "TwoDayCheck": selected_band + "_F2",
                 "FixedBest": a.choose(scores, asset, [b for b in bands if b != "Variable"], CONTROLS)}
        if not length_check:
            picks["VariableBandOnly"] = "Variable_F1"
        pairs.extend(a.paired(events, asset, picks))
        for name in sorted(set(picks.values())):
            decisions.extend(dict(asset=asset, method=name, **row) for row in logs[name])
        for kind, name in picks.items():
            for s in scores:
                if s["asset"] != asset or s["method"] != name:
                    continue
                start = max(1, t.DAYS.index(s["firstPivot"]) - t.EARLY)
                end = t.DAYS.index(s["end"])
                counts = breakdown(logs[name][start:end])
                if counts["cross"] + counts["fallback"] + counts["regression"] != s["switches"]:
                    raise ValueError("Attribution incomplète")
                table.append(dict(role=kind, **s, **counts))
    for key, values in [("comparison", table), ("pairs", pairs), ("decisions", decisions),
                        ("scores", scores), ("pivots", events), ("summary", totals)]:
        t.save(("sma-length-" if length_check else "sma-") + key + ".csv", values)


if __name__ == "__main__":
    run()
    run(length_check=True)
