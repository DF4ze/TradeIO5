"""Benchmark hors ligne à partir de TrendTimingExportTest et du cache de trend_timing.py.

Depuis la racine du dépôt : python -m tools.research.trend_adaptive
"""
import json
import math
from statistics import median

from tools.research import trend_timing as t

FIXED = ("F1", "F3", "F5", "F10")
ADAPT = ("A5", "A10", "Asym")
BASES = ("Mix", "ST2", "Supertrend", "FastER", "Fast", "ERupSTdown")


def clip(x):
    return min(1., max(0., x))


def confirmation(row, old, rule):
    """Scores de soutien et d'opposition à la direction en place avant cette clôture."""
    strength = (clip(old * row["score"] / .6) + clip(old * row["priceInAtr"] / 2.5)) / 2
    risk = (.40 * clip(-old * row["fastScore"] / .5)
            + .35 * clip(-old * row["er10Signed"] / .5)
            + .25 * (row["breakout"] == -old))
    if rule in FIXED or rule == "F2":
        days = int(rule[1:])
    else:
        cap = {"A5": 5, "A10": 10, "Asym": 5 if old == 1 else 10}[rule]
        days = 1 + math.floor(.5 + (cap - 1) * (.5 + .5 * strength) * (1 - risk))
    return days, strength, risk


def hysteresis(raw, row):
    score, enter, leave = row["score"], row["enter"], row["exit"]
    if raw != 0:
        return 0 if raw * score < leave else raw
    return 1 if score > enter else -1 if score < -enter else 0


def replay(features, base, rule, proposal=None):
    """Dans le Mix, seul le compteur de confirmation de la régression change.

    Sur les autres bases, on attend une direction opposée persistante. Un retour
    annule l'attente. La durée requise est réévaluée sans jamais antidater.
    """
    mix = base == "Mix"
    applied = raw = count = last_reg = prev_sma = 0
    current = 0 if mix else proposal[0]
    result, audit = [], []
    for i, row in enumerate(features):
        old = current
        if mix:
            raw = hysteresis(raw, row)
        else:
            raw = proposal[i]
            applied = current
        count = count + 1 if raw != applied else 0
        days, strength, risk = confirmation(row, old or applied or -raw or 1, rule)
        attempts = count
        if count >= days:
            applied, count = raw, 0
        trigger = ""
        if mix:
            ma = row["SMA"]
            if applied and applied != last_reg:
                current = applied
                trigger = "regression"
            elif ma and (not applied or ma != prev_sma):
                current = ma
                trigger = "SMA"
            if applied:
                last_reg = applied
                current = current or applied
            prev_sma = ma
            if rule in FIXED:
                ref = row["ref" + rule[1:]]
                if ref != "" and int(ref) != current:
                    raise ValueError(f"Écart avec le Mix Java {row['date']} {rule}")
        else:
            current = applied
            trigger = base
        if row["date"] >= t.DAYS[0]:
            result.append(current)
            audit.append(dict(date=row["date"], previous=old, requested=raw, regime=current,
                              force=round(strength, 5), reversalIndex=round(risk, 5), required=days,
                              streak=attempts, changed=int(old != current),
                              trigger=trigger if old != current else ""))
    return result, audit


def inputs(asset):
    local = t.rows(t.ROOT / f"{asset}.csv")
    history = t.rows(t.ROOT / f"mix-inputs-{asset}.csv")
    for row in history:
        for field in ("score", "priceInAtr", "er10Signed", "fastScore", "breakout", "SMA", "enter", "exit"):
            row[field] = float(row[field])
            if not math.isfinite(row[field]):
                raise ValueError((row["date"], field))
        row["SMA"] = int(row["SMA"])
    if ([r["date"] for r in history if r["date"] >= t.DAYS[0]] != t.DAYS
            or [r["date"] for r in local] != t.DAYS):
        raise ValueError("Calendriers désalignés")
    return local, history


def generate(asset):
    local, history = inputs(asset)
    signals, logs = {}, {}
    for base in BASES:
        proposal = [int(row[base]) for row in local]
        features = history if base == "Mix" else history[-len(local):]
        for rule in FIXED + ADAPT:
            name = base + "_" + rule
            values, audit = replay(features, base, rule, proposal)
            if set(values) - {-1, 1}:
                raise ValueError(name)
            if rule == ("F10" if base == "Mix" else "F1") and values != proposal:
                raise ValueError("Témoin non reproduit " + name)
            for cut in (60, 365, 1095):
                if replay(features[:-cut], base, rule, proposal[:-cut])[0] != values[:-cut]:
                    raise ValueError("Dépendance au futur " + name)
            signals[name], logs[name] = values, audit
    return signals, logs


