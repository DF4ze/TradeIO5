"""Rejeu des candidats figés à la clôture D1, avec positions et cash commun."""
import csv
import shutil
import sys
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from statistics import median

from tools.research import rainbow_bands as bands, rainbow_bull_confirmation as confirm
from tools.research import rainbow_bull_reentry as reentry, rainbow_bull_risk as risk
from tools.research import rainbow_economic as eco, rainbow_economic_setup as setup
from tools.research import trend_decay as decay, trend_timing as timing, trend_wick_alert as features

ROOT = Path("target/rainbow-funded-daily")
DCA_TEST = Path("src/test/java/fr/ses10doigts/tradeIO5/service/dca/atr")
FILES = ("FundedSignalReplay","FundedReplayEngine","RainbowFundedDailyTest")
EXPORT = DCA_TEST / "FundedTimingExportTest.java"
SOL_EXPORT = DCA_TEST / "FundedSolExportTest.java"
OLD_LAST = "2026-09-23"
NEW_START = "2026-09-24"
LAST = "2026-12-20"
CANDIDATE = {"BTC":"S75@Bull2", "ETH":"Asym125", "PAXG":"Guard", "SOL":"LiveSOL"}
INITIAL_SOL = "2025-02-01"
VENUES = {"ONE":("BTC","ETH","BTC-ETH"),"REV":("BTC","ETH","BTC-ETH"),
          "KRA":("PAXG",),"BIT":("SOL",)}


def export_inputs():
    ROOT.mkdir(parents=True,exist_ok=True)
    for asset in CANDIDATE:
        before = (risk.ROOT/"d1_SOL.csv" if asset=="SOL" else Path(f"tools/rainbow-replay/data/d1_{asset}.csv"))
        with before.open(newline="") as src, (ROOT/f"extension-{asset}.csv").open(newline="") as tail:
            rows = {r[0]:r for r in csv.reader(src) if day_of(r[0])<=OLD_LAST}
            new = list(csv.reader(tail))
            assert len(new)==88 and day_of(new[0][0])==NEW_START and day_of(new[-1][0])==LAST
            rows.update({r[0]:r for r in new})
        keys=sorted(rows,key=int)
        assert all(int(b)-int(a)==86400000 for a,b in zip(keys,keys[1:]))
        with (ROOT/f"d1_{asset}.csv").open("w",newline="") as out:
            csv.writer(out).writerows(rows[k] for k in keys)
    template = (DCA_TEST/"TrendTimingExportTest.java").read_text(encoding="utf-8")
    template = template.replace("class TrendTimingExportTest", "class FundedTimingExportTest")
    template = template.replace('Path.of("tools/rainbow-replay/data")', 'Path.of("target/rainbow-funded-daily")')
    template = template.replace('Path.of("target/trend-timing")', 'Path.of("target/rainbow-funded-daily")')
    template = template.replace("LocalDate.of(2026, 9, 23)", "LocalDate.of(2026, 12, 20)")
    setup.write(EXPORT,template)
    sol = Path("tools/research/SolBullRiskExportTest.java.in").read_text(encoding="utf-8")
    sol = sol.replace("SolBullRiskExportTest","FundedSolExportTest")
    sol = sol.replace("target/rainbow-bull-risk","target/rainbow-funded-daily").replace("assertEquals(805,data.size())","assertEquals(893,data.size())")
    setup.write(SOL_EXPORT,sol)


def day_of(epoch_ms):
    return datetime.fromtimestamp(int(epoch_ms)/1000,timezone.utc).date().isoformat()


