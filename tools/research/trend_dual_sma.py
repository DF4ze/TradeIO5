"""SMA de passage Bull/Bear et mèches, sans changement du Mix live.

Entrées : TrendTimingExportTest et les deux séries de trend_timing.py.
Lancer depuis la racine avec python -m tools.research.trend_dual_sma.
"""
import json
from itertools import product
from typing import NamedTuple

from tools.research import trend_adaptive as a, trend_timing as t

PERIODS = (30, 50, 75, 100)
MODES = ("CC", "CL", "HC", "HL")  # Bull : close/high ; Bear : close/low
PROFILES = ((1.25, "F1"), (.5, "F1"), (.5, "F2"), (.5, "A5"), (.5, "Asym"))


class Config(NamedTuple):
    bull: int
    bear: int
    mode: str
    width: float
    rule: str

    def label(self):
        return f"{self.bull}-{self.bear}_{self.mode}_{self.width}_{self.rule}"


MIX = Config(100, 100, "CL", 1.25, "F1")


def prepare(asset):
    local, raw = a.inputs(asset)
    history = {r["date"]: r for r in raw}
    rows = t.rows(t.ROOT / f"bands-{asset}.csv")
    for row in rows:
        for key in ["high", "low", "close", "atr"]:
            row[key] = float(row[key])
        row["regression"] = int(row["regression"])
        row["means"] = {p: float(row[f"sma{p}"]) if row[f"sma{p}"] else None for p in PERIODS}
        row["wait"] = {}
        # Pour passer en Bear, mesurer le soutien du Bull par rapport à la
        # SMA de sortie. Réciproquement pour le retour en Bull.
        for p, mean in row["means"].items():
            if mean is None:
                continue
            inputs = dict(history[row["date"]])
            inputs["priceInAtr"] = (row["close"] - mean) / row["atr"] if row["atr"] else 0
            for old in (1, -1):
                for rule in ("A5", "Asym"):
                    row["wait"][p, old, rule] = a.confirmation(inputs, old, rule)[0]
    if [r["date"] for r in rows[-len(t.DAYS):]] != t.DAYS:
        raise ValueError(f"{asset} : calendrier incomplet")
    return rows, [int(r["Mix"]) for r in local]


def decide(close, upper, lower, up, down, hold=False):
    if up and down:
        if hold and upper < lower:
            return 0
        # Centre des deux seuils. Identique à la SMA dans le cas symétrique.
        return 1 if close >= (upper + lower) / 2 else -1
    return 1 if up else -1 if down else 0


def replay(rows, cfg, hold=False):
    current = last_reg = sma = count = 0
    signal, conflicts, switches = [], [], []
    hi = "high" if cfg.mode[0] == "H" else "close"
    lo = "low" if cfg.mode[1] == "L" else "close"
    ref = f"ref{cfg.bull}{cfg.mode}" if cfg.bull == cfg.bear and (cfg.width, cfg.rule) == PROFILES[0] else None
    for row in rows:
        reg = row["regression"]
        before, old = sma, current
        bull, bear = row["means"][cfg.bull], row["means"][cfg.bear]
        overlap = dual = False
        if bull is not None and bear is not None:
            width = cfg.width * row["atr"]
            upper, lower = bull + width, bear - width
            up, down = row[hi] > upper, row[lo] < lower
            overlap, dual = upper < lower, up and down
            want = decide(row["close"], upper, lower, up, down, hold)
            count = count + 1 if want and want != sma else 0
            if count:
                if not sma or cfg.rule == "F1":
                    delay = 1
                elif cfg.rule == "F2":
                    delay = 2
                else:
                    delay = row["wait"][cfg.bear if sma == 1 else cfg.bull, sma, cfg.rule]
                if count >= delay:
                    sma, count = want, 0
        # Priorité et mémoire des directions décisives de TrendMixCalculator.
        if reg and reg != last_reg:
            current = reg
        elif sma and (not reg or sma != before):
            current = sma
        if reg:
            last_reg = reg
            current = current or reg
        if ref and row[ref] and int(row[ref]) != current:
            raise ValueError(f"Écart Java {ref} {row['date']}")
        if row["date"] >= t.DAYS[0]:
            signal.append(current)
            conflicts.append(int(overlap and dual))
            switches.append(int(dual and overlap and old != current))
    return signal, conflicts, switches


