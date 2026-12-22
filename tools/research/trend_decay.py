"""Force avant l'attaque, érosion et pression. Après trend_wick_alert, hors ligne."""
from itertools import product
from statistics import mean
from typing import NamedTuple

from tools.research import trend_wick_alert as w, trend_dual_sma as d, trend_timing as t

BASES = ("Mix", "previous", "immediate", "closes", "primary", "distance", "halfBand", "fixed1")
HORIZONS = (5, 10, 20)
RULES = ("price", "time", "fast")


def before_attack(rows, alert, start, side, period, horizon):
    """Les clôtures adverses consécutives avant la mèche font partie de l'attaque."""
    first = alert
    while first > start:
        row = rows[first - 1]
        if side * (row["close"] - row["means"][period]) <= 0:
            break
        first -= 1
    begin = max(start, first - horizon)
    if first == begin:
        # Le régime a déjà démarré du mauvais côté de cette SMA.
        return first, 0, None
    prior = mean(r["dailyStrength"][side, period] for r in rows[begin:first])
    return first, first - begin, prior


class Policy(NamedTuple):
    horizon: int
    rule: str
    variant: str = "full"

    def label(self):
        return f"{self.rule}_{self.horizon}_{self.variant}"

    def __call__(self, rows, i, start, side, period, entry):
        first, length, prior = before_attack(rows, entry["index"], start, side, period, self.horizon)
        strength, pressure = rows[i]["support"][side, period]
        # Perte ramenée à cinq jours depuis le centre de la fenêtre antérieure.
        elapsed = i - first + (length + 1) / 2
        decay = w.a.clip(5 * (prior - strength) / elapsed) if length else 0
        support = (prior + strength) / 2 if length else strength
        if self.variant == "current":
            support, decay = strength, 0
        elif self.variant == "noDecay":
            decay = 0
        elif self.variant == "noPressure":
            pressure = 0
        elif self.variant == "noMemory":
            support = strength
        elif self.variant != "full":
            raise ValueError(self.variant)
        # Reprendre les poids de R5 et D5 pour une comparaison emboîtée.
        resistance = (1 - decay) * (1 - pressure)
        if self.rule == "time":
            wait = w.required("R5", support, 1 - resistance)
            level = 0.
        else:
            wait = 0 if self.rule == "fast" and i == entry["index"] and decay + pressure >= 1 else 1
            level = (.5 + .5 * support) * resistance
        if i == entry["index"]:
            entry.update(attack=rows[first]["date"], history=length, prior=round(prior, 5) if length else "",
                         decay=round(decay, 5), initialAtr=round(1.25 * level, 5))
        return wait, level


def baselines(asset, rows, reference):
    """Contrôler chaque témoin sur les deux fenêtres et les deux sources."""
    lookup = {(r["role"], r["source"], r["window"]): r
              for r in t.rows(t.ROOT / "wick-alert-comparison.csv") if r["asset"] == asset}
    signals = {}
    for role in BASES:
        name = lookup[role, "CoinMetrics", "2024+"]["method"]
        periods, mode, suffix = name.split("_", 2)
        up, down = map(int, periods.split("-"))
        if suffix.startswith("alert"):
            signals[role] = w.replay(rows, up, down, mode, suffix[5:])[0]
        else:
            signals[role] = d.replay(rows, d.Config(up, down, mode, 1.25, "F1"))[0]
    if signals["Mix"] != reference:
        raise ValueError(f"Écart Mix Java {asset}")
    return signals, lookup


def verify_baselines(lookup, scores):
    for r in scores:
        if r["method"] not in BASES:
            continue
        ref = lookup[r["method"], r["source"], r["window"]]
        if any(str(v) != ref[k] for k, v in r.items() if k != "method"):
            raise ValueError(f"Témoin non reproduit {r}")


def window(row):
    return max(1, t.DAYS.index(row["firstPivot"]) - t.EARLY), t.DAYS.index(row["end"])


def compare_days(row, signal, other):
    a, b = window(row)
    return sum(x != y for x, y in zip(signal[a:b], other[a:b]))


def early_threshold(variant, audit=None):
    """Seuil sur clôture dès la traversée de la moyenne, sans mèche requise."""
    def level(rows, i, start, side, period):
        if variant == "fixed":
            return .5
        entry = dict(index=i)
        fraction = Policy(10, "price", variant)(rows, i, start, side, period, entry)[1]
        if audit is not None:
            row = rows[i]
            force, pressure = row["support"][side, period]
            difference = side * (row["close"] - row["means"][period])
            audit.append(dict(date=row["date"], side="Bull" if side == 1 else "Bear",
                              force=round(force, 5), pressure=round(pressure, 5),
                              distanceAtr=round(difference / row["atr"], 5) if row["atr"] else "",
                              accepted=int(difference > 1.25 * row["atr"] * fraction), **entry))
        return fraction
    return level


