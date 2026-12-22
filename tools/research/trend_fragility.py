"""État de fragilisation en parallèle du Trend Mix Java. Aucun ordre ni changement de régime."""
from itertools import product
from statistics import median
from typing import NamedTuple

from tools.research import trend_decay as dec, trend_dual_sma as dual, trend_wick_alert as w, trend_timing as t

CALENDAR = {day: i for i, day in enumerate(t.DAYS)}
PERIODS = ((30, 30), (50, 30), (50, 50), (100, 100))
LIMITS = (.55, .65, .75)
HORIZON = 30


class Config(NamedTuple):
    bull: int
    bear: int
    threshold: float
    days: int

    def label(self):
        return f"{self.bull}-{self.bear}_{self.threshold}_{self.days}"


def features(rows, mix, up, down):
    """Le sens à protéger est celui du Mix à la clôture, même si la SMA diverge."""
    start = 0
    data = []
    for i, regime in enumerate(mix):
        if not i or regime != mix[i - 1]:
            start = i
        side = -regime
        period = up if side == 1 else down
        row = rows[i]
        force, pressure = row["support"][side, period]
        entry = dict(index=i)
        _, level = dec.Policy(10, "price")(rows, i, start, side, period, entry)
        difference = side * (row["close"] - row["means"][period])
        data.append(dict(date=row["date"], mix=regime, changed=(i == start),
                         adverse=difference > 0, score=1 - level, period=period,
                         strength=round(force, 5), pressure=round(pressure, 5), **entry))
    return data


def replay(data, cfg):
    """Une entrée par épisode. Deux jours de rétablissement pour sortir."""
    states, episodes = [], []
    streak = recovery = 0
    active = None
    for i, row in enumerate(data):
        if row["changed"]:
            if active is not None:
                active.update(stop=i, reason="switch")
            active = None
            streak = recovery = 0
        elif active is not None:
            recovered = not row["adverse"] or row["score"] < cfg.threshold - .20
            recovery = recovery + 1 if recovered else 0
            if recovery == 2:
                active.update(stop=i, reason="recovery")
                active = None
                streak = recovery = 0
        else:
            entered = row["adverse"] and row["score"] >= cfg.threshold
            streak = streak + 1 if entered else 0
            if streak >= cfg.days:
                active = dict(i=i, target=-row["mix"], stop=None, reason="open")
                episodes.append(active)
                streak = recovery = 0
        name = "Bull" if row["mix"] == 1 else "Bear"
        states.append(name + ("_fragile" if active else ""))
    return states, episodes


def outcome(ep, mix, horizon, cutoff):
    """Alerte valide jusqu'à récupération ou bascule. Ne jamais dépasser la coupure."""
    i, stop = ep["i"], ep["stop"]
    last = i + horizon
    if stop is None or stop >= cutoff or stop > last:
        return "timeout" if last < cutoff else "censored"
    if ep["reason"] == "recovery":
        return "recovery"
    if stop + t.SUSTAIN > cutoff:
        return "censored"
    if not all(v == ep["target"] for v in mix[stop:stop + t.SUSTAIN]):
        return "short"
    return "confirmed"


def describe(ep, mix, horizon, cutoff):
    i = ep["i"]
    status = outcome(ep, mix, horizon, cutoff)
    stop = ep["stop"]
    next_change = next((k for k in range(i + 1, min(i + horizon + 1, cutoff))
                        if mix[k] == ep["target"]), None)
    if next_change is None:
        relaxed = 0 if i + horizon < cutoff else ""
    elif next_change + t.SUSTAIN > cutoff:
        relaxed = ""
    else:
        relaxed = int(all(x == ep["target"] for x in mix[next_change:next_change + t.SUSTAIN]))
    return dict(alert=t.DAYS[i], target="Bull" if ep["target"] == 1 else "Bear",
                end=t.DAYS[stop] if stop is not None and stop < cutoff else "",
                status=status, lead=stop-i if status == "confirmed" else "",
                relaxed=relaxed, pivot="", timely=0, remaining="", lag="")


def remaining(prices, start, end, day):
    # Convention du benchmark. Avant le pivot, 100 % du mouvement reste à venir.
    return round(100 * (prices[end] - prices[max(day, start)]) / (prices[end] - prices[start]), 3)


def price_test(prices, day, target, width, cutoff, horizon=14):
    """Première clôture externe à +/- une amplitude ATR fixée à la date du signal."""
    for j in range(day + 1, min(cutoff, day + horizon + 1)):
        delta = target * (prices[j] - prices[day])
        if abs(delta) >= width:
            return ("expected" if delta > 0 else "opposite"), j - day
    return ("flat" if day + horizon < cutoff else "censored"), ""


