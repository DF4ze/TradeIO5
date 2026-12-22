"""Sélection chronologique des réglages Trend avec Rainbow, par actif."""
import csv
import subprocess
import sys
from pathlib import Path
from statistics import median

from tools.research import rainbow_bands as bands, rainbow_economic as eco, rainbow_economic_setup as setup
from tools.research.rainbow_funded_daily import day_of
from tools.research import trend_timing as timing

ROOT=Path("target/rainbow-per-asset-calibration")
REFERENCE="0504eb08"
TREND_TEST=Path("src/test/java/fr/ses10doigts/tradeIO5/service/tree/trend/CalibrationMix.java")
FILES=("CalibrationSignalReplay","CalibrationEngine","RainbowPerAssetCalibrationTest")
ASSETS={"BTC":"ONE","ETH":"ONE","PAXG":"KRA","SOL":"BIT","XRP":"XRV","TAO":"OKX"}
SWITCH=frozenset(("BTC","ETH","SOL"))
HIST=(("2025-02-01","2025-06-30"),("2025-07-01","2025-12-31"),("2026-01-01","2026-09-23"))
HOLD=("2026-09-24","2026-12-20")
BASES={"BTC":"G75_125_125_2_W","ETH":"G100_125_175_1_W","PAXG":"PaxgGuard",
       "SOL":"Native","XRP":"Native","TAO":"Native"}
GRID=[f"G{s}_{d}_{u}_{c}_{w}" for s in (50,75,100,125)
      for d,u in ((75,75),(125,125),(175,175),(250,250),(340,340),(125,175),(125,225))
      for c in (1,2) for w in ("W","C")]


def committed(path):
    return subprocess.check_output(["git","show",f"{REFERENCE}:{path}"]).decode("utf-8")


def inputs():
    old=Path("target/rainbow-funded-daily")
    for a in ASSETS:
        if a in ("BTC","ETH","PAXG","SOL"):
            src=old/f"d1_{a}.csv"
            (ROOT/f"d1_{a}.csv").write_bytes(src.read_bytes())
        else:
            with (ROOT/f"native-{a}.csv").open(newline="") as file:
                native=list(csv.reader(file))
            with Path(f"tools/rainbow-replay/data-bench/d1_{a}.csv").open(newline="") as file:
                before=[r[:5] for r in csv.reader(file) if int(r[0])<int(native[0][0])]
            rows=before+native
            assert all(int(b[0])-int(c[0])==86400000 for c,b in zip(rows,rows[1:]))
            with (ROOT/f"d1_{a}.csv").open("w",newline="") as file:
                csv.writer(file).writerows(rows)
    with (old/"bands.csv").open(newline="") as src,(ROOT/"paxg-guard.csv").open("w",newline="") as out:
        csv.writer(out).writerows((d,r) for a,m,d,r in csv.reader(src) if (a,m)==("PAXG","Guard"))


def generate(runner=None):
    src=Path("src/main/java")/setup.PACKAGE
    rep=bands.replace
    sig=committed((src/"LinkSignalReplay.java").as_posix()).replace("LinkSignalReplay",FILES[0])
    sig=rep(sig,"this.regime = regimes(cfg);","this.regime = RainbowPerAssetCalibrationTest.regimes(cfg);")
    engine=committed((src/"MultiLinkReplayEngine.java").as_posix()).replace("MultiLinkReplayEngine",FILES[1])
    engine=engine.replace("LinkSignalReplay",FILES[0])
    engine=rep(engine,"SizingCore.decide(asset, p.demand(), tradable, ledger,",
               "RainbowPerAssetCalibrationTest.size(asset, p, tradable, ledger,")
    trend=committed("src/main/java/fr/ses10doigts/tradeIO5/service/tree/trend/TrendMixCalculator.java").replace("TrendMixCalculator","CalibrationMix")
    info="Params p) {\n        int n = candles.size();"
    trend=rep(trend,info,"Params p, double down, double up) {\n        int n = candles.size();")
    trend=rep(trend,"sma[i] - p.atrMultiplier() * atr[i]","sma[i] - down * atr[i]")
    trend=rep(trend,"sma[i] + p.atrMultiplier() * atr[i]","sma[i] + up * atr[i]")
    if runner is None:
        runner=Path("tools/research/PerAssetCalibrationTest.java.in").read_text(encoding="utf-8")
    setup.write(TREND_TEST,trend)
    for name,source in zip(FILES,(sig,engine,runner)):
        setup.write(setup.TEST/(name+".java"),source)