def collect(asset, roles, scores, signals, logs, events, tables):
    for role, name in roles.items():
        for r in scores:
            if r["method"] != name:
                continue
            entries = w.outcomes(logs.get(name, []), r)
            tables["comparison"].append(dict(
                role=role, **r, vsPriceDays=compare_days(r, signals[name], signals["distance"]),
                vsTimeDays=compare_days(r, signals[name], signals["primary"]),
                vsFullDays=compare_days(r, signals[name], signals[roles["full"]])))
            if r["source"] == "CoinMetrics" and r["window"] == "2024+":
                for e in entries:
                    audit = w.audit(e, signals[name], signals["closes"], r["end"])
                    tables["alerts"].append(dict(asset=asset, role=role, method=name, **e, **audit))

    by_date = {(e["method"], e["pivot"]): e for e in events if e["source"] == "CoinMetrics"
               and e["pivot"] >= "2024-01-01" and e["status"] != "too_short"}
    for date in sorted({p for _, p in by_date}):
        item = dict(asset=asset, pivot=date, side=by_date["Mix", date]["side"])
        for role, name in roles.items():
            event = by_date[name, date]
            for key in ("method", "status", "switch", "lag", "movePct", "sharePct", "wrong"):
                item[role + "_" + key] = event[key]
            item[role + "_hit"] = int(event["status"] == "on_time" and event["sharePct"] <= 50)
        tables["matched"].append(item)


def run():
    tables = {n: [] for n in ("scores", "comparison", "matched", "alerts", "sensitivity", "early")}
    for asset, plan in w.PLANS.items():
        rows, reference = w.prepare(asset)
        refs = w.references(asset)
        signals, lookup = baselines(asset, rows, reference)
        logs = {}
        candidates = [Policy(n, rule) for n, rule in product(HORIZONS, RULES)]
        for p in candidates:
            for variant in ("full", "noDecay", "noPressure", "noMemory", "current"):
                policy = p._replace(variant=variant)
                name = policy.label()
                signal, logs[name] = w.replay(rows, *plan, "D5", policy)
                if len(signal) != len(t.DAYS) or set(signal) != {-1, 1}:
                    raise ValueError(name)
                if variant == "current" and p.rule in ("price", "time"):
                    if signal != signals["primary" if p.rule == "time" else "distance"]:
                        raise ValueError(f"Écart avec la règle sans mémoire {asset} {name}")
                if w.replay(rows[:-365], *plan, "D5", policy)[0] != signal[:-365]:
                    raise ValueError(f"Signal modifié par le futur {asset} {name}")
                signals[name] = signal

        early, audit = {}, []
        for variant in ("full", "current", "fixed", "noDecay", "noPressure"):
            name = "early_" + variant
            early[name] = name
            level = early_threshold(variant, audit if variant == "full" else None)
            signals[name] = w.replay(rows, *plan, "D5", early=level)[0]
            if w.replay(rows[:-365], *plan, "D5", early=early_threshold(variant))[0] != signals[name][:-365]:
                raise ValueError(f"Signal modifié par le futur {asset} {name}")
        scores, events = w.compare(asset, refs, signals)
        verify_baselines(lookup, scores)
        a, b = window(next(r for r in scores if r["window"] == "2024+" and r["source"] == "CoinMetrics"))
        for e in audit:
            if t.DAYS[a] <= e["date"] < t.DAYS[b]:
                j = t.DAYS.index(e["date"])
                signal = signals["early_full"]
                tables["early"].append(dict(asset=asset, **e, mixChanged=int(signal[j] != signal[j - 1]),
                                             regime=signal[j], withoutDecay=signals["early_noDecay"][j],
                                             withoutHistory=signals["early_current"][j]))
        tables["scores"].extend(scores)
        chosen = w.pick(scores, [p.label() for p in candidates])
        selected = next(p for p in candidates if p.label() == chosen)
        roles = {name: name for name in BASES}
        roles.update(early)
        roles.update(full=Policy(10, "price").label(), time=Policy(10, "time").label(),
                     fast=Policy(10, "fast").label(), selected=chosen)
        for variant in ("noDecay", "noPressure", "noMemory", "current"):
            roles[variant] = Policy(10, "price", variant).label()
            roles["selected_" + variant] = selected._replace(variant=variant).label()
        collect(asset, roles, scores, signals, logs, events, tables)
        for factor in (.8, 1.2):
            subset = {name: signals[name] for name in sorted(set(roles.values()))}
            sensitivity, _ = w.compare(asset, refs, subset, factor)
            tables["sensitivity"].extend(dict(role=role, **r) for role, name in roles.items()
                                         for r in sensitivity if r["method"] == name)
        print(asset, chosen)
    for name, table in tables.items():
        t.save("decay-" + name + ".csv", table)


if __name__ == "__main__":
    run()
