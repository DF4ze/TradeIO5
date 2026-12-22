"""Solidité du retour Bull après une liquidation exécutée dans le rejeu Rainbow."""
import csv
import shutil
import sys
from pathlib import Path
from tools.research import rainbow_bands as bands, rainbow_economic as eco
from tools.research import rainbow_economic_setup as setup, trend_wick_alert as signals

ROOT = Path("target/rainbow-bull-reentry")
LAST = bands.LAST
FILES = ("ReentrySignalReplay", "ReentryEngine", "RainbowBullReentryTest")
RULES = ("None", "Half", "Wait3", "Wait7", "Age", "Strength", "Risk", "Quality", "Confirm", "Scale", "Both")


def prepare():
    ROOT.mkdir(exist_ok=True, parents=True)
    if (ROOT/"checks.csv").exists():
        raise FileExistsError("Préparer un dossier de résultats neuf avant de recommencer.")
    for name in ("bands.csv", "presets.csv", "strength.csv"):
        shutil.copyfile(bands.ROOT/name, ROOT/name)
    with (ROOT/"bull.csv").open("w", newline="") as file:
        w = csv.writer(file)
        for asset, period in (("BTC", 75), ("ETH", 100), ("PAXG", 75)):
            rows, mix = signals.prepare(asset)
            for row in rows[-len(mix):]:
                force, risk = row["support"][1,100]
                w.writerow([asset,row["date"],row["close"],row["atr"],row["means"][period],force,risk])
    generate()
    jobs("jobs", False)


def jobs(name, robustness):
    with (ROOT/(name+".csv")).open("w", newline="") as file:
        w = csv.writer(file)
        for venue in ("ONE", "REV", "KRA"):
            for asset in (("PAXG",) if venue=="KRA" else ("BTC","ETH","BTC-ETH")):
                baselines, candidate = {
                    "BTC": (("Mix","S75","Wide"),"S75"),
                    "ETH": (("Mix","SlowRebuy","Fast","Asym125"),"Asym125"),
                    "BTC-ETH": (("Mix","S75:SlowRebuy","Wide:Fast","S75:Asym125"),"S75:Asym125"),
                    "PAXG": (("Mix","S75","Guard"),"Guard"),
                }[asset]
                methods = list(baselines)
                rules = ("Half","Wait3","Age","Quality","Confirm","Scale","Both") if robustness else RULES
                if asset == "PAXG":
                    methods.append("Guard@Both")
                else:
                    for rule in rules:
                        methods.append(":".join(f"{m}@{rule}" for m in candidate.split(":")))
                        if not robustness:
                            methods.append(":".join(f"Mix@{rule}" for m in candidate.split(":")))
                        if asset=="BTC-ETH" and rule in ("Half","Age","Quality","Confirm","Scale","Both"):
                            methods.extend([f"S75@{rule}:Asym125",f"S75:Asym125@{rule}"])
                dates = [(d, LAST) for d in bands.STARTS] if robustness else [
                    ("2021-01-01","2023-12-31"),("2024-01-01",LAST)]
                for method in dict.fromkeys(methods):
                    for start,end in dates:
                        for cash in ((500,1000,2000) if robustness and start=="2024-01-01" else (1000,)):
                            if robustness and start=="2024-01-01" and cash==1000:
                                continue
                            w.writerow([venue,asset,start,end,cash*len(asset.split("-")),method,int(not robustness)])


