"""Prolonger la confirmation de deux clôtures sur forte pression baissière."""
import csv
import shutil
import sys
from pathlib import Path
from statistics import median

from tools.research import rainbow_bands as bands, rainbow_bull_confirmation as confirm
from tools.research import rainbow_bull_reentry as reentry, rainbow_economic as eco
from tools.research import rainbow_economic_setup as setup, trend_timing as timing

ROOT=Path("target/rainbow-bull-risk")
FILES=("RiskSignalReplay","RiskReplayEngine","RainbowBullRiskTest")
EXPORT=Path("src/test/java/fr/ses10doigts/tradeIO5/service/dca/atr/SolBullRiskExportTest.java")
LAST=bands.LAST
SOL_START="2025-02-01"
RULES={"Bull2":(2,2,None,False,False),
       "Risk60x5":(2,5,.60,False,False), "Risk60x7":(2,7,.60,False,False),
       "Risk75x7":(2,7,.75,False,False), "Risk75x10":(2,10,.75,False,False),
       "Risk90x10":(2,10,.90,False,False), "Risk60Release":(2,10,.60,True,False),
       "Risk60Twice":(2,10,.60,False,True), "Bull7":(2,7,0.,False,False),
       "Bull10":(2,10,0.,False,False)}


def gate(rows, rule):
    minimum, extended, threshold, release, consecutive=RULES[rule]
    current=rows[0][1]
    pending=0
    limit=minimum
    first_risk=0.
    calm=0
    for day,raw,risk in rows:
        flagged=False
        if raw==-1:
            current=-1
            pending=calm=0
            limit=minimum
        elif current==-1:
            pending+=1
            if pending==1:
                first_risk=risk
            if pending==minimum and threshold is not None:
                flagged=risk>=threshold and (not consecutive or first_risk>=threshold)
                limit=extended if flagged else minimum
            if pending>minimum:
                calm=calm+1 if risk<=.35 else 0
            if pending>=limit or (release and calm>=2):
                current=1
        yield day,current,pending,limit,int(flagged)


def write_inputs():
    SOL=list(csv.DictReader((ROOT/"sol-signals.csv").open(newline="",encoding="utf-8")))
    previous=confirm.timelines()
    btc={}
    with (confirm.ROOT/"bull.csv").open(newline="") as file:
        for a,d,close,atr,sma,force,risk in csv.reader(file):
            if a=="BTC":
                btc[d]=float(risk)
    with (ROOT/"presets.csv").open("w",encoding="utf-8",newline="") as file:
        for name,folder in (("presets.csv",confirm.ROOT),("sol-presets.csv",ROOT)):
            file.write((folder/name).read_text(encoding="utf-8").rstrip()+"\n")
    for f in ("strength.csv","bull.csv"):
        shutil.copyfile(confirm.ROOT/f,ROOT/f)
    with (ROOT/"strength.csv").open("a",newline="") as file, (ROOT/"bull.csv").open("a",newline="") as bf:
        writer=csv.writer(file)
        bull=csv.writer(bf)
        for r in SOL:
            writer.writerow(("SOL",r["day"],0,r["mixGame"]))
            bull.writerow(("SOL",*(r[k] for k in ("day","close","atr","sma","force","risk"))))
    with (ROOT/"bands.csv").open("w",newline="") as file, (ROOT/"risk-daily.csv").open("w",newline="") as out:
        writer=csv.writer(file)
        audit=csv.writer(out)
        audit.writerow(("asset","base","rule","day","raw","game","bullCloses","required","extendedAtSecond","pressure"))
        for (asset,base), values in previous.items():
            if base in ("Mix","S75","Asym125","Guard"):
                writer.writerows((asset,base,d,r) for d,r in values.items())
        bases={"BTC": {"S75":[(d,v,btc[d]) for d,v in previous["BTC","S75"].items()]},
               "SOL": {"LiveSOL":[(r["day"],int(r["solGame"]),float(r["risk"])) for r in SOL],
                       "Mix":[(r["day"],int(r["mixGame"]),float(r["risk"])) for r in SOL]}}
        for asset, options in bases.items():
            for base,rows in options.items():
                if asset=="SOL":
                    writer.writerows((asset,base,d,r) for d,r,_ in rows)
                for rule in RULES:
                    for raw,result in zip(rows,gate(rows,rule),strict=True):
                        day,game,count,need,flagged=result
                        writer.writerow((asset,base+"@"+rule,day,game))
                        audit.writerow((asset,base,rule,day,raw[1],game,count,need,flagged,raw[2]))


