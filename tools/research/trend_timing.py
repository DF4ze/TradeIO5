"""Audit externe des signaux du TrendTimingExportTest. Python 3.10+, sans dépendances.

python tools/research/trend_timing.py --download  # premier passage
python tools/research/trend_timing.py             # réutilise le cache local
"""
import argparse
import csv
import hashlib
import json
import math
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from statistics import median
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[2] / "target" / "trend-timing"
CM = ("https://community-api.coinmetrics.io/v4/timeseries/asset-metrics?"
      "assets=btc,eth,paxg&metrics=PriceUSD&frequency=1d&start_time=2020-01-01&page_size=10000&format=csv")
YF = "https://query1.finance.yahoo.com/v8/finance/chart/{}-USD?range=10y&interval=1d"
THRESHOLDS = {"BTC": (20, 35), "ETH": (25, 45), "PAXG": (6, 11)}
START, END = date(2021, 1, 1), date(2026, 9, 23)
DAYS = [(START + timedelta(days=i)).isoformat() for i in range((END - START).days + 1)]
HISTORY = [(START - timedelta(days=i)).isoformat() for i in range(122, 0, -1)] + DAYS
SUSTAIN = 7
EARLY, LATE = 7, 14


def download(url):
    with urlopen(Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=30) as resp:
        return resp.read()


def refresh():
    cm = download(CM)
    data = {}
    for asset in THRESHOLDS:
        raw = json.loads(download(YF.format(asset)))["chart"]["result"][0]
        if raw["meta"]["symbol"] != asset + "-USD":
            raise ValueError(asset)
        data[asset] = {datetime.fromtimestamp(t, timezone.utc).date().isoformat(): price
                       for t, price in zip(raw["timestamp"], raw["indicators"]["quote"][0]["close"])
                       if price is not None}
    (ROOT / "coinmetrics.csv").write_bytes(cm)
    for asset, series in data.items():
        (ROOT / f"{asset}-yahoo.json").write_text(json.dumps(series), encoding="utf-8")


def rows(path):
    with path.open(encoding="utf-8-sig", newline="") as src:
        return list(csv.DictReader(src))


def save(name, table):
    with (ROOT / name).open("w", encoding="utf-8", newline="") as dest:
        writer = csv.DictWriter(dest, fieldnames=table[0].keys())
        writer.writeheader()
        writer.writerows(table)


def pivots(prices, threshold):
    """Extrêmes confirmés par un retournement. Le dernier extrême ouvert est exclu."""
    low = high = 0
    phase = 0
    for i, value in enumerate(prices):
        if value > prices[high]:
            high = i
        if value < prices[low]:
            low = i
        if phase <= 0 and value >= prices[low] * (1 + threshold):
            yield low, 1, i
            high, phase = i, 1
        elif phase >= 0 and value <= prices[high] * (1 - threshold):
            yield high, -1, i
            low, phase = i, -1


def evaluate(signal, prices, start, end, side):
    """[start,end[. La persistance est un critère d'évaluation ex post."""
    first = next((i for i in range(start, end - SUSTAIN + 1)
                  if all(x == side for x in signal[i:i + SUSTAIN])), None)
    if first is None:
        return dict(status="miss", switch="", lag="", wait="", movePct="", sharePct=100.0)
    turn = first
    while turn > 0 and signal[turn - 1] == side:
        turn -= 1
    lag = turn - start if turn else None
    status = ("already" if lag is None or lag < -EARLY else
              "late" if lag > LATE else "on_time")
    change = prices[first] - prices[start]
    return dict(status=status, switch=DAYS[turn] if turn else "", lag=lag if turn else "",
                wait=first - start, movePct=round(100 * change / prices[start], 3),
                sharePct=round(100 * change / (prices[end] - prices[start]), 3))


