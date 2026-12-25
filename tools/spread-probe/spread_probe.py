#!/usr/bin/env python3
"""Relève spread + slippage des carnets publics (aucune clé, aucun ordre).
  spread_probe.py           un relevé -> data/spread.csv (à planifier toutes les 5 min)
  spread_probe.py report    médiane / p90 du coût total (frais taker inclus)
"""
import csv, json, sys, statistics, time, urllib.error, urllib.request
from datetime import datetime, timezone
from pathlib import Path

CSV = Path(__file__).parent / "data" / "spread.csv"
ASSETS = ["XRP", "BTC", "ETH", "SOL"]
AMOUNTS = [10, 1000]  # USDC, achat
DEPTH = 50
URLS = {
    "OKX": "https://eea.okx.com/api/v5/market/books?instId={m}&sz=%d" % DEPTH,
    "REVOLUT_X": "https://revx.revolut.com/api/2.0/public/order-book/{m}?limit=%d&region=EEA" % DEPTH,
    "BITVAVO": "https://api.bitvavo.com/v2/{m}/book?depth=%d" % DEPTH,
}
# Frais taker (%) relevés en base prod le 25/12/2026 : (défaut, exceptions par actif)
FEES = {"OKX": (0.20, {}), "REVOLUT_X": (0.09, {}), "BITVAVO": (0.25, {"BTC": 0.05, "ETH": 0.05, "SOL": 0.05})}


def level(x):
    if isinstance(x, list):
        return float(x[0]), float(x[1])
    return float(x.get("p") or x.get("price")), float(x.get("q") or x.get("quantity") or x.get("amount"))


def fetch(exchange, asset):
    req = urllib.request.Request(URLS[exchange].format(m=asset + "-USDC"), headers={"User-Agent": "spread-probe"})
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=15) as r:
                data = json.load(r)
            break
        except urllib.error.HTTPError as e:
            if e.code != 429 or attempt == 3:
                raise
            time.sleep(3 * (attempt + 1))
    if isinstance(data.get("data"), list):
        data = data["data"][0]
    elif isinstance(data.get("data"), dict):
        data = data["data"]
    bids = sorted(map(level, data["bids"]), reverse=True)
    asks = sorted(map(level, data["asks"]))
    return bids[0][0], asks


def slippage(asks, amount):
    left, got = amount, 0.0
    for price, qty in asks:
        take = min(left, price * qty)
        got += take / price
        left -= take
        if left <= 1e-9:
            return (amount / got / asks[0][0] - 1) * 100
    return None


def sample():
    CSV.parent.mkdir(exist_ok=True)
    new = not CSV.exists()
    with CSV.open("a", newline="") as f:
        w = csv.writer(f)
        if new:
            w.writerow(["ts", "exchange", "asset", "amount", "half_spread_pct", "slippage_pct", "error"])
        for asset in ASSETS:
            for ex in URLS:
                ts = datetime.now(timezone.utc).isoformat(timespec="seconds")
                try:
                    if ex == "REVOLUT_X":
                        time.sleep(2)  # limite de débit publique
                    bid, asks = fetch(ex, asset)
                    ask = asks[0][0]
                    half = (ask - bid) / (ask + bid) * 100
                    for amount in AMOUNTS:
                        s = slippage(asks, amount)
                        w.writerow([ts, ex, asset, amount, f"{half:.6f}", "" if s is None else f"{s:.6f}", "" if s is not None else "depth"])
                except Exception as e:
                    w.writerow([ts, ex, asset, "", "", "", str(e)[:120]])


def report():
    costs, errors = {}, {}
    with CSV.open() as f:
        for r in csv.DictReader(f):
            if r["error"]:
                errors[r["exchange"], r["asset"]] = errors.get((r["exchange"], r["asset"]), 0) + 1
                continue
            default, per_asset = FEES[r["exchange"]]
            total = per_asset.get(r["asset"], default) + float(r["half_spread_pct"]) + float(r["slippage_pct"])
            costs.setdefault((r["asset"], int(r["amount"]), r["exchange"]), []).append(total)
    print(f"{'actif':5} {'USDC':>5} {'exchange':10} {'n':>5} {'médiane %':>9} {'p90 %':>7}")
    for key in sorted(costs, key=lambda k: (k[0], k[1], statistics.median(costs[k]))):
        v = sorted(costs[key])
        print(f"{key[0]:5} {key[1]:5} {key[2]:10} {len(v):5} {statistics.median(v):9.3f} {v[int(0.9 * (len(v) - 1))]:7.3f}")
    if errors:
        print("erreurs :", errors)


if __name__ == "__main__":
    report() if sys.argv[1:] == ["report"] else sample()
