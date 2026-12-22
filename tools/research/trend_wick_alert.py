"""Alertes sur mèches D1. Rejouer après trend_dual_sma, sans accès au live."""
import hashlib
import json
import math
from statistics import mean

from tools.research import trend_adaptive as a, trend_dual_sma as d, trend_timing as t

# Ordre Bull, Bear. Sur ETH, CC était déjà le choix de référence, tester les deux mèches.
PREVIOUS = {"BTC": "CL", "ETH": "CC", "PAXG": "HC"}
PLANS = {"BTC": (50, 30, "CL"), "ETH": (50, 30, "HL"), "PAXG": (30, 30, "HC")}
RULES = ("F1", "F2", "F3", "S3", "S5", "S10", "R3", "R5", "R10", "D5", "C5")
MODES = ("CL", "HC", "HL")


def required(rule, force, risk):
    """Nombre de clôtures supplémentaires. Ne jamais valider sur la mèche seule."""
    cap = int(rule[1:])
    if rule[0] in ("D", "C"):
        return 1
    if rule[0] == "F":
        return cap
    weight = force * (1 - risk if rule[0] == "R" else 1)
    return 1 + math.floor(.5 + (cap - 1) * weight)


def fraction(rule, force, risk):
    """Part de la bande requise pour valider l'alerte par la distance."""
    if rule == "D5":
        return (.5 + .5 * force) * (1 - risk)
    if rule == "C5":
        return .5
    return 0


def prepare(asset):
    rows, reference = d.prepare(asset)
    history = {h["date"]: h for h in a.inputs(asset)[1]}
    series = {}
    for row in rows:
        row["support"] = {}
        row["dailyStrength"] = {}
        for direction, p in ((1, 50), (-1, 50), (1, 30), (-1, 30), (1, 100), (-1, 100)):
            sma = row["means"][p]
            if sma is None:
                continue
            x = history[row["date"]].copy()
            x["priceInAtr"] = (row["close"] - sma) / row["atr"] if row["atr"] else 0
            _, force, risk = a.confirmation(x, -direction, "A5")
            values = series.setdefault((direction, p), [])
            values.append(force)
            row["dailyStrength"][direction, p] = force
            row["support"][direction, p] = mean(values[-5:]), risk
    return rows, reference


def replay(rows, bull, bear, mode, rule, policy=None, early=None):
    """Les franchissements en clôture restent prioritaires. Une alerte appartient
    au sous-régime SMA. La régression garde exactement sa priorité dans le Mix.
    """
    current = last_reg = sma = 0
    regime_start = 0
    pending = None
    signals, log = [], []
    for i, row in enumerate(rows):
        before, old = sma, current
        date, close, reg = row["date"], row["close"], row["regression"]
        mu, md = row["means"][bull], row["means"][bear]
        finished = None
        if mu is not None and md is not None:
            width = 1.25 * row["atr"]
            upper, lower = mu + width, md - width
            direct = d.decide(close, upper, lower, close > upper, close < lower)
            wick = d.decide(close, upper, lower, mode[0] == "H" and row["high"] > upper,
                            mode[1] == "L" and row["low"] < lower)
            if direct:
                sma = direct
                if pending:
                    finished = "outer" if direct == -before else "cancel"
            elif early is not None:
                # Contrôle sans attente d'une mèche. Seules les directions activées
                # emploient le seuil intérieur sur clôture, les autres gardent 1,25 ATR.
                if sma and (mode[0] == "H" if sma == -1 else mode[1] == "L"):
                    period = bull if sma == -1 else bear
                    distance = -sma * (close - row["means"][period])
                    if distance > 0 and distance > width * early(rows, i, regime_start, -sma, period):
                        sma = -sma
            elif pending:
                side = -before
                period = bull if side == 1 else bear
                force, risk = row["support"][side, period]
                if policy is None:
                    delay, level = required(rule, force, risk), fraction(rule, force, risk)
                else:
                    delay, level = policy(rows, i, regime_start, side, period, pending)
                pending.update(finalForce=round(force, 5), finalRisk=round(risk, 5), finalWait=delay)
                # Jour d'alerte exclu. Une seule clôture du mauvais côté annule.
                distance = side * (close - row["means"][period])
                threshold = width * level
                pending["thresholdAtr"] = round(1.25 * level, 5)
                if distance <= 0:
                    finished = "cancel"
                elif i - pending["index"] >= delay and distance > threshold:
                    sma, finished = side, "inner"
                elif rule in ("D5", "C5") and i - pending["index"] >= 5:
                    finished = "expired"
            elif sma and wick == -sma:
                period = bull if wick == 1 else bear
                force, risk = row["support"][wick, period]
                pending = dict(index=i, date=date, side="Bull" if wick == 1 else "Bear",
                               againstMix=int(current == sma), force=round(force, 5), risk=round(risk, 5),
                               wait=required(rule, force, risk), finalForce="", finalRisk="", finalWait="",
                               thresholdAtr="", outcome="open", decision="", days="", flip=0)
                log.append(pending)
                if policy is not None:
                    delay, level = policy(rows, i, regime_start, wick, period, pending)
                    pending["wait"] = delay
                    if delay == 0 and wick * (close - row["means"][period]) > width * level:
                        sma, finished = wick, "sameDay"
                        pending.update(thresholdAtr=round(1.25 * level, 5), finalWait=0,
                                       finalForce=pending["force"], finalRisk=pending["risk"])

        if sma != before:
            regime_start = i
        if reg and reg != last_reg:
            current = reg
        elif sma and (not reg or sma != before):
            current = sma
        if reg:
            last_reg = reg
            current = current or reg
        if finished:
            pending.update(outcome=finished, decision=date, days=i - pending["index"],
                           flip=int(sma != before and old != current and current == sma))
            pending = None
        if date >= t.DAYS[0]:
            signals.append(current)
    return signals, log