def jobs():
    with (ROOT/"jobs.csv").open("w",newline="") as out:
        w=csv.writer(out)
        for a,v in ASSETS.items():
            for method in dict.fromkeys(("Mix","Native",BASES[a],*GRID)):
                for start,end in HIST:
                    w.writerow((v,a,start,end,1000,method,0))


def prepare():
    inputs()
    generate()
    jobs()


def clean():
    for path in (TREND_TEST,*(setup.TEST/(f+".java") for f in FILES)):
        setup.write(path)


def market_series(tao_file="d1_TAO.csv"):
    prices={}
    for asset in ASSETS:
        with (ROOT/(tao_file if asset=="TAO" else f"d1_{asset}.csv")).open(newline="") as file:
            prices[asset]={day_of(r[0]):float(r[4]) for r in csv.reader(file)}
    return prices


def legs(prices, asset, start, end):
    amplitude={"BTC":.20,"ETH":.25,"PAXG":.06,"SOL":.25,"XRP":.25,"TAO":.25}[asset]
    dates=[d for d in prices if start<=d<=end]
    observed=[prices[d] for d in dates]
    pivots=list(timing.pivots(observed,amplitude))
    return [(dates[p],dates[q],side,amplitude) for (p,side,_),(q,_,_) in zip(pivots,pivots[1:]) if q-p>=7]


def analyze(stage, tao_file="d1_TAO.csv"):
    eco.ROOT=ROOT
    raw,events=eco.compute(stage+"-path")
    runs=eco.enrich(raw,events)
    prices=market_series(tao_file)
    by_event={}
    for e in events:
        by_event.setdefault(eco.key(e),[]).append(e)
    ends={eco.key(r):r["end"] for r in runs}
    mkt={}
    event_rows=[]
    for group,records in eco.groupby(eco.read(stage+"-path"),eco.key):
        _,assets,start,_,_=group
        by_day={}
        for r in records:
            by_day.setdefault(r["asset"],{})[r["day"]]=r
        moments=[]
        for a,path in by_day.items():
            definition=(a,start,ends[group])
            if definition not in mkt:
                mkt[definition]=legs(prices[a],*definition)
            for p,q,side,amplitude in mkt[definition]:
                days=[d for d in path if p<=d<q]
                goal="Bull" if side==1 else "Bear"
                first=next((d for i,d in enumerate(days) if i+7<=len(days)
                        and all(path[k]["set"]==goal for k in days[i:i+7])),"")
                sale=next((d for d in days if path[d]["kind"]=="exit" and float(path[d]["delta"])<0),"") if side==-1 else ""
                def share(d):
                    return max(0.,min(1.,(prices[a][d]-prices[a][p])/(prices[a][q]-prices[a][p]))) if d else 1.
                record=dict(zip(eco.KEYS,group),asset=a,side=goal,pivot=p,endPivot=q,threshold=amplitude,
                            movePct=100*(prices[a][q]/prices[a][p]-1),confirmed=first,lag=days.index(first) if first else "",
                            lostShare=share(first),sale=sale,saleLag=days.index(sale) if sale else "",
                            bagAtPivot=float(path[days[0]]["before"]) if days else "")
                moments.append(record)
                event_rows.append(eco.rounded(record))
        mkt[group]=moments
    for r in runs:
        group=eco.key(r)
        es=by_event.get(group,[])
        fast=[e for e in es if e["bearDays"]!="" and int(e["bearDays"])<30 and int(e["availableDays"])>=30]
        r["fastSales"]=len(fast)
        for h in (30,60):
            ds=[float(e[f"delta{h}"]) for e in fast if e[f"delta{h}"]!=""]
            r[f"false{h}"]=sum(x<0 for x in ds)
            r[f"falseCost{h}"]=round(sum(-x for x in ds if x<0),6)
        for side in ("Bear","Bull"):
            values=[e["lostShare"] for e in mkt[group] if e["side"]==side]
            r["legs"+side]=len(values)
            r["lost"+side]=round(sum(values),6)
    eco.write(stage+"-results",runs)
    if event_rows:
        eco.write(stage+"-market-timing",event_rows)
    print(stage,len(runs),"scénarios",len(events),"sorties",len(event_rows),"repères de prix",flush=True)
    return runs