def audit_prices(rows, mix, base, prices, alerts):
    a, b = dec.window(base)
    cutoff = CALENDAR["2023-12-31"] + 1 if base["window"] == "2021-23" else len(mix)
    for i in range(a, b):
        if i not in alerts and mix[i] == mix[i-1]:
            continue
        kind = "warning" if i in alerts else "Mix"
        side = -mix[i] if i in alerts else mix[i]
        level = prices[i] * rows[i]["atr"] / rows[i]["close"]
        result, delay = price_test(prices, i, side, level, cutoff)
        yield dict(kind=kind, date=t.DAYS[i], target="Bull" if side == 1 else "Bear",
                   status=alerts[i]["status"] if i in alerts else "",
                   widthPct=round(100 * level / prices[i], 4), priceResult=result, days=delay)


def match(events, alerts, prices):
    """Une seule alerte précoce par jambe. Un second calcul apparie les confirmations du Mix."""
    records = []
    for e in events:
        start, end = CALENDAR[e["pivot"]], CALENDAR[e["end"]]
        switch = CALENDAR.get(e["switch"])
        fresh = e["status"] in ("on_time", "late")
        mix_remaining = remaining(prices, start, end, switch) if fresh else ""
        item = dict(pivot=e["pivot"], side=e["side"], end=e["end"], mixStatus=e["status"],
                    mixDate=e["switch"], mixLag=e["lag"], mixRemaining=mix_remaining,
                    mixHit=int(e["status"] == "on_time" and e["sharePct"] <= 50),
                    alert="", lag="", status="", remaining="", hit=0, pairedAlert="",
                    pairedLag="", pairedLead="", pairedRemaining="", gainPoints="")
        # La direction déjà prise avant J-7 ne peut plus être anticipée.
        if e["status"] != "already":
            candidates = [(i, a) for i, a in alerts.items() if a["target"] == e["side"]
                          and start - t.EARLY <= i < (switch if fresh else end)]
            for i, a in candidates:
                if i > start + t.LATE or a["pivot"]:
                    continue
                left = remaining(prices, start, end, i)
                hit = int(left >= 50)
                a.update(pivot=e["pivot"], lag=i-start, remaining=left, timely=hit)
                item.update(alert=a["alert"], lag=i-start, remaining=left, status=a["status"], hit=hit)
                break
            for i, a in candidates:
                if fresh and a["status"] == "confirmed" and a["end"] == e["switch"]:
                    left = remaining(prices, start, end, i)
                    item.update(pairedAlert=a["alert"], pairedLag=i-start, pairedLead=switch-i,
                                pairedRemaining=left, gainPoints=round(left - mix_remaining, 3))
                    break
        records.append(item)
    return records


def med(values):
    seq = [v for v in values if v != ""]
    return round(median(seq), 3) if seq else ""


def pct(count, total):
    return round(100 * count / total, 2) if total else ""


def evaluate(events, base, prices, mix, states, episodes, horizon=HORIZON):
    a, b = dec.window(base)
    cutoff = CALENDAR["2023-12-31"] + 1 if base["window"] == "2021-23" else len(mix)
    alerts = {ep["i"]: describe(ep, mix, horizon, cutoff) for ep in episodes if a <= ep["i"] < b}
    paired = match(events, alerts, prices)
    if sum(e["mixHit"] for e in paired) != base["beforeHalf"] or len(paired) != base["legs"]:
        raise ValueError(f"Témoin incorrect {base}")
    valid = [al for al in alerts.values() if al["status"] != "censored"]
    ok = [al for al in valid if al["status"] == "confirmed"]
    relaxed = [al for al in alerts.values() if al["relaxed"] != ""]
    common = [e for e in paired if e["pairedAlert"]]
    near = [e for e in paired if e["alert"]]
    hits = sum(e["hit"] for e in paired)
    both = sum(e["hit"] and e["mixHit"] for e in paired)
    score = dict(horizon=horizon, legs=len(paired), mixTurns=base["switches"], mixHits=base["beforeHalf"],
                 episodes=len(alerts), fragileDaysPct=pct(sum("_fragile" in v for v in states[a:b]), b-a),
                 censored=len(alerts)-len(valid), confirmed=len(ok), false=len(valid)-len(ok),
                 falsePct=pct(len(valid)-len(ok), len(valid)),
                 recovery=sum(al["status"] == "recovery" for al in valid),
                 short=sum(al["status"] == "short" for al in valid),
                 timeout=sum(al["status"] == "timeout" for al in valid),
                 relaxedConfirmed=sum(al["relaxed"] for al in relaxed), relaxedTotal=len(relaxed),
                 lead=med(al["lead"] for al in ok), nearby=len(near), hits=hits,
                 hitsConfirmed=sum(e["hit"] and e["status"] == "confirmed" for e in near),
                 additional=hits-both, union=hits+base["beforeHalf"]-both,
                 nearLag=med(e["lag"] for e in near), nearRemaining=med(e["remaining"] for e in near),
                 pairs=len(common), pairedLead=med(e["pairedLead"] for e in common),
                 pairedLag=med(e["pairedLag"] for e in common), pairedMixLag=med(e["mixLag"] for e in common),
                 pairedRemaining=med(e["pairedRemaining"] for e in common),
                 mixRemaining=med(e["mixRemaining"] for e in common),
                 gainPoints=med(e["gainPoints"] for e in common),
                 F1=round(2 * hits / (len(alerts) + len(paired)), 6))
    return score, paired, alerts