def references(asset):
    cm = t.rows(t.ROOT / "coinmetrics.csv")
    refs = {"CoinMetrics": {r["time"][:10]: float(r["PriceUSD"]) for r in cm
                           if r["asset"] == asset.lower() and r["PriceUSD"]},
            "Yahoo": json.loads((t.ROOT / f"{asset}-yahoo.json").read_text(encoding="utf-8"))}
    for r in t.rows(t.ROOT / "sources.csv"):
        if r["asset"] == asset:
            values = [refs[r["source"]][day] for day in t.HISTORY]
            if hashlib.sha256(json.dumps(values).encode()).hexdigest() != r["sha256"]:
                raise ValueError(f"Série externe modifiée {asset} {r['source']}")
    return refs


def compare(asset, refs, signals, change=1):
    scores, events = [], []
    for source, prices in refs.items():
        t.compare(signals, source, asset, prices, "swing", round(t.THRESHOLDS[asset][0] * change, 2),
                  events, None, scores)
    return scores, events


def pick(scores, choices):
    train = {r["method"]: r for r in scores if r["source"] == "CoinMetrics" and r["window"] == "2021-23"}
    def key(name):
        r = train[name]
        return -r["F2"], r["wrongDaysPct"], r["switches"], name
    return min(choices, key=key)


def outcomes(log, row):
    start = t.DAYS[max(1, t.DAYS.index(row["firstPivot"]) - t.EARLY)]
    end = row["end"]
    return [dict(e, outcome="open", decision="", days="", flip=0, finalWait="", finalForce="", finalRisk="", thresholdAtr="")
            if e["decision"] >= end else e for e in log if start <= e["date"] < end]


def audit(entry, signal, closes, end):
    """Diagnostic a posteriori uniquement, sans prolonger au-delà de la fenêtre."""
    i, stop = t.DAYS.index(entry["date"]), t.DAYS.index(end)
    side = 1 if entry["side"] == "Bull" else -1
    j = t.DAYS.index(entry["decision"]) if entry["flip"] else None
    k = next((p for p in range(i, min(stop, i + 15)) if closes[p] == side), None)
    return dict(closeAlready=int(k == i), closeLag14=k - i if k is not None else "",
                leadVsClose=k - j if k is not None and j is not None else "",
                held7=int(all(s == side for s in signal[j:j + 7]))
                if j is not None and j + 7 <= stop else "",
                held30=int(all(s == side for s in signal[j:j + 30]))
                if j is not None and j + 30 <= stop else "")


def verify_previous(asset, scores):
    previous = t.rows(t.ROOT / "dual-sma-grid.csv")
    lookup = {(r["method"], r["source"], r["window"]): r for r in previous if r["asset"] == asset}
    for row in scores:
        if row["method"].endswith("_F1") and "_1.25_" in row["method"]:
            ref = lookup[row["method"], row["source"], row["window"]]
            if any(str(v) != ref[k] for k, v in row.items()):
                raise ValueError(f"Écart avec le benchmark SMA {asset} {row}")