def generate():
    paths = (bands.SIGNAL,bands.ENGINE,bands.RUNNER)
    if any(path.exists() for path in paths):
        raise FileExistsError("Les fichiers de rejeu ATR temporaires existent déjà.")
    try:
        bands.generate()
        generated = [p.read_text(encoding="utf-8").split("\n",1)[1] for p in paths]
    finally:
        bands.clean()
    signal, engine, runner = [
        s.replace("RainbowBandsTest", FILES[2]).replace("BandSignalReplay",FILES[0])
         .replace("BandEngine",FILES[1]).replace("target/rainbow-bands","target/rainbow-bull-reentry")
        for s in generated]
    rep = bands.replace
    engine = rep(engine, "                signals.add(new SignalDay", """                RainbowBullReentryTest.observe(asset, p, t[0]);
                signals.add(new SignalDay""")
    runner = rep(runner,"    static SizingCore.Decision size(",
        Path("tools/research/RainbowBullReentry.java.in").read_text(encoding="utf-8")+"\n    static SizingCore.Decision size(")
    runner = rep(runner,"        return SizingCore.decide(asset, d, tradable, ledger, modulation, ret);",
                         "        return SizingCore.decide(asset, reentry(asset,p,d,tradable), tradable, ledger, modulation, ret);")
    runner = rep(runner,"    static void load() throws Exception {","    static void load() throws Exception {\n        loadBull();")
    runner = rep(runner,"            String labelMethod=parts[Math.min(k++,parts.length-1)];", """            String[] variant=parts[Math.min(k++,parts.length-1)].split("@");
            String labelMethod=variant[0];
            rules.put(a,variant.length==2?variant[1]:"Reference");""")
    runner = rep(runner,"        var result=ReentryEngine.run(input);", """        var result=run(input);
        var orders=Map.copyOf(attempts);""")
    runner = rep(runner,'String kind=sig.switchSell()?"exit":sig.switchRebuyPct()>0?"rebuy":"regular";',
                      '''var info=orders.get(new Key(r.asset(),r.day()));
            String kind=sig.switchSell()?"exit":info!=null?"rebuy":"regular";''')
    runner = rep(runner,'+SCORES.get(r.asset()).get(r.day()));','+SCORES.get(r.asset()).get(r.day())+","+(info==null?",,,,,,":info.csv()));')
    runner = rep(runner,"            if(counter && sig.switchSell() && trade.qtyDelta() < 0) {", """            boolean sale=sig.switchSell() && trade.qtyDelta()<0;
            boolean purchase=info!=null && trade.qtyDelta()>0 && info.age()>=0;
            if(counter && (sale || purchase)) {
                omitPurchase=purchase;""")
    runner = rep(runner,"                var replay=ReentryEngine.run(alt.input());","                var replay=run(alt.input());")
    runner = rep(runner,"                assertEquals(r.qtyBefore(),replay.walletDays().get(ix).qty().get(r.asset()),1e-9);",
              "                assertEquals(r.qtyBefore(),replay.walletDays().get(ix).qty().get(r.asset()),1e-9);")
    runner = rep(runner,'cf.println(label+r.asset()+","+r.day()+","+(j-ix)', '(purchase?buyCf:cf).println(label+r.asset()+","+r.day()+","+(j-ix)')
    runner = rep(runner,'PrintWriter cf=new PrintWriter(Files.newBufferedWriter(ROOT.resolve(stage+"-cf.csv")))) {',
        '''PrintWriter cf=new PrintWriter(Files.newBufferedWriter(ROOT.resolve(stage+"-cf.csv")));
            PrintWriter purchases=new PrintWriter(Files.newBufferedWriter(ROOT.resolve(stage+"-buy-cf.csv")))) {
            buyCf=purchases;''')
    runner = rep(runner,'kind,action,block,score");','kind,action,block,score,age,bullDays,rebAtr,force,risk,percent,signalDay");')
    runner = rep(runner,'            cf.println(common+"offset,withSale,withoutSale,qtyWith,qtyWithout");',
        '''            cf.println(common+"offset,withSale,withoutSale,qtyWith,qtyWithout");
            buyCf.println(common+"offset,withBuy,withoutBuy,qtyWith,qtyWithout");''')
    runner = rep(runner,"out.checkError() || cf.checkError()", "out.checkError() || cf.checkError() || buyCf.checkError()")
    for name,source in zip(FILES,(signal,engine,runner)):
        setup.write(setup.TEST/(name+".java"), source)


def clean():
    for name in FILES:
        setup.write(setup.TEST/(name+".java"))