def windows(asset, refs, mix, factor):
    scores, events = w.compare(asset, refs, {"Mix": mix}, factor)
    for base in scores:
        source = base["source"]
        prices = [refs[source][day] for day in t.DAYS]
        legs = [e for e in events if e["source"] == source and e["status"] != "too_short"
                and base["firstPivot"] <= e["pivot"] < base["end"]]
        yield base, legs, prices


def select(grid):
    # La sélection ne voit que les mouvements de la première période.
    def key(cfg):
        r = grid[cfg]
        return (-r["F1"], -r["confirmed"] / max(1, r["episodes"]), r["episodes"], cfg)
    return min(grid, key=key)


def run():
    tables = {n: [] for n in ("scores", "comparison", "pivots", "alerts", "sensitivity", "states", "price")}
    for asset, (up, down, _) in w.PLANS.items():
        raw, mix = w.prepare(asset)
        rows = raw[-len(mix):]
        if [r["date"] for r in rows] != t.DAYS or mix != dual.replay(raw, dual.MIX)[0]:
            raise ValueError(f"Témoin Java non reproduit {asset}")
        refs = w.references(asset)
        frames = list(windows(asset, refs, mix, 1))
        training = next(x for x in frames if x[0]["window"] == "2021-23" and x[0]["source"] == "CoinMetrics")
        grid, series = {}, {}
        data = {(u, d): features(rows, mix, u, d) for u, d in PERIODS}
        for (u, d), threshold, days in product(PERIODS, LIMITS, (1, 2)):
            cfg = Config(u, d, threshold, days)
            series[cfg] = replay(data[u, d], cfg)
            for base, legs, prices in frames:
                score, _, _ = evaluate(legs, base, prices, mix, *series[cfg])
                tables["scores"].append(dict(asset=asset, source=base["source"], window=base["window"],
                                             config=cfg.label(), **score))
                if base == training[0]:
                    grid[cfg] = score
        chosen = select(grid)
        choices = dict(selected=chosen, reference=Config(up, down, .65, 2),
                       simple=chosen._replace(threshold=0), strict=chosen._replace(threshold=.75, days=2))
        tests = frames + list(windows(asset, refs, mix, .8)) + list(windows(asset, refs, mix, 1.2))
        for role, cfg in choices.items():
            f = data[cfg.bull, cfg.bear]
            states, episodes = replay(f, cfg)
            truncated = features(rows[:-365], mix[:-365], cfg.bull, cfg.bear)
            if replay(truncated, cfg)[0] != states[:-365] or any(
                    state.split("_")[0] != ("Bull" if m == 1 else "Bear") for state, m in zip(states, mix)):
                raise ValueError(f"Signal non causal ou Mix altéré {asset} {cfg}")
            if role == "selected":
                for row, state in zip(f, states):
                    tables["states"].append(dict(asset=asset, config=cfg.label(), state=state, **row))
            for base, legs, prices in tests:
                standard = base["thresholdPct"] == t.THRESHOLDS[asset][0]
                ids = dict(asset=asset, source=base["source"], window=base["window"], role=role,
                           config=cfg.label(), thresholdPct=base["thresholdPct"])
                for h in ((14, HORIZON, 45) if standard else (HORIZON,)):
                    score, pivots, alerts = evaluate(legs, base, prices, mix, states, episodes, h)
                    if not standard or h != HORIZON:
                        tables["sensitivity"].append(dict(**ids, **score))
                        continue
                    tables["comparison"].append(dict(**ids, **score))
                    tables["pivots"].extend(dict(**ids, **p) for p in pivots)
                    tables["price"].extend(dict(**ids, **p) for p in audit_prices(rows, mix, base, prices, alerts))
                    for i, al in alerts.items():
                        row = f[i]
                        tables["alerts"].append(dict(**ids, **al, score=round(row["score"], 5),
                            **{k: row[k] for k in ("strength", "prior", "decay", "pressure", "attack")}))
        print(asset, chosen.label())
    for name, table in tables.items():
        t.save("fragility-" + name + ".csv", table)


if __name__ == "__main__":
    run()