def write_trends():
    timing.ROOT=ROOT
    timing.END=date.fromisoformat(LAST)
    timing.DAYS=[(timing.START+timedelta(days=i)).isoformat() for i in range((timing.END-timing.START).days+1)]
    timing.HISTORY=timing.HISTORY[:122]+timing.DAYS
    archived=confirm.timelines()
    with (ROOT/"bands.csv").open("w",newline="") as out, (ROOT/"bull.csv").open("w",newline="") as bfile, (ROOT/"strength.csv").open("w",newline="") as sfile:
        w=csv.writer(out)
        wb=csv.writer(bfile)
        ws=csv.writer(sfile)
        for a,(up,down,_) in features.PLANS.items():
            observations,mix=features.prepare(a)
            obs=observations[-len(mix):]
            assert len(mix)==len(timing.DAYS)
            w.writerows((a,"Mix",d,state) for d,state in zip(timing.DAYS,mix,strict=True))
            if a=="BTC":
                sma=[(d,r) for _,_,d,r,*_ in bands.replay(observations,a,"S75")]
                state=list(risk.gate([(d,r,0.) for d,r in sma],"Bull2"))
                cand={d:r for d,r,*_ in state}
            else:
                cand={d:r for _,_,d,r,*_ in bands.replay(observations,a,CANDIDATE[a])}
            assert all(cand[d]==r for d,r in archived[a,CANDIDATE[a]].items()),a
            w.writerows((a,CANDIDATE[a],d,r) for d,r in cand.items())
            begin=0
            for i,row in enumerate(obs):
                old=mix[i-1] if i else mix[i]
                if i>1 and mix[i-2]!=old:
                    begin=i-1
                side=-old
                p=up if side==1 else down
                _,level=decay.Policy(10,"price")(obs,i,begin,side,p,{"index":i})
                force,_=row["support"][side,p]
                distance=side*(row["close"]-row["means"][p])/row["atr"]
                strength=side*(1-level)*min(1.,max(0.,distance/1.25)) if distance>0 else old*force
                ws.writerow((a,row["date"],strength,mix[i]))
                force,pressure=row["support"][1,100]
                wb.writerow((a,row["date"],row["close"],row["atr"],row["means"][100],force,pressure))
        with (risk.ROOT/"strength.csv").open(newline="") as src:
            old_eco={tuple(r[:2]):r[2:] for r in csv.reader(src) if r[0]!="SOL"}
        sfile.flush()
        with (ROOT/"strength.csv").open(newline="") as check:
            for a,d,score,mix in csv.reader(check):
                if d<=OLD_LAST:
                    s,x=old_eco[a,d]
                    assert int(x)==int(mix) and abs(float(s)-float(score))<1e-12,(a,d)
        with (risk.ROOT/"sol-signals.csv").open(newline="") as src:
            prior_sol={r["day"]:r for r in csv.DictReader(src)}
        with (ROOT/"sol-signals.csv").open(newline="") as src:
            for r in csv.DictReader(src):
                if r["day"]<=OLD_LAST:
                    old=prior_sol[r["day"]]
                    assert r["mixGame"]==old["mixGame"] and r["solGame"]==old["solGame"],r["day"]
                w.writerow(("SOL","Mix",r["day"],r["mixGame"]))
                w.writerow(("SOL","LiveSOL",r["day"],r["solGame"]))
                ws.writerow(("SOL",r["day"],0,r["mixGame"]))
                wb.writerow(("SOL",*(r[k] for k in ("day","close","atr","sma","force","risk"))))


def generate():
    paths=[setup.TEST/(c+".java") for c in risk.FILES]
    if any(p.exists() for p in paths):
        raise FileExistsError("Fichiers temporaires du banc précédent présents.")
    try:
        risk.generate()
        generated=[p.read_text(encoding="utf-8").split("\n",1)[1] for p in paths]
    finally:
        for path in paths:
            setup.write(path)
    rep=bands.replace
    for name,source in zip(FILES,generated):
        for old,new in zip(risk.FILES,FILES):
            source=source.replace(old,new)
        source=source.replace("target/rainbow-bull-risk","target/rainbow-funded-daily")
        if name==FILES[-1]:
            source=rep(source,'LocalDate.parse("2026-09-23")','LocalDate.parse("2026-12-20")')
            source=rep(source,'static List<MarketData> loadSol()','static List<MarketData> loadCandles(String asset)')
            source=rep(source,'ROOT.resolve("d1_SOL.csv")', 'ROOT.resolve("d1_"+asset+".csv")')
            source=rep(source,'.pair("SOL-USDC")','.pair(asset+"-USDC")')
            source=rep(source,'assertEquals(805,result.size());','assertFalse(result.isEmpty());')
            source=rep(source,'(a.equals("SOL")?loadSol():SimulationFixtures.csv(a)).stream()', 'loadCandles(a).stream()')
            source=rep(source,'        StudyEngine.Input input() {'.replace("StudyEngine",FILES[1]),
                       '        '+FILES[1]+'''.Input input() {
            double invested=investment;
            double initialCash=cash*(1-invested);''')
            source=rep(source,'asset,1L,(int)id,100.0,null),cfg,0));',
                       '''asset,1L,(int)id,100.0,null),cfg,
                        cash*invested*(assets.equals("BTC-ETH")?(asset.equals("BTC")?2.0/3:1.0/3):1.0)
                        /DS.get(asset).close(i-1)));''')
            source=rep(source,f'new {FILES[1]}.Input(links,cash,',f'new {FILES[1]}.Input(links,initialCash,')
            source=rep(source,'    static void execute(Scenario sc,String name,PrintWriter out,PrintWriter cf,boolean counter) {',
                       '''    static double investment;
    static void execute(Scenario sc,String name,PrintWriter out,PrintWriter cf,boolean counter) {
        String[] policy=name.split("~");
        String methodName=policy[0];
        investment=Double.parseDouble(policy[1])/100;
        assertTrue(investment>0 && investment<1);''')
            source=rep(source,'String[] parts=name.split(":");','String[] parts=methodName.split(":");')
            source=source.replace('if(name.equals("Mix"))','if(methodName.equals("Mix"))')
        setup.write(setup.TEST/(name+".java"),source)