def generate():
    paths=[setup.TEST/(c+".java") for c in confirm.FILES]
    if any(p.exists() for p in paths):
        raise FileExistsError("Fichiers temporaires du banc précédent présents.")
    try:
        confirm.generate()
        generated=[p.read_text(encoding="utf-8").split("\n",1)[1] for p in paths]
    finally:
        confirm.clean()
    rep=bands.replace
    for name,source in zip(FILES,generated):
        for old,new in zip(confirm.FILES,FILES):
            source=source.replace(old,new)
        source=source.replace("target/rainbow-bull-confirmation","target/rainbow-bull-risk")
        if name==FILES[-1]:
            source=rep(source,'import org.junit.jupiter.api.Test;',
                       'import org.junit.jupiter.api.Test;\nimport fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;')
            source=rep(source,'    static void load() throws Exception {',
                       '''    static final TrendMixCalculator.Params SOL_TREND = new TrendMixCalculator.Params(
            20,40,80,400,.30,.10,8,50,5,3.4,false,false);

    static List<MarketData> loadSol() throws IOException {
        var result=new ArrayList<MarketData>();
        for (String line:Files.readAllLines(ROOT.resolve("d1_SOL.csv"))) {
            var p=line.split(",");
            result.add(MarketData.builder().timeFrame(TimeFrame.D1)
                .timestamp(Instant.ofEpochMilli(Long.parseLong(p[0]))).pair("SOL-USDC")
                .open(new BigDecimal(p[1])).high(new BigDecimal(p[2]))
                .low(new BigDecimal(p[3])).close(new BigDecimal(p[4])).volume(BigDecimal.ZERO).build());
        }
        assertEquals(805,result.size());
        return result;
    }

    static void load() throws Exception {''')
            source=rep(source,'Files.readAllLines(ROOT.resolve("presets.csv")).subList(1,7)',
                       'Files.readAllLines(ROOT.resolve("presets.csv")).subList(1,9)')
            source=rep(source,'List<MarketData> data=SimulationFixtures.csv(a).stream()',
                       'List<MarketData> data=(a.equals("SOL")?loadSol():SimulationFixtures.csv(a)).stream()')
            source=rep(source,'new LinkSignalReplay.Config(DS.get(asset),data,plans.get(asset).trend(),',
                       '''new LinkSignalReplay.Config(DS.get(asset),data,
                        asset.equals("SOL") && labels.get(asset).startsWith("LiveSOL")?SOL_TREND:plans.get(asset).trend(),''')
            source=rep(source,'assertTrue(date.isBefore(LocalDate.of(2021,1,1)));',
                       'assertTrue(date.isBefore(custom.keySet().stream().min(LocalDate::compareTo).orElseThrow()));')
            source=rep(source,'if(Set.of("Mix","S75","SlowRebuy").contains(labels.get(asset))) assertEquals(raw[i],value,k+" "+date);',
                       '''if(Set.of("Mix","S75","SlowRebuy","LiveSOL").contains(labels.get(asset))) {
                    if (asset.equals("SOL")) {
                        int set = RainbowSetSelector.select(raw, cfg.range())[i];
                        assertEquals(set==RainbowAtrPresets.BULL?TrendRegime.UP:TrendRegime.DOWN,value,k+" "+date);
                    } else assertEquals(raw[i],value,k+" "+date);
                }''')
            source=rep(source,'var custom = bands.get(k);','''var custom = bands.get(k);
            var firstDate = Collections.min(custom.keySet());
            int[] originalGame = asset.equals("SOL")?RainbowSetSelector.select(raw,cfg.range()):null;''')
            source=source.replace('custom.keySet().stream().min(LocalDate::compareTo).orElseThrow()','firstDate').replace('int set = RainbowSetSelector.select(raw, cfg.range())[i];','int set = originalGame[i];')
            source=rep(source,'    static final List<Venue> VENUES = List.of(',
                       '''    static final List<Venue> VENUES = List.of(
        new Venue("BIT",15,List.of(pair("SOL","USDC","0.08743023","0.00000001","0.001","5")),
                new double[]{.080522}),''')
        setup.write(setup.TEST/(name+".java"),source)