def select(runs, phase):
    chosen=[]; table=[]
    calibration_dates=dict(HIST)
    for asset,venue in ASSETS.items():
        by={}
        for r in runs:
            if r["assets"]==asset and r["venue"]==venue:
                by.setdefault(r["method"],{})[r["start"]]=r
        native=by["Native"]
        stats={}
        for method,path in by.items():
            assert {d:r["end"] for d,r in path.items()}==calibration_dates,(asset,method)
            avg=lambda k:sum(float(r[k]) for r in path.values())/len(path)
            add=lambda k:sum(float(r[k]) for r in path.values())
            change=lambda k:sum(float(r[k])-float(native[d][k]) for d,r in path.items())/len(path)
            worst=max(float(r["maxDD"])-float(native[d]["maxDD"]) for d,r in path.items())
            stats[method]={"asset":asset,"method":method,"gain":avg("returnPct"),"drawdown":avg("maxDD"),
                           "gainVsNative":change("returnPct"),"worstDrawdownDelta":worst,
                           "shortRuns":add("shortRuns"),"fastSales":add("fastSales"),
                           "false60":add("false60"),"falseCost60":add("falseCost60"),"cost60":add("grossLoss60"),
                           "lostBear":add("lostBear")/add("legsBear") if add("legsBear") else 0,
                           "lostBull":add("lostBull")/add("legsBull") if add("legsBull") else 0}
            ok=worst<=1. and change("returnPct")>=-1.
            if asset in SWITCH:
                ok=ok and add("fastSales")<=sum(int(native[d]["fastSales"]) for d in native)+1
            stats[method]["admissible"]=int(ok)
        eligible=[r for r in stats.values() if r["admissible"]]
        weights={"gain":(-1,.25),"drawdown":(1,.30),"lostBear":(1,.20),"lostBull":(1,.05),
                 ("falseCost60" if phase=="finalists" else "fastSales"):(1,.20)} if asset in SWITCH else {
                     "gain":(-1,.40),"drawdown":(1,.35),"shortRuns":(1,.10),"lostBear":(1,.10),"lostBull":(1,.05)}
        for r in eligible:
            r["score"]=sum(w*sum(s[k]*sign<r[k]*sign-1e-10 for s in eligible)/max(1,len(eligible)-1)
                           for k,(sign,w) in weights.items())
        ordered=sorted(eligible,key=lambda r:(r["score"],r["drawdown"],-r["gain"],r["method"]))
        for r in stats.values():
            r.setdefault("score","")
            table.append(eco.rounded(r))
        if phase=="jobs":
            short=[r["method"] for r in ordered[:6]]
            short.extend((max(eligible,key=lambda r:r["gain"])["method"],
                          min(eligible,key=lambda r:r["drawdown"])["method"],
                          min(eligible,key=lambda r:r["lostBear"])["method"]))
            chosen.append((asset,list(dict.fromkeys(["Mix","Native",BASES[asset],*short]))))
        else:
            chosen.append((asset,ordered[0]["method"]))
    eco.write(phase+"-ranking",table)
    return chosen