def jobs():
    with (ROOT/"jobs.csv").open("w",newline="") as out:
        writer=csv.writer(out)
        for venue,portfolios in VENUES.items():
            for assets in portfolios:
                methods=["Mix",":".join(CANDIDATE[a] for a in assets.split("-"))]
                historical=[("2021-01-01","2023-12-31"),("2024-01-01",OLD_LAST)]
                if assets=="SOL":
                    historical=[(INITIAL_SOL,OLD_LAST)]
                elif assets=="BTC-ETH":
                    historical+=[("2022-01-01",OLD_LAST),("2023-01-01",OLD_LAST),
                                 ("2024-07-01",OLD_LAST),("2025-01-01",OLD_LAST)]
                for start,end in historical+[(NEW_START,LAST),("2026-10-01",LAST),("2026-11-01",LAST)]:
                    allocs=(15,30,50) if assets=="BTC-ETH" and start in ("2024-01-01",NEW_START) else (30,)
                    for allocation in allocs:
                        for method in methods:
                            budget=2000 if assets=="BTC-ETH" else 1000
                            writer.writerow((venue,assets,start,end,budget,f"{method}~{allocation}",1))


def prepare():
    shutil.copyfile(risk.ROOT/"presets.csv",ROOT/"presets.csv")
    write_trends()
    generate()
    jobs()


def clean():
    for path in (EXPORT,SOL_EXPORT,*(setup.TEST/(n+".java") for n in FILES)):
        setup.write(path)


def aggregate_sales():
    eco.ROOT=ROOT
    runs=list(eco.read("detail-results"))
    lookup={}
    for e in eco.read("detail-events"):
        lookup.setdefault(eco.key(e),[]).append(e)
    records=[]
    for r in runs:
        assert r["method"].endswith(("~15","~30","~50"))
        portfolio_events=lookup.get(eco.key(r),[])
        for asset in r["assets"].split("-"):
            events=[e for e in portfolio_events if e["asset"]==asset]
            record={k:r[k] for k in (*eco.KEYS,"end")}
            record.update(asset=asset,executed=len(events))
            for days in (30,60,90):
                observed=[e for e in events if e[f"delta{days}"]!=""]
                fast=[e for e in observed if e["bearDays"]!="" and int(e["bearDays"])<30]
                adverse=[-float(e[f"delta{days}"]) for e in observed if float(e[f"delta{days}"])<0]
                false=[-float(e[f"delta{days}"]) for e in fast if float(e[f"delta{days}"])<0]
                record.update({f"observed{days}":len(observed), f"costly{days}":len(adverse),
                    f"grossLoss{days}":sum(adverse),f"fast{days}":len(fast),f"false{days}":len(false),
                    f"falseLoss{days}":sum(false)})
            records.append(eco.rounded(record))
    eco.write("sales-by-asset",records)