def run():
    tables = {name: [] for name in ("scores", "comparison", "alerts", "matched", "sensitivity")}
    for asset, (bull, bear, mode) in PLANS.items():
        rows, base = prepare(asset)
        refs = references(asset)
        signals, logs, params = {}, {}, {}

        def instant(up, down, wick):
            cfg = d.Config(up, down, wick, 1.25, "F1")
            name = cfg.label()
            if name not in signals:
                signals[name] = d.replay(rows, cfg)[0]
            return name

        def alert(up, down, wick, rule):
            name = f"{up}-{down}_{wick}_alert{rule}"
            if name not in signals:
                params[name] = (up, down, wick, rule)
                signals[name], logs[name] = replay(rows, *params[name])
            return name

        roles = dict(Mix=instant(100, 100, "CL"), previous=instant(50, 30, PREVIOUS[asset]),
                     immediate=instant(bull, bear, mode), closes=instant(bull, bear, "CC"),
                     primary=alert(bull, bear, mode, "R5"), forceOnly=alert(bull, bear, mode, "S5"),
                     fixed1=alert(bull, bear, mode, "F1"), fixed2=alert(bull, bear, mode, "F2"),
                     alert50=alert(50, 30, mode, "R5"), alertMix=alert(100, 100, "CL", "R5"),
                     distance=alert(bull, bear, mode, "D5"), halfBand=alert(bull, bear, mode, "C5"))
        if signals[roles["Mix"]] != base:
            raise ValueError(f"Mix Java non reproduit {asset}")
        for up, down in {(50, 30), (bull, bear), (100, 100)}:
            if replay(rows, up, down, "CC", "R5")[0] != signals[instant(up, down, "CC")]:
                raise ValueError("Écart avec les clôtures seules")
        for wick in MODES:
            instant(bull, bear, wick)
            for rule in RULES:
                alert(bull, bear, wick, rule)
        for name, signal in signals.items():
            if len(signal) != len(t.DAYS) or set(signal) != {-1, 1}:
                raise ValueError(name)
            if name in params and replay(rows[:-365], *params[name])[0] != signal[:-365]:
                raise ValueError(f"Signal modifié par le futur {name}")
        scores, events = compare(asset, refs, signals)
        verify_previous(asset, scores)
        tables["scores"].extend(scores)
        roles["selected"] = pick(scores, [alert(bull, bear, m, rule) for m in MODES
                                          for rule in RULES if rule[0] in ("S", "R")])
        chosen = params[roles["selected"]][2]
        roles["selectedImmediate"] = instant(bull, bear, chosen)
        roles["selectedFixed"] = pick(scores, [alert(bull, bear, chosen, f"F{i}") for i in (1, 2, 3)])
        for role, name in roles.items():
            for r in scores:
                if r["method"] != name:
                    continue
                entries = outcomes(logs.get(name, []), r)
                tables["comparison"].append(dict(role=role, **r, alerts=len(entries),
                     cancelled=sum(e["outcome"] == "cancel" for e in entries),
                     expired=sum(e["outcome"] == "expired" for e in entries),
                     outer=sum(e["outcome"] == "outer" for e in entries),
                     inner=sum(e["outcome"] == "inner" for e in entries),
                     innerFlips=sum(e["flip"] for e in entries if e["outcome"] == "inner")))
                if r["window"] == "2024+" and r["source"] == "CoinMetrics":
                    if entries:
                        up, down, _, _ = params[name]
                        closes = signals[d.Config(up, down, "CC", 1.25, "F1").label()]
                        tables["alerts"].extend(dict(asset=asset, role=role, method=name, **e,
                                                     **audit(e, signals[name], closes, r["end"])) for e in entries)
        by_date = {(e["method"], e["pivot"]): e for e in events if e["source"] == "CoinMetrics"
                   and e["pivot"] >= "2024-01-01" and e["status"] != "too_short"}
        for date in sorted({p for _, p in by_date}):
            item = dict(asset=asset, pivot=date, side=by_date[roles["Mix"], date]["side"])
            for role, name in roles.items():
                event = by_date[name, date]
                for key in ("method", "status", "switch", "lag", "movePct", "sharePct", "wrong"):
                    item[role + "_" + key] = event[key]
                item[role + "_hit"] = int(event["status"] == "on_time" and event["sharePct"] <= 50)
            tables["matched"].append(item)
        for change in (.8, 1.2):
            subset = {name: signals[name] for name in sorted(set(roles.values()))}
            sensitivity, _ = compare(asset, refs, subset, change)
            tables["sensitivity"].extend(dict(role=role, **r) for role, name in roles.items()
                                         for r in sensitivity if r["method"] == name)
        print(asset, roles["primary"], roles["selected"])
    for key, values in tables.items():
        t.save("wick-alert-" + key + ".csv", values)


if __name__ == "__main__":
    run()