def summarize(stage):
    from collections import defaultdict
    from datetime import date, timedelta
    from itertools import groupby
    from statistics import median

    eco.ROOT = ROOT
    totals, sales = eco.compute(stage)
    total = {eco.key(r):r for r in eco.enrich(totals,sales)}
    counter = defaultdict(dict)
    for r in eco.read(stage+"-buy-cf"):
        counter[eco.key(r),r["asset"],r["day"]][int(r["offset"])] = r
    orders = []
    grouped = defaultdict(list)
    for run, data in groupby(eco.read(stage), eco.key):
        assets = defaultdict(list)
        for row in data:
            assets[row["asset"]].append(row)
        for path in assets.values():
            for i,r in enumerate(path):
                if r["kind"]!="rebuy" or float(r["delta"])<=0 or int(r["age"])<0:
                    continue
                age=int(r["age"])
                endBear=next((x for x in range(i+1,len(path)) if path[x]["set"]=="Bear"),None)
                sale=path[i-age]
                assert sale["kind"]=="exit" and float(sale["delta"])<0
                x=dict(zip(eco.KEYS,run),asset=r["asset"],day=r["day"],exitDay=sale["day"],signalDay=r["signalDay"],
                       age=age,bullDays=int(r["bullDays"]),signalWait=(date.fromisoformat(r["day"])-date.fromisoformat(r["signalDay"])).days,
                       rebAtr=float(r["rebAtr"]),force=float(r["force"]),risk=float(r["risk"]),percent=float(r["percent"]),
                       buyPrice=float(r["price"]),salePrice=float(sale["price"]),spent=-float(r["cashDelta"]),
                       qtyBuy=float(r["delta"]), daysToBear=endBear-i if endBear is not None else "", availableDays=len(path)-1-i)
                cf=counter.get((run,r["asset"],r["day"]),{})
                if cf:
                    assert abs(float(cf[0]["withBuy"])-float(r["value"]))<1e-5
                for horizon in (7,14,30,60,90):
                    h=cf.get(horizon)
                    x[f"delta{horizon}"]=float(h["withBuy"])-float(h["withoutBuy"]) if h else ""
                    if horizon in (14,30):
                        x[f"relapse{horizon}"]=int(endBear is not None and endBear-i<=horizon) if i+horizon<len(path) else ""
                if i+14<len(path):
                    x["drawdownPrice14"]=100*(1-min(float(y["price"]) for y in path[i:i+15])/float(r["price"]))
                else:
                    x["drawdownPrice14"]=""
                orders.append(eco.rounded(x))
                grouped[run].append(x)
    for run,r in total.items():
        events=grouped[run]
        r["rebuysAfterSale"]=len(events)
        r["rebuySpend"]=round(sum(e["spent"] for e in events),3)
        r["elapsedMedian"]=median(e["age"] for e in events) if events else ""
        r["waitMedian"]=median(e["signalWait"] for e in events) if events else ""
        r["loss5Price14"]=sum(e["drawdownPrice14"]!="" and e["drawdownPrice14"]>=5 for e in events)
        for h in (14,30):
            r[f"relapse{h}"]=sum(e[f"relapse{h}"]==1 for e in events)
            r[f"observed{h}"]=sum(e[f"relapse{h}"]!="" for e in events)
        for h in (7,30,60,90):
            ds=[e[f"delta{h}"] for e in events if e[f"delta{h}"]!=""]
            r.update({f"buyN{h}":len(ds),f"buyBad{h}":sum(d<0 for d in ds),
                      f"buyLoss{h}":round(sum(-d for d in ds if d<0),3),
                      f"buyBenefit{h}":round(sum(d for d in ds if d>0),3)})
    eco.write(stage+"-results",list(total.values()))
    eco.write(stage+"-reentries",orders)
    print(len(total),sum(r["buyN60"] for r in total.values()),sum(r["n60"] for r in total.values()))


def finish():
    eco.ROOT=ROOT
    for stage in ("detail","checks-result"):
        summarize(stage)
    eco.ROOT=bands.ROOT
    archived={eco.key(r)+(r["end"],):r for r in eco.read("all-runs")}
    eco.ROOT=ROOT
    checked=0
    for stage in ("detail","checks-result"):
        for r in eco.read(stage+"-results"):
            if "@" in r["method"]:
                continue
            old=archived.get(eco.key(r)+(r["end"],))
            if old:
                for k in ("returnPct","maxDD","final","shortRuns","exits","rebuys","cost"):
                    assert r[k]==old[k],(r["assets"],r["method"],r["start"],k,r[k],old[k])
                if int(old["n60"]) and int(r["n60"]):
                    assert r["grossLoss60"]==old["grossLoss60"]
                checked+=1
    print(checked,"références reproduites")


if __name__=="__main__":
    {"prepare":prepare,"robustness":lambda:jobs("checks",True),"finish":finish,"clean":clean}[sys.argv[1]]()