def analyse(asset, references, configurations, traces, full=False):
    metrics, events, totals = [], [], []
    signals = {name: tr[0] for name, tr in traces.items()}
    for source, prices in references.items():
        t.compare(signals, source, asset, prices, "swing", t.THRESHOLDS[asset][0],
                  events, totals if full else None, metrics)
    for m in metrics:
        name = m["method"]
        cfg = configurations[name]
        start = max(1, t.DAYS.index(m["firstPivot"]) - t.EARLY)
        stop = t.DAYS.index(m["end"])
        _, conflict, changes = traces[name]
        m.update(cfg._asdict(), dualOverlapDays=sum(conflict[start:stop]),
                 dualOverlapChanges=sum(changes[start:stop]))
    return metrics, events, totals


def select(metrics, configs):
    train = {r["method"]: r for r in metrics if r["source"] == "CoinMetrics" and r["window"] == "2021-23"}

    def best(predicate):
        def rank(c):
            x = train[c.label()]
            return (-x["F2"], x["wrongDaysPct"], x["switches"], c)
        return min((c for c in configs.values() if predicate(c)), key=rank)

    def standard(c):
        return (c.width, c.rule) == PROFILES[0]

    return {
        "Mix": MIX,
        "distinctLow": best(lambda c: standard(c) and c.bull != c.bear and c.mode == "CL"),
        "distinct": best(lambda c: standard(c) and c.bull != c.bear),
        "equal": best(lambda c: standard(c) and c.bull == c.bear),
        "adaptiveDistinct": best(lambda c: c.rule in a.ADAPT and c.bull != c.bear),
        "adaptiveEqual": best(lambda c: c.rule in a.ADAPT and c.bull == c.bear),
        "anyDistinct": best(lambda c: c.bull != c.bear),
        "anyEqual": best(lambda c: c.bull == c.bear),
    }


def wick_events(asset, rows, traces, cfg, start, stop):
    """Un seul extrême différent de CC. Confirmation du prix jusqu'à J+14.

    Exclure les bascules où CC est déjà dans le même sens. Un retour du
    Mix avant la confirmation du prix met fin à l'observation.
    """
    bars = rows[-len(t.DAYS):]
    closes = traces[cfg._replace(mode="CC").label()][0]
    for mode, direction in (("HC", 1), ("CL", -1)):
        name = cfg._replace(mode=mode).label()
        signal = traces[name][0]
        period = cfg.bull if direction == 1 else cfg.bear
        extreme = "high" if direction == 1 else "low"

        def distance(day, key):
            bar = bars[day]
            return direction * (bar[key] - bar["means"][period]) - cfg.width * bar["atr"]

        for i in range(start, stop):
            if signal[i] != direction or signal[i - 1] == direction or closes[i] == direction:
                continue
            if distance(i, extreme) <= 0 or distance(i, "close") > 0:
                continue
            status, lag = "unconfirmed", ""
            for j in range(i + 1, i + 15):
                if j >= len(bars):
                    status = "incomplete"
                    break
                if signal[j] != direction:
                    status, lag = "reverted", j - i
                    break
                if distance(j, "close") > 0:
                    status, lag = "confirmed", j - i
                    break
            yield dict(asset=asset, method=name, date=t.DAYS[i], side="Bull" if direction == 1 else "Bear",
                       status=status, days=lag)