def shortlist():
    chosen=select(analyze("jobs"),"jobs")
    with (ROOT/"finalists.csv").open("w",newline="") as file:
        w=csv.writer(file)
        for a,methods in chosen:
            for m in methods:
                for start,end in HIST:
                    w.writerow((ASSETS[a],a,start,end,1000,m,1))
    print("Finalistes",chosen,flush=True)


def freeze():
    chosen=dict(select(analyze("finalists"),"finalists"))
    eco.ROOT=ROOT
    eco.write("selection",[{ "asset":a,"method":m,"venue":ASSETS[a]} for a,m in chosen.items()])
    with (ROOT/"holdout.csv").open("w",newline="") as file:
        w=csv.writer(file)
        for a,m in chosen.items():
            for candidate in dict.fromkeys(("Mix","Native",BASES[a],m)):
                w.writerow((ASSETS[a],a,*HOLD,1000,candidate,1))
                if a in ("BTC","ETH"):
                    w.writerow(("REV",a,*HOLD,1000,candidate,1))
        for venue in ("ONE","REV"):
            for method in dict.fromkeys(("Mix",BASES["BTC"]+":"+BASES["ETH"],chosen["BTC"]+":"+chosen["ETH"])):
                w.writerow((venue,"BTC-ETH",*HOLD,2000,method,1))
    print("Sélection figée",chosen,flush=True)


def stress_jobs():
    eco.ROOT=ROOT
    states={r["asset"]:r["method"] for r in eco.read("selection")}
    with (ROOT/"stress.csv").open("w",newline="") as file:
        w=csv.writer(file)
        for a in ("BTC","ETH","PAXG","XRP"):
            for candidate in dict.fromkeys(("Mix","Native",BASES[a],states[a])):
                for start,end in (("2021-01-01","2023-12-31"),("2024-01-01","2024-12-31")):
                    w.writerow((ASSETS[a],a,start,end,1000,candidate,1))


def decline_observations():
    eco.ROOT=ROOT
    prices=market_series()
    out=[]
    for group,records in eco.groupby(eco.read("holdout-path"),eco.key):
        venue,assets,start,cash,method=group
        path={}
        for r in records:
            path.setdefault(r["asset"],{})[r["day"]]=r
        for a,by_day in path.items():
            days=list(by_day)
            peak=max(range(len(days)),key=lambda i:prices[a][days[i]])
            trough=min(range(peak,len(days)),key=lambda i:prices[a][days[i]])
            if trough==peak:
                continue
            first=next((i for i in range(peak,trough-6) if
                        all(by_day[d]["set"]=="Bear" for d in days[i:i+7])),None)
            sale=next((i for i in range(peak,trough+1) if by_day[days[i]]["kind"]=="exit" and
                       float(by_day[days[i]]["delta"])<0),None)
            peak_price=prices[a][days[peak]]
            trough_price=prices[a][days[trough]]
            out.append(eco.rounded(dict(zip(eco.KEYS,group)) | dict(asset=a,peak=days[peak],trough=days[trough],
                dropPct=100*(trough_price/peak_price-1),bear=days[first] if first is not None else "",
                bearLag=first-peak if first is not None else "",sale=days[sale] if sale is not None else "",
                saleLag=sale-peak if sale is not None else "",
                remaining=100*(prices[a][days[sale]]-trough_price)/(peak_price-trough_price) if sale is not None else "")))
    eco.write("holdout-observed-declines",out)


def finish():
    analyze("holdout")
    decline_observations()


if __name__=="__main__":
    {"prepare":prepare,"shortlist":shortlist,"freeze":freeze,"finish":finish,
     "stress":stress_jobs,"finish-stress":lambda:analyze("stress"),"clean":clean}[sys.argv[1]]()