def jobs(name, robust=False):
    with (ROOT/(name+".csv")).open("w",newline="") as file:
        writer=csv.writer(file)
        for venue,assets in (("ONE","BTC"),("REV","BTC"),("ONE","BTC-ETH"),("REV","BTC-ETH"),
                             ("ONE","ETH"),("REV","ETH"),("KRA","PAXG"),("BIT","SOL")):
            if assets=="SOL":
                start_rows=[(SOL_START,LAST,1000,1)] if not robust else [
                    (s,LAST,b,0) for s in (SOL_START,"2025-07-01","2026-01-01") for b in (500,1000,2000)
                    if (s,b)!=(SOL_START,1000)]
                methods=["Mix","LiveSOL",*("LiveSOL@"+r for r in RULES),"Mix@Bull2","Mix@Risk75x7"]
            else:
                start_rows=[("2021-01-01","2023-12-31",1000,1),("2024-01-01",LAST,1000,1)] if not robust else [
                    (s,LAST,b,0) for s in bands.STARTS for b in ((500,2000) if s=="2024-01-01" else (1000,))]
                if assets in ("BTC","BTC-ETH"):
                    suffix=":Asym125" if assets=="BTC-ETH" else ""
                    methods=["Mix","S75"+suffix,*("S75@"+r+suffix for r in RULES)]
                else:
                    methods=["Mix",{"ETH":"Asym125","PAXG":"Guard"}[assets]]
            for method in dict.fromkeys(methods):
                for start,end,cash,counter in start_rows:
                    writer.writerow((venue,assets,start,end,cash*len(assets.split("-")),method,counter))


def prepare():
    if (ROOT/"checks.csv").exists():
        raise FileExistsError(ROOT/"checks.csv")
    write_inputs()
    generate()
    jobs("jobs")


def clean():
    setup.write(EXPORT)
    for name in FILES:
        setup.write(setup.TEST/(name+".java"))