def run():
    cm = t.rows(t.ROOT / "coinmetrics.csv")
    comparison, grid, pairs, complete, wicks, matched = [], [], [], [], [], []
    for asset in t.THRESHOLDS:
        prices = {"CoinMetrics": {r["time"][:10]: float(r["PriceUSD"]) for r in cm
                                 if r["asset"] == asset.lower() and r["PriceUSD"]},
                  "Yahoo": json.loads((t.ROOT / f"{asset}-yahoo.json").read_text(encoding="utf-8"))}
        rows, base = prepare(asset)
        traces, configs = {}, {}
        for up, down, mode, profile in product(PERIODS, PERIODS, MODES, PROFILES):
            cfg = Config(up, down, mode, *profile)
            trace = replay(rows, cfg)
            if set(trace[0]) - {-1, 1} or len(trace[0]) != len(t.DAYS):
                raise ValueError(cfg)
            if cfg == MIX and trace[0] != base:
                raise ValueError("Mix de référence non reproduit")
            configs[cfg.label()], traces[cfg.label()] = cfg, trace
        metrics, _, _ = analyse(asset, prices, configs, traces)
        grid.extend(metrics)
        choices = select(metrics, configs)
        # Rejouer chaque paire retenue en ne modifiant que les extrêmes utilisés.
        checks = {}
        for role, cfg in choices.items():
            checks[role] = cfg.label()
            for mode in MODES:
                checks[role + "-" + mode] = cfg._replace(mode=mode).label()
            for p in (cfg.bull, cfg.bear):
                checks[role + "-both" + str(p)] = cfg._replace(bull=p, bear=p).label()
            if cfg.bull != cfg.bear:
                reverse = cfg._replace(bull=cfg.bear, bear=cfg.bull)
                checks[role + "-reverse"] = reverse.label()
                hold = cfg.label() + "_hold"
                configs[hold] = cfg
                traces[hold] = replay(rows, cfg, hold=True)
                checks[role + "-hold"] = hold
        subset = {name: traces[name] for name in sorted(set(checks.values()))}
        for name, trace in subset.items():
            if replay(rows[:-365], configs[name], hold=name.endswith("_hold"))[0] != trace[0][:-365]:
                raise ValueError(f"Signal modifié par le futur {name}")
        scored, events, totals = analyse(asset, prices, configs, subset, full=True)
        recent = next(r for r in scored if r["source"] == "CoinMetrics" and r["window"] == "2024+")
        start = max(1, t.DAYS.index(recent["firstPivot"]) - t.EARLY)
        stop = t.DAYS.index(recent["end"])
        for cfg in (MIX, choices["distinct"]):
            wicks.extend(wick_events(asset, rows, traces, cfg, start, stop))
        by_method = {(e["method"], e["pivot"]): e for e in events if e["source"] == "CoinMetrics"
                     and e["pivot"] >= "2024-01-01" and e["status"] != "too_short"}
        for date in sorted({d for _, d in by_method}):
            item = dict(asset=asset, pivot=date, side=by_method[MIX.label(), date]["side"])
            for role in ("Mix", "distinct", "distinct-CC", "distinct-CL", "distinct-HC", "distinct-HL", "equal"):
                event = by_method[checks[role], date]
                for key in ("method", "status", "switch", "lag", "movePct", "sharePct"):
                    item[role + "_" + key] = event[key]
                item[role + "_hit"] = int(event["status"] == "on_time" and event["sharePct"] <= 50)
            matched.append(item)
        for role, name in checks.items():
            comparison.extend(dict(role=role, **r) for r in scored if r["method"] == name)
        pairs.extend(events)
        complete.extend(totals)
        print(asset, {k: v.label() for k, v in choices.items()})
    for key, values in [("comparison", comparison), ("grid", grid), ("pivots", pairs), ("summary", complete),
                        ("wicks", wicks), ("matched", matched)]:
        t.save("dual-sma-" + key + ".csv", values)


if __name__ == "__main__":
    run()
