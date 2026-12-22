"""Confirmation avant le changement de jeu Rainbow, uniquement en simulation."""
import csv
import shutil
import sys
from pathlib import Path
from tools.research import rainbow_bands as bands, rainbow_bull_reentry as reentry
from tools.research import rainbow_economic as eco, rainbow_economic_setup as setup
from tools.research import trend_wick_alert as features

ROOT = Path("target/rainbow-bull-confirmation")
FILES = ("ConfirmSignalReplay","ConfirmEngine","RainbowBullConfirmationTest")
ASYM = {"BTC":"S75","ETH":"Asym125","PAXG":"Guard"}
RULES = ("Bull2","Bull3","Bull5","Bull7","Bull10","Bull14","Pressure","Rebound","Age","Adaptive","Follow","Persistent")
SHORTLIST = ("Bull2","Bull3","Bull5","Bull10","Bull14","Adaptive","Follow","Persistent")


def required(rule, force, risk, distance, rebound, bear_age, age_floor, follow_through):
    if rule.startswith("Bull"):
        return int(rule[4:])
    if rule == "Pressure":
        return 2 if risk <= .35 else 4
    if rule == "Rebound":
        return 1 if force>=.3 and rebound>=1.5 and distance>=.5 else 3
    if rule == "Age":
        return 2 if bear_age>=age_floor else 5
    if rule == "Adaptive":
        if risk>.60 or distance<0:
            return 5
        if risk<=.35 and force>=.30 and rebound>=1.5 and distance>=.5:
            return 1 if bear_age>=age_floor else 2
        return 3
    if rule == "Follow":
        return 2 if follow_through>=.25 and risk<=.60 else 10
    if rule == "Persistent":
        if risk>.60 or distance<0:
            return 10
        if risk<=.35 and force>=.30 and rebound>=2 and distance>=.25 and bear_age>=age_floor:
            return 2
        return 5
    raise ValueError(rule)


def confirm(rows, rule, age_floor):
    current = rows[0][1]
    bear_start = 0 if current==-1 else None
    count, bear_age = 0, 0
    low = candidate_price = rows[0][2]
    for i,(day,raw,close,atr,sma,force,risk) in enumerate(rows):
        need = 0
        if raw==-1:
            if current==1:
                bear_start, low = i, close
            current = -1
            count = 0
            low = min(low,close)
        elif current==-1:
            if not count:
                bear_age = i-bear_start
                candidate_price = close
            count += 1
            need = required(rule,force,risk,(close-sma)/atr,(close-low)/atr,bear_age,age_floor,(close-candidate_price)/atr)
            if count>=need:
                current = 1
            low = min(low,close)
        yield day,current,need,count,bear_age


def series():
    raw = {}
    keep = {"BTC": {"Mix","S75","Wide"}, "ETH":{"Mix","Asym125","Fast","SlowRebuy"},
            "PAXG":{"Mix","Guard","S75"}}
    with (bands.ROOT/"bands.csv").open(newline="") as src:
        for a,label,d,reg,*_ in csv.reader(src):
            if label in keep[a]:
                raw.setdefault((a,label),{})[d]=int(reg)
    with (ROOT/"bands.csv").open("w",newline="") as f, (ROOT/"diagnostic.csv").open("w",newline="") as diag:
        writer=csv.writer(f)
        dw=csv.writer(diag)
        dw.writerow(("asset","method","day","rawBullBear","game","required","closes","ageAtCandidate"))
        for asset,reference in ASYM.items():
            observations,mix=features.prepare(asset)
            pars={r["date"]:r for r in observations[-len(mix):]}
            for (a,base), values in raw.items():
                if a!=asset:
                    continue
                assert list(pars)==list(values)
                writer.writerows((asset,base,d,reg) for d,reg in values.items())
                if base not in ("Mix",reference):
                    continue
                period=100 if base=="Mix" or asset=="ETH" else 75
                rows=[(d,r,p["close"],p["atr"],p["means"][period],*p["support"][1,100])
                      for d,r in values.items() for p in (pars[d],)]
                for rule in RULES:
                    name=base+"@"+rule
                    for day,game,need,count,age in confirm(rows,rule,{"BTC":10,"ETH":30,"PAXG":14}[asset]):
                        writer.writerow((a,name,day,game))
                        dw.writerow((a,name,day,values[day],game,need,count,age))