def analysis():
    eco.ROOT=ROOT
    trace={}
    with (ROOT/"bands.csv").open(newline="") as file:
        for a,m,d,r in csv.reader(file):
            trace.setdefault((a,m),{})[d]=int(r)
    decisions={}
    for r in eco.read("risk-daily"):
        decisions.setdefault((r["asset"],r["base"],r["rule"]),{})[r["day"]]=r
    close={}
    with (confirm.ROOT/"bull.csv").open(newline="") as file:
        for a,d,c,*_ in csv.reader(file):
            if a=="BTC":
                close.setdefault(a,{})[d]=float(c)
    close["SOL"]={r["day"]:float(r["close"]) for r in eco.read("sol-signals")}
    episodes=[]
    summary=[]
    for (a,base,rule), timeline in decisions.items():
        raw=trace[a,base]
        dates=list(raw)
        switch=[i for i in range(1,len(dates)) if raw[dates[i]]!=raw[dates[i-1]]]
        windows=[("2021-01-01","2023-12-31"),("2024-01-01",LAST)] if a=="BTC" else [(SOL_START,LAST)]
        for start,end in windows:
            part=[]
            for i,j in zip(switch,switch[1:]+[len(dates)]):
                if raw[dates[i]]!=1 or not start<=dates[i]<=end:
                    continue
                days=[d for d in dates[i:j] if d<=end]
                first=next((k for k,d in enumerate(days) if timeline[d]["game"]=="1"),None)
                second=days[1] if len(days)>1 else None
                r=dict(asset=a,base=base,rule=rule,start=start,signal=days[0],
                       second=second or "",pressure2=float(timeline[second]["pressure"]) if second else "",
                       extended=int(timeline[second]["extendedAtSecond"]) if second else "",
                       daysBull=len(days),closed=int(j<len(dates) and dates[j]<=end),
                       accepted=days[first] if first is not None else "",delay=first if first is not None else "",
                       versusFixedPricePct=100*(close[a][days[first]]/close[a][second]-1) if first is not None and second else "")
                part.append(eco.rounded(r))
            episodes.extend(part)
            dur=[r for r in part if r["daysBull"]>=30]
            short=[r for r in part if r["daysBull"]<=14 and r["closed"]]
            summary.append(dict(asset=a,base=base,rule=rule,start=start,total=len(part),
                                extended=sum(r["extended"]==1 for r in part),short=len(short),
                                skippedShort=sum(not r["accepted"] for r in short),durable=len(dur),
                                delayedDurable=sum(r["delay"]!="" and r["delay"]>1 for r in dur),
                                medianDelay=median([r["delay"] for r in dur if r["delay"]!=""]) if any(r["delay"]!="" for r in dur) else "",
                                maxDelay=max((r["delay"] for r in dur if r["delay"]!=""),default="")))
    eco.write("bull-episodes",episodes)
    eco.write("bull-summary",summary)
    confirm.ROOT=ROOT
    confirm.external()
    sol=[]
    dates=list(close["SOL"])
    prices=list(close["SOL"].values())
    for amplitude in (.25,.45):
        swings=list(timing.pivots(prices,amplitude))
        for (start,side,_),(end,_,_) in zip(swings,swings[1:]):
            if side!=1 or dates[start]<SOL_START:
                continue
            for (a,method), regime in trace.items():
                if a!="SOL":
                    continue
                first=next((i for i in range(start,end-6) if all(regime.get(d)==1 for d in dates[i:i+7])),None)
                sol.append(eco.rounded(dict(method=method,threshold=100*amplitude,trough=dates[start],peak=dates[end],
                                            risePct=100*(prices[end]/prices[start]-1),bull=dates[first] if first is not None else "",
                                            lag=first-start if first is not None else "",
                                            remaining=100*(prices[end]-prices[first])/(prices[end]-prices[start]) if first is not None else "")))
    if sol:
        eco.write("sol-bull-swings",sol)


def verify():
    eco.ROOT=Path("target/rainbow-bull-confirmation")
    past={eco.key(r)+(r["end"],):r for stage in ("detail","checks-result") for r in eco.read(stage+"-results")}
    eco.ROOT=ROOT
    checked=0
    for stage in ("detail","checks-result"):
        for r in eco.read(stage+"-results"):
            ref=past.get(eco.key(r)+(r["end"],))
            if ref is None:
                continue
            checked+=1
            for k in ("returnPct","maxDD","final","shortRuns","exits","rebuys","cost"):
                assert ref[k]==r[k],(r["assets"],r["method"],r["start"],k,r[k],ref[k])
            if int(ref["buyN60"]) and int(r["buyN60"]):
                assert ref["buyLoss60"]==r["buyLoss60"]
            if int(ref["n60"]) and int(r["n60"]):
                assert ref["grossLoss60"]==r["grossLoss60"]
    print(checked,"trajectoires identiques au benchmark précédent")


def finish():
    reentry.ROOT=ROOT
    for stage in ("detail","checks-result"):
        reentry.summarize(stage)
    verify()
    analysis()


if __name__=="__main__":
    {"prepare":prepare,"robustness":lambda:jobs("checks",True),"finish":finish,"clean":clean}[sys.argv[1]]()