def choose(scores, asset, bases, rules):
    fit = [s for s in scores if s["asset"] == asset and s["window"] == "2021-23"
           and s["source"] == "CoinMetrics" and s["method"].split("_")[0] in bases
           and s["method"].split("_")[1] in rules]
    return max(fit, key=lambda x: (x["F2"], -x["wrongDaysPct"], -x["switches"]))["method"]


def paired(events, asset, picks):
    """Un même pivot et un même horizon pour les trois lectures."""
    filtered = {(e["method"], e["pivot"]): e for e in events if e["asset"] == asset
                and e["source"] == "CoinMetrics" and e["scale"] == "swing"
                and e["pivot"] >= "2024-01-01" and e["status"] != "too_short"}
    for day in sorted({d for _, d in filtered}):
        baseline = filtered[picks["Mix"], day]
        result = dict(asset=asset, pivot=day, side=baseline["side"], end=baseline["end"])
        for role in ("Mix", "MixAdaptive", "Adaptive", "FixedSame"):
            method = picks[role]
            row = filtered[method, day]
            result[role] = method
            for key in ("status", "switch", "lag", "movePct", "sharePct"):
                result[role + "_" + key] = row[key]
            result[role + "_hit"] = int(row["status"] == "on_time" and row["sharePct"] <= 50)
        candidate = filtered[picks["Adaptive"], day]
        comparable = all(e["status"] in ("on_time", "late") for e in (baseline, candidate))
        result["daysSaved"] = baseline["lag"] - candidate["lag"] if comparable else ""
        yield result


def run():
    cm = t.rows(t.ROOT / "coinmetrics.csv")
    events, totals, scores, decisions, table, pairs = [], [], [], [], [], []
    for asset, (swing, major) in t.THRESHOLDS.items():
        signals, logs = generate(asset)
        cm_asset = {r["time"][:10]: float(r["PriceUSD"]) for r in cm
                    if r["asset"] == asset.lower() and r["PriceUSD"]}
        yf = json.loads((t.ROOT / f"{asset}-yahoo.json").read_text(encoding="utf-8"))
        for source, ref in [("CoinMetrics", cm_asset), ("Yahoo", yf)]:
            for scale, pct in [("swing", swing), ("major", major), ("smaller", round(swing * .8, 2)),
                               ("larger", round(swing * 1.2, 2))]:
                t.compare(signals, source, asset, ref, scale, pct, events, totals, scores)
        best = choose(scores, asset, BASES, ADAPT)
        base = best.split("_")[0]
        picks = {"Mix": "Mix_F10", "MixAdaptive": choose(scores, asset, ["Mix"], ADAPT),
                 "Adaptive": best, "FixedSame": choose(scores, asset, [base], FIXED),
                 "Immediate": base + "_F1", "FixedBest": choose(scores, asset, BASES, FIXED)}
        pairs.extend(paired(events, asset, picks))
        for name in sorted(set(picks.values())):
            for row in logs[name]:
                decisions.append(dict(asset=asset, method=name, **row))
        for kind, name in picks.items():
            for s in scores:
                if s["asset"] != asset or s["method"] != name:
                    continue
                group = [e for e in events if e["asset"] == asset and e["source"] == s["source"]
                         and e["method"] == name and e["scale"] == "swing" and e["status"] != "too_short"
                         and s["firstPivot"] <= e["pivot"] < s["end"]]
                if len(group) != s["legs"]:
                    raise ValueError("Périmètre des pivots incohérent")
                start = t.DAYS.index(s["firstPivot"]) - t.EARLY
                changes = [r for r in logs[name][max(1, start):t.DAYS.index(s["end"])] if r["changed"]]
                if len(changes) != s["switches"]:
                    raise ValueError("Nombre de bascules incohérent")
                waits = [r["streak"] for r in changes if r["trigger"] != "SMA"]
                table.append(dict(role=kind, **s, meanSharePct=round(sum(e["sharePct"] for e in group) / len(group), 2),
                                  medianStreak=median(waits) if waits else "",
                                  smaSwitches=sum(r["trigger"] == "SMA" for r in changes)))
    t.save("adaptive-pairs.csv", pairs)
    t.save("adaptive-comparison.csv", table)
    t.save("adaptive-scores.csv", scores)
    t.save("adaptive-pivots.csv", events)
    t.save("adaptive-summary.csv", totals)
    t.save("adaptive-decisions.csv", decisions)


if __name__ == "__main__":
    run()