def generate():
    paths=[setup.TEST/(name+".java") for name in reentry.FILES]
    if any(p.exists() for p in paths):
        raise FileExistsError("Les fichiers de rejeu des rachats existent déjà.")
    try:
        reentry.generate()
        generated=[p.read_text(encoding="utf-8").split("\n",1)[1] for p in paths]
    finally:
        reentry.clean()
    for name,source in zip(FILES,generated):
        for old,new in zip(reentry.FILES,FILES):
            source=source.replace(old,new)
        source=source.replace("target/rainbow-bull-reentry",str(ROOT).replace("\\","/"))
        if name==FILES[-1]:
            source=bands.replace(source,"rules.put(a,variant.length==2?variant[1]:\"Reference\");",
                                         'rules.put(a,"Reference");')
            source=bands.replace(source,"labels.put(a,labelMethod);",
                                         'labels.put(a, parts[Math.min(k-1,parts.length-1)]);')
        # Le rachat de référence s'applique le jour du changement de jeu confirmé.
        setup.write(setup.TEST/(name+".java"),source)


def methods_for(asset, robust):
    members=asset.split("-")
    bases=[ASYM[a] for a in members]
    refs={"BTC":("S75","Wide"),"ETH":("SlowRebuy","Fast","Asym125"),
          "BTC-ETH":("S75:SlowRebuy","Wide:Fast","S75:Asym125"),"PAXG":("S75","Guard")}
    yield "Mix"
    yield from refs[asset]
    for rule in SHORTLIST if robust else RULES:
        yield ":".join(base+"@"+rule for base in bases)
        if not robust or rule in ("Bull2","Bull3","Adaptive"):
            yield ":".join("Mix@"+rule for _ in members)
        if asset=="BTC-ETH" and rule in SHORTLIST and rule!="Bull14":
            yield f"{bases[0]}@{rule}:{bases[1]}"
            yield f"{bases[0]}:{bases[1]}@{rule}"


def jobs(name, robust):
    with (ROOT/(name+".csv")).open("w",newline="") as f:
        writer=csv.writer(f)
        for venue in ("ONE","REV","KRA"):
            for assets in (("PAXG",) if venue=="KRA" else ("BTC","ETH","BTC-ETH")):
                dates=[(d,bands.LAST) for d in bands.STARTS] if robust else [
                    ("2021-01-01","2023-12-31"),("2024-01-01",bands.LAST)]
                for method in dict.fromkeys(methods_for(assets,robust)):
                    for start,end in dates:
                        budgets=(500,2000) if robust and start=="2024-01-01" else (1000,)
                        for cash in budgets:
                            writer.writerow((venue,assets,start,end,cash*len(assets.split("-")),method,int(not robust)))


def prepare():
    ROOT.mkdir(exist_ok=True,parents=True)
    if (ROOT/"checks.csv").exists():
        raise FileExistsError(ROOT/"checks.csv")
    for name in ("presets.csv","strength.csv","bull.csv"):
        shutil.copyfile(reentry.ROOT/name,ROOT/name)
    series()
    generate()
    jobs("jobs",False)


def clean():
    for name in FILES:
        setup.write(setup.TEST/(name+".java"))


def extra():
    # Isoler le filtre de 14 clôtures sur un seul lien du wallet partagé.
    with (ROOT/"rebuy.csv").open("w",newline="") as file:
        writer=csv.writer(file)
        for venue in ("ONE","REV"):
            for method in ("S75@Bull14:Asym125","S75:Asym125@Bull14"):
                for start in bands.STARTS:
                    budgets=(1000,2000,4000) if start=="2024-01-01" else (2000,)
                    for cash in budgets:
                        writer.writerow((venue,"BTC-ETH",start,bands.LAST,cash,method,int(start=="2024-01-01" and cash==2000)))


def timelines():
    traces={}
    with (ROOT/"bands.csv").open(newline="") as file:
        for a,m,d,r in csv.reader(file):
            traces.setdefault((a,m),{})[d]=int(r)
    return traces