def placebo(signal, events):
    """Nombre moyen de pivots à temps en décalant la séquence de 1 à N-1 jours.

    On conserve toutes les durées, sauf au raccord circulaire. Le premier bloc
    déjà présent à l'ouverture du test ne compte jamais comme une bascule.
    """
    n = len(signal)
    loop = signal * 2
    # Pour chaque J0 fictif, chercher la première série de sept jours par sens.
    candidates = {}
    for side in (-1, 1):
        ahead = [None] * n
        starts = [i for i in range(n) if all(x == side for x in loop[i:i + SUSTAIN])]
        for i in starts:
            age = 0
            while age <= EARLY and signal[(i - age - 1) % n] == side:
                age += 1
            for delay in range(LATE + 1):
                j = (i - delay) % n
                if ahead[j] is None or delay < ahead[j][0]:
                    ahead[j] = (delay, age)
        candidates[side] = ahead
    hits = 0
    for e in events:
        day = (date.fromisoformat(e["pivot"]) - START).days
        options = candidates[1 if e["side"] == "Bull" else -1]
        for i, option in enumerate(options):
            if option is None or i == day:
                continue
            delay, age = option
            if age <= EARLY and day + delay > age and delay + SUSTAIN <= e["length"]:
                hits += 1
    return round(hits / (n - 1), 2)


def summary(events, signal, ids):
    changes = [i for i in range(1, len(signal)) if signal[i] != signal[i - 1]]
    short = sum(b - a < 30 for a, b in zip(changes, changes[1:]))
    result = dict(ids, switches=len(changes), shortRuns=short, legs=len(events))
    for label in ("on_time", "late", "already", "miss"):
        result[label] = sum(e["status"] == label for e in events)
    result["timelyBeforeHalf"] = sum(e["status"] == "on_time" and e["sharePct"] <= 50 for e in events)
    result["timelyWithin7"] = sum(e["status"] == "on_time" and e["lag"] <= 7 for e in events)
    result["timelyWithin21"] = sum(e["status"] in ("on_time", "late") and e["lag"] <= 21 for e in events)
    result["timelyPerSwitchPct"] = round(100 * result["on_time"] / len(changes), 2) if changes else ""
    result["shiftedMean"] = placebo(signal, events) if ids["scale"] == "swing" else ""
    # Pénaliser aussi les jours où le signal repart à contresens après une première détection.
    total = sum(e["length"] for e in events)
    result["wrongDaysPct"] = round(100 * sum(e["wrong"] for e in events) / total, 2)
    result["meanSharePct"] = round(sum(e["sharePct"] for e in events) / len(events), 2)
    for side in ("Bull", "Bear"):
        group = [e for e in events if e["side"] == side]
        result[side + "N"] = len(group)
        result[side + "Timely"] = sum(e["status"] == "on_time" for e in group)
        result[side + "Miss"] = sum(e["status"] == "miss" for e in group)
        fresh = [e for e in group if e["status"] in ("on_time", "late")]
        for col in ("lag", "movePct"):
            result[side + "_" + col + "Median"] = round(median(e[col] for e in fresh), 2) if fresh else ""
    return result


def split_scores(signal, events, ids, scores):
    """Seules les jambes déjà confirmées au 31/12/2023 servent au choix."""
    for window, start, stop in [("2021-23", DAYS[0], "2023-12-31"), ("2024+", "2024-01-01", DAYS[-1])]:
        group = [e for e in events if start <= e["pivot"] and e["endConfirmed"] <= stop]
        if not group:
            raise ValueError(f"Aucune jambe complète {window} {ids}")
        a = max(1, DAYS.index(group[0]["pivot"]) - EARLY)
        b = DAYS.index(group[-1]["end"])
        turns = [i for i in range(a, b) if signal[i] != signal[i - 1]]
        timely = [e for e in group if e["status"] == "on_time"]
        hits = sum(e["sharePct"] <= 50 for e in timely)
        record = dict(ids, window=window, firstPivot=group[0]["pivot"], end=group[-1]["end"],
                      legs=len(group), timely=len(timely), beforeHalf=hits,
                      misses=sum(e["status"] == "miss" for e in group),
                      already=sum(e["status"] == "already" for e in group),
                      switches=len(turns), shortRuns=sum(y-x < 30 for x, y in zip(turns, turns[1:])),
                      wrongDaysPct=round(100 * sum(e["wrong"] for e in group) /
                                         sum(e["length"] for e in group), 2),
                      F2=round(5 * hits / (4 * len(group) + len(turns)), 5))
        for side in ("Bull", "Bear"):
            fresh = [e for e in group if e["side"] == side and e["status"] in ("on_time", "late")]
            record[side + "New"] = len(fresh)
            for col in ("lag", "movePct"):
                record[side + "_" + col + "Median"] = round(median(e[col] for e in fresh), 2) if fresh else ""
        scores.append(record)