def price_data():
    prices={}
    for asset in CANDIDATE:
        with (ROOT/f"d1_{asset}.csv").open(newline="") as src:
            prices[asset]={day_of(r[0]):float(r[4]) for r in csv.reader(src)}
    return prices


def major_legs(prices):
    # Nouvelle fenêtre seulement. Un mouvement sans creux confirmé est absent.
    out=[]
    levels={"BTC":(.15,.20,.35),"ETH":(.15,.25,.45),"PAXG":(.04,.06,.11),"SOL":(.15,.25,.45)}
    for asset,series in prices.items():
        dates=[d for d in series if d>="2026-07-01"]
        values=[series[d] for d in dates]
        for amplitude in levels[asset]:
            swings=list(timing.pivots(values,amplitude))
            for (p,side,_),(q,_,q_confirmed) in zip(swings,swings[1:]):
                if side!=-1 or dates[p]<NEW_START:
                    continue
                out.append((asset,"daily",f"{amplitude*100:.0f}%",dates[p],dates[q],dates[q_confirmed]))
    return out


def compare_timing():
    eco.ROOT=ROOT
    prices=price_data()
    external={a:features.references(a) for a in ("BTC","ETH","PAXG")}
    old_legs=[(r["asset"],r["source"],r["scale"],r["pivot"],r["end"],r["endConfirmed"])
              for r in timing.rows(timing.ROOT/"pivots.csv")
              if r["side"]=="Bear" and r["method"]=="Mix" and r["scale"] in ("major","swing")
              and "2024-01-01"<=r["pivot"]<=OLD_LAST and r["status"]!="too_short"]
    legs=old_legs+major_legs(prices)
    out=[]
    for _,rows in eco.groupby(eco.read("detail"),eco.key):
        path=list(rows)
        meta=path[0]
        if meta["start"] not in ("2024-01-01",NEW_START) or not meta["method"].endswith("~30"):
            continue
        for asset,source,scale,peak,trough,known in legs:
            if asset not in meta["assets"].split("-") or not meta["start"]<=peak<=trough<=path[-1]["day"]:
                continue
            if (source=="daily") != (meta["start"]==NEW_START):
                continue
            days=[r for r in path if r["asset"]==asset and peak<=r["day"]<trough]
            if not days:
                continue
            first=next((r["day"] for i,r in enumerate(days) if i+7<=len(days) and all(q["set"]=="Bear" for q in days[i:i+7])),"")
            sale=next((r for r in days if r["kind"]=="exit" and float(r["delta"])<0),None)
            p=prices[asset] if source=="daily" else external[asset][source]
            sale_day=sale["day"] if sale else ""
            def lag(d):
                return (date.fromisoformat(d)-date.fromisoformat(peak)).days if d else ""
            def left(d):
                return 100*(p[d]-p[trough])/(p[peak]-p[trough]) if d else ""
            row={k:meta[k] for k in eco.KEYS}
            row.update(asset=asset,source=source,scale=scale,peak=peak,trough=trough,troughConfirmed=known,
                       dropPct=100*(p[trough]/p[peak]-1),bear=first,bearLag=lag(first),bearRemaining=left(first),
                       sale=sale_day,saleLag=lag(sale_day),saleRemaining=left(sale_day),
                       saleNet=float(sale["cashDelta"]) if sale else "",hadBagAtPeak=int(float(days[0]["before"])>0))
            out.append(eco.rounded(row))
    eco.write("bear-timing",out)


def finish():
    reentry.ROOT=ROOT
    reentry.summarize("detail")
    aggregate_sales()
    compare_timing()
    held_out_switches()


def held_out_switches():
    eco.ROOT=ROOT
    changes=[]
    for _,rows in eco.groupby(eco.read("detail"),eco.key):
        previous={}
        for r in rows:
            if r["start"]!=NEW_START or not r["method"].endswith("~30"):
                continue
            asset=r["asset"]
            before=previous.get(asset)
            previous[asset]=r["set"]
            if before is not None and before!=r["set"]:
                changes.append({k:r[k] for k in (*eco.KEYS,"asset","day","set","before","delta","cashDelta","price","kind")})
    eco.write("held-out-switches",changes)


if __name__=="__main__":
    {"export":export_inputs,"prepare":prepare,"finish":finish,"clean":clean}[sys.argv[1]]()