def classify():
    from datetime import date
    from statistics import median

    eco.ROOT = ROOT
    traces=timelines()
    outcomes=[]
    summaries=[]
    prices={a:{r["date"]: float(r["close"]) for r in features.t.rows(features.t.ROOT/f"bands-{a}.csv")} for a in ASYM}
    for (a,method),trace in traces.items():
        if "@" not in method:
            continue
        base=method.split("@")[0]
        raw=traces[a,base]
        days=list(raw)
        switches=[i for i in range(1,len(days)) if raw[days[i]]!=raw[days[i-1]]]
        for start,end in (("2021-01-01","2023-12-31"),("2024-01-01",bands.LAST)):
            episodes=[]
            for i,j in zip(switches,switches[1:]+[len(days)]):
                if not start<=days[i]<=end or raw[days[i]]!=1:
                    continue
                finished=j<len(days) and days[j]<=end
                window=[d for d in days[i:j] if d<=end]
                included=next((k for k,d in enumerate(window) if trace[d]==1),None)
                duration=len(window)
                d=window[included] if included is not None else ""
                p0=prices[a][days[i]]
                top=max(prices[a][w] for w in window[:30])
                price_diff=prices[a][d]-p0 if d else None
                r=dict(asset=a,method=method,base=base,start=start,end=end,signal=days[i],confirmed=d,
                       daysBull=duration,finished=int(finished),delay=included if d else "",
                       entryMovePct=100*price_diff/p0 if d else "",
                       upswing30MissedPct=100*price_diff/(top-p0) if d and top>p0 and duration>=30 else "")
                outcomes.append(eco.rounded(r))
                episodes.append(r)
            short=[e for e in episodes if e["finished"] and e["daysBull"]<=14]
            durable=[e for e in episodes if e["daysBull"]>=30]
            surviving=[e for e in durable if e["confirmed"]]
            summaries.append(eco.rounded(dict(asset=a,method=method,base=base,start=start,end=end,
                short=len(short),skippedShort=sum(not e["confirmed"] for e in short),
                durable=len(durable),confirmedDurable=len(surviving),
                medianDelay=median(e["delay"] for e in surviving) if surviving else "",
                maxDelay=max((e["delay"] for e in surviving),default=""),
                medianEntryMove=median(e["entryMovePct"] for e in surviving) if surviving else "")))
    eco.write("bull-episodes",outcomes)
    eco.write("bull-stats",summaries)


def external():
    from datetime import date

    eco.ROOT=ROOT
    traces=timelines()
    pivots=[r for r in features.t.rows(features.t.ROOT/"pivots.csv")
            if r["side"]=="Bull" and r["method"]=="Mix" and r["scale"] in ("major","swing")
            and r["pivot"]>="2024-01-01" and r["status"]!="too_short"]
    markets={a:features.references(a) for a in ASYM}
    rows=[]
    for (_,a,_,_,method),g in eco.groupby(eco.read("detail"),eco.key):
        path=list(g)
        if a not in ASYM or path[0]["start"]!="2024-01-01":
            continue
        trace=traces[a,method]
        for p in (e for e in pivots if e["asset"]==a):
            days=[r for r in path if p["pivot"]<=r["day"]<p["end"]]
            first=next((r["day"] for i,r in enumerate(days) if i+7<=len(days)
                        and all(q["set"]=="Bull" for q in days[i:i+7])), "")
            assert all((trace[r["day"]]==1)==(r["set"]=="Bull") for r in days)
            buy=next((r for r in days if r["kind"]=="rebuy" and float(r["delta"])>0),"")
            px=markets[a][p["source"]]
            pivot,peak=p["pivot"],p["end"]
            lag=lambda d:(date.fromisoformat(d)-date.fromisoformat(pivot)).days if d else ""
            left=lambda d:100*(px[peak]-px[d])/(px[peak]-px[pivot]) if d else ""
            rows.append(eco.rounded(dict(venue=path[0]["venue"],asset=a,method=method,source=p["source"],scale=p["scale"],
                             trough=pivot,peak=peak,risePct=100*(px[peak]/px[pivot]-1),bull=first,lag=lag(first),left=left(first),
                             executedBuy=buy["day"] if buy else "",buyLag=lag(buy["day"] if buy else ""),
                             buyLeft=left(buy["day"] if buy else ""),spent=-float(buy["cashDelta"]) if buy else "")))
    eco.write("external-bull",rows)


def finish():
    reentry.ROOT=ROOT
    reentry.finish()
    classify()
    external()
    eco.ROOT=ROOT
    counts=[len(list(eco.read(s+"-results"))) for s in ("detail","checks-result")]
    if (ROOT/"rebuy-result.csv").exists():
        reentry.summarize("rebuy-result")
        counts.append(len(list(eco.read("rebuy-result-results"))))
    print("Scénarios",sum(counts))


if __name__=="__main__":
    {"prepare":prepare,"robustness":lambda:jobs("checks",True),"extra":extra,"finish":finish,"clean":clean}[sys.argv[1]]()