def compare(signals, source, asset, ref, scale, pct, details, totals, scores):
    values = [ref[day] for day in HISTORY]
    if not all(math.isfinite(x) and x > 0 for x in values):
        raise ValueError((source, asset))
    prices = values[-len(DAYS):]
    offset = len(values) - len(prices)
    pp = list(pivots(values, pct / 100))
    for name, signal in signals.items():
        ids = dict(source=source, asset=asset, scale=scale, thresholdPct=pct, method=name)
        events = []
        for (t, direction, confirmed), (u, _, confirmed_end) in zip(pp, pp[1:]):
            a, b = t - offset, u - offset
            if a < 0:
                continue
            e = dict(ids, pivot=DAYS[a], confirmed=DAYS[confirmed - offset], end=DAYS[b],
                     endConfirmed=DAYS[confirmed_end - offset],
                     side="Bull" if direction == 1 else "Bear", length=b - a,
                     wrong=sum(x != direction for x in signal[a:b]))
            if b - a < SUSTAIN:
                details.append(dict(e, status="too_short", switch="", lag="", wait="", movePct="", sharePct=""))
                continue
            e.update(evaluate(signal, prices, a, b, direction))
            events.append(e)
            details.append(e)
        if events:
            dates = [e["switch"] for e in events if e["status"] == "on_time"]
            if len(set(dates)) != len(dates):
                raise ValueError(f"Bascule comptée deux fois {ids}")
            if totals is not None:
                totals.append(summary(events, signal, ids))
            if scale == "swing":
                split_scores(signal, events, ids, scores)


def run():
    cm = rows(ROOT / "coinmetrics.csv")
    details, totals, checks, scores = [], [], [], []
    for asset, (swing, major) in THRESHOLDS.items():
        local = rows(ROOT / f"{asset}.csv")
        if [r["date"] for r in local] != DAYS:
            raise ValueError(f"{asset} : calendrier local incomplet")
        signals = {k: [int(r[k]) for r in local] for k in list(local[0])[list(local[0]).index("Mix"):]}
        if any(set(s) - {1, -1} for s in signals.values()):
            raise ValueError("Direction absente ou non binaire")
        cm_asset = {r["time"][:10]: float(r["PriceUSD"]) for r in cm
                    if r["asset"] == asset.lower() and r["PriceUSD"]}
        yf = json.loads((ROOT / f"{asset}-yahoo.json").read_text(encoding="utf-8"))
        for source, ref in [("CoinMetrics", cm_asset), ("Yahoo", yf)]:
            diffs = [abs(ref[r["date"]] / float(r["close"]) - 1) * 100 for r in local]
            digest = hashlib.sha256(json.dumps([ref[t] for t in HISTORY]).encode()).hexdigest()
            checks.append(dict(asset=asset, source=source, days=len(diffs),
                               medianAbsPct=round(median(diffs), 4), maxAbsPct=round(max(diffs), 4),
                               over2pct=sum(d > 2 for d in diffs), sha256=digest))
            for scale, pct in [("swing", swing), ("major", major), ("smaller", round(swing * .8, 2)),
                               ("larger", round(swing * 1.2, 2))]:
                compare(signals, source, asset, ref, scale, pct, details, totals, scores)
    for asset in THRESHOLDS:
        candidates = [s for s in scores if s["asset"] == asset and s["source"] == "CoinMetrics"
                      and s["window"] == "2021-23"]
        best = max(candidates, key=lambda x: (x["F2"], -x["wrongDaysPct"], -x["switches"]))
        for s in scores:
            if s["asset"] == asset:
                s["selected"] = s["method"] == best["method"]
    save("selection.csv", scores)
    save("pivots.csv", details)
    save("summary.csv", totals)
    save("sources.csv", checks)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--download", action="store_true", help="Actualiser les deux séries externes")
    args = parser.parse_args()
    if args.download:
        refresh()
    run()
