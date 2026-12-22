"""Recalibre les six actifs avec liquidation Bear et rachat Bull forcés."""

import csv
import json
import shutil
from datetime import date
from pathlib import Path
from statistics import median
from urllib.parse import urlencode
from urllib.request import urlopen

from tools.research import rainbow_economic as eco, rainbow_per_asset_calibration as cal
from tools.research.rainbow_bands import replace

ROOT = Path("target/rainbow-forced-switch")
ORIGINAL = cal.ROOT
DAY = 86_400_000
EPOCH = date(1970, 1, 1)
END = cal.HOLD[1]
BINANCE = "https://data-api.binance.vision/api/v3/klines"
TAO_USDT = "d1_TAO_binance_usdt.csv"
TAO_OKX = "d1_TAO_previous.csv"
FINAL_STAGES = ("holdout", "stress", "continuous", "current", "off", "tao-usdt", "tao-okx", "tao-binance")


def stock_rows(name, rows):
    with (ROOT / name).open("w", newline="", encoding="utf-8") as file:
        csv.writer(file).writerows(rows)


def binance_rows(symbol):
    end = (date.fromisoformat(END) - EPOCH).days * DAY
    cache = ROOT / f"binance-{symbol}-1d.json"
    if not cache.exists():
        query = urlencode(dict(symbol=symbol, interval="1d", startTime=0, endTime=end + DAY - 1, limit=1000))
        with urlopen(f"{BINANCE}?{query}", timeout=30) as response:
            data = json.load(response)
        cache.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="utf-8")
    rows = json.loads(cache.read_text(encoding="utf-8"))
    assert 500 < len(rows) < 1000 and rows[-1][0] == end
    for i, row in enumerate(rows):
        ts, o, h, low, c = row[:5]
        assert ts == rows[0][0] + i * DAY and row[6] == ts + DAY - 1
        o, h, low, c = map(float, (o, h, low, c))
        assert 0 < low <= min(o, c) <= max(o, c) <= h
    return [r[:5] for r in rows]


def setup_inputs():
    for a in cal.ASSETS:
        name = f"d1_{a}.csv"
        shutil.copyfile(ORIGINAL / name, ROOT / (TAO_OKX if a == "TAO" else name))
    shutil.copyfile(ORIGINAL / "paxg-guard.csv", ROOT / "paxg-guard.csv")
    shutil.copyfile(ORIGINAL / "selection.csv", ROOT / "previous-selection.csv")
    shutil.copyfile(ORIGINAL / "presets.csv", ROOT / "presets-current.csv")
    with (ROOT / "presets-current.csv").open(newline="", encoding="utf-8") as file:
        header, *rows = csv.reader(file)
    for mode in ("forced", "off"):
        variants = [header]
        for src in rows:
            row = src.copy()
            bull = int(row[1]) % 2 == 1
            row[20] = str(int(mode == "forced" and not bull))
            row[22] = "20.0" if mode == "forced" and bull else "0.0"
            variants.append(row)
        stock_rows(f"presets-{mode}.csv", variants)
    usdt = binance_rows("TAOUSDT")[1:]
    usdc = binance_rows("TAOUSDC")[1:]
    stock_rows(TAO_USDT, usdt)
    stock_rows("d1_TAO_binance_usdc.csv", usdc)
    # La première bougie de chaque cotation est partielle. L'USDT sert à l'amorce.
    prefix = [r for r in usdt if r[0] < usdc[0][0]]
    assert prefix[-1][0] + DAY == usdc[0][0]
    stock_rows("d1_TAO.csv", prefix + usdc)


def generate():
    runner = Path("tools/research/PerAssetCalibrationTest.java.in").read_text(encoding="utf-8")
    runner = replace(runner, "target/rainbow-per-asset-calibration", ROOT.as_posix())
    runner = replace(runner, "static void load() throws IOException {", """static void load(String stage) throws IOException {
        DATA.clear(); DS.clear(); SETS.clear(); BTC.clear(); GUARD.clear(); CACHE.clear(); labels.clear();
        String preset = switch (stage) {
            case "current", "off" -> stage;
            default -> "forced";
        };
        String tao = switch (stage) {
            case "tao-usdt" -> "d1_TAO_binance_usdt.csv";
            case "tao-okx" -> "d1_TAO_previous.csv";
            default -> "d1_TAO.csv";
        };""")
    runner = replace(runner, 'ROOT.resolve("presets.csv")', 'ROOT.resolve("presets-"+preset+".csv")')
    runner = replace(runner, 'ROOT.resolve("d1_"+a+".csv")', 'ROOT.resolve(a.equals("TAO") ? tao : "d1_"+a+".csv")')
    start = runner.index("    @Test void bench()")
    end = runner.index("        try(PrintWriter out=", start)
    runner = runner[:start] + """    @Test void bench() throws Exception {
        for (String stage : Files.readAllLines(ROOT.resolve("stages.txt"))) {
            load(stage);
            replay(stage);
        }
    }

    void replay(String stage) throws Exception {
""" + runner[end:]
    cal.generate(runner)


def activate(*stages):
    (ROOT / "stages.txt").write_text("\n".join(stages) + "\n", encoding="utf-8")


def configure():
    cal.ROOT = eco.ROOT = ROOT
    cal.SWITCH = frozenset(cal.ASSETS)


def prepare():
    ROOT.mkdir(parents=True, exist_ok=True)
    setup_inputs()
    generate()
    cal.jobs()
    activate("jobs")


def method_map(name):
    return {r["asset"]: r["method"] for r in eco.read(name)}


def comparisons(asset, selected, previous):
    return tuple(dict.fromkeys(("Mix", "Native", cal.BASES[asset], previous[asset], selected[asset])))


def shortlist():
    provisional = cal.select(cal.analyze("jobs"), "jobs")
    previous = method_map("previous-selection")
    stock_rows("finalists.csv", ((cal.ASSETS[a], a, start, end, 1000, m, 1)
                for a, methods in provisional for m in dict.fromkeys((*methods, previous[a])) for start, end in cal.HIST))
    activate("finalists")


def freeze():
    selected = dict(cal.select(cal.analyze("finalists"), "finalists"))
    eco.write("selection", [dict(asset=a, method=m, venue=cal.ASSETS[a]) for a, m in selected.items()])
    previous = method_map("previous-selection")
    holdout, stress, continuous, controls, tao_compare = [], [], [], [], []
    full = cal.HIST[0][0], END
    for a, venue in cal.ASSETS.items():
        for m in comparisons(a, selected, previous):
            prefix = venue, a
            suffix = 1000, m, 1
            holdout.append((*prefix, *cal.HOLD, *suffix))
            continuous.append((*prefix, *full, *suffix))
            if m in ("Mix", "Native", selected[a]):
                controls.extend((*prefix, *block, *suffix) for block in (*cal.HIST, cal.HOLD))
            periods = {"SOL": (("2024-12-01", "2025-01-31"),), "TAO": (("2024-11-24", "2025-01-31"),)}
            broad = (("2021-01-01", "2023-12-31"), ("2024-01-01", "2024-12-31"))
            stress.extend((*prefix, *block, *suffix) for block in periods.get(a, broad))
            if a == "TAO":
                tao_compare.append((*prefix, "2026-07-01", END, *suffix))
            if a in ("BTC", "ETH"):
                holdout.append(("REV", a, *cal.HOLD, *suffix))
    for venue in ("ONE", "REV"):
        shared = dict.fromkeys(("Mix", ":".join(cal.BASES[a] for a in ("BTC", "ETH")),
                                ":".join(previous[a] for a in ("BTC", "ETH")),
                                ":".join(selected[a] for a in ("BTC", "ETH"))))
        for m in shared:
            holdout.append((venue, "BTC-ETH", *cal.HOLD, 2000, m, 1))
            continuous.append((venue, "BTC-ETH", *full, 2000, m, 1))
    for stage, rows in zip(FINAL_STAGES, (holdout, stress, continuous, controls, controls,
                        [s for s in continuous + holdout if s[1] == "TAO"] + tao_compare, tao_compare, tao_compare)):
        stock_rows(stage + ".csv", rows)
    activate(*FINAL_STAGES)
    print("Sélection figée", selected, flush=True)


def summarize():
    selections = method_map("selection")
    result = []
    for stage in ("finalists", *FINAL_STAGES):
        records = list(eco.read(stage + "-results"))
        timings = list(eco.read(stage + "-market-timing"))
        for a, picked in selections.items():
            venue = cal.ASSETS[a]
            sample = [r for r in records if r["assets"] == a and r["venue"] == venue]
            if not sample:
                continue
            if stage == "tao-usdt":
                groups = [[r for r in sample if r["start"] == s] for s in dict.fromkeys(r["start"] for r in sample)]
            else:
                groups = [sample]
            for group in groups:
                mix_keys = {eco.key(r) for r in group if r["method"] == "Mix"}
                mix_sales = {(r["start"], r["pivot"]): int(r["saleLag"]) for r in timings
                             if eco.key(r) in mix_keys and r["side"] == "Bear" and r["saleLag"]}
                for label, m in (("Mix", "Mix"), ("Sélection", picked)):
                    by = [r for r in group if r["method"] == m]
                    keys = {eco.key(r) for r in by}
                    bear = [r for r in timings if eco.key(r) in keys and r["side"] == "Bear"]
                    lags = [int(r["saleLag"]) for r in bear if r["saleLag"]]
                    paired = [(mix_sales[(r["start"], r["pivot"])] - int(r["saleLag"])) for r in bear
                              if r["saleLag"] and (r["start"], r["pivot"]) in mix_sales]
                    avg = lambda field: sum(float(r[field]) for r in by) / len(by)
                    total = lambda field: sum(float(r[field]) for r in by)
                    result.append(eco.rounded(dict(asset=a, stage=stage, type=label, method=m, runs=len(by),
                        first=min(r["start"] for r in by), last=max(r["end"] for r in by),
                        returnPct=avg("returnPct"), maxDD=avg("maxDD"), cost=total("cost"), exits=total("exits"),
                        rebuys=total("rebuys"), n60=total("n60"), false60=total("false60"),
                        falseCost60=total("falseCost60"), grossLoss60=total("grossLoss60"),
                        bearLegs=len(bear), bearLegsWithSale=len(lags), saleLagMedian=median(lags) if lags else "",
                        bearSalesPaired=len(paired), saleDaysEarlierVsMix=median(paired) if paired else "",
                        bearMovementPassed=100 * sum(float(r["lostShare"]) for r in bear) / len(bear) if bear else "")))
    eco.write("synthese", result)


def finish():
    for stage in FINAL_STAGES:
        source = {"tao-usdt": TAO_USDT, "tao-okx": TAO_OKX}.get(stage, "d1_TAO.csv")
        cal.analyze(stage, source)
    cal.decline_observations()
    summarize()


if __name__ == "__main__":
    import sys

    configure()
    {"prepare": prepare, "shortlist": shortlist, "freeze": freeze, "finish": finish, "clean": cal.clean}[sys.argv[1]]()
