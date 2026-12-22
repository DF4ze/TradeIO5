"""Résultats économiques des simulations par actif et portefeuille."""
import csv
from collections import defaultdict
from datetime import date
from itertools import groupby
from pathlib import Path
from statistics import median, mean

ROOT = Path("target/rainbow-economic")
KEYS = ("venue", "assets", "start", "cash", "method")
DAYS = (30,60,90)


def read(name):
    with (ROOT / (name + ".csv")).open(encoding="utf-8-sig", newline="") as src:
        yield from csv.DictReader(src)


def write(name, rows):
    with (ROOT / (name + ".csv")).open("w", encoding="utf-8-sig", newline="") as dest:
        out = csv.DictWriter(dest, rows[0].keys())
        out.writeheader()
        out.writerows(rows)


def key(r):
    return tuple(r[k] for k in KEYS)


def dd(values):
    peak, worst = values[0], 0
    for v in values:
        peak = max(peak, v)
        worst = max(worst, 100 * (1 - v / peak))
    return worst


def rounded(row):
    return {k: round(v, 6) if isinstance(v, float) else v for k,v in row.items()}


def compute(name):
    counter = defaultdict(list)
    for r in read(name + "-cf"):
        counter[key(r),r["asset"],r["day"]].append(r)
    summaries, events = [], []
    for group, records in groupby(read(name), key):
        data = defaultdict(list)
        meta = dict(zip(KEYS, group))
        for r in records:
            data[r["asset"]].append(r)
        days = next(iter(data.values()))
        capital = int(meta["cash"])
        values = [float(r["value"]) for r in days]
        dates = [date.fromisoformat(r["day"]) for r in days]
        assert len(dates) == (dates[-1]-dates[0]).days + 1
        assert all(len(rr) == len(days) for rr in data.values())
        for i,row in enumerate(days):
            assert abs(float(row["free"]) + sum(float(d[i]["qty"])*float(d[i]["price"]) for d in data.values()) - values[i]) < 1e-5
        cash = float(days[-1]["free"])
        turns, short, exits, rebuys = 0,0,0,0
        for a, path in data.items():
            switches = [i for i in range(1,len(path)) if path[i]["set"]!=path[i-1]["set"]]
            turns += len(switches)
            short += sum(y-x<30 for x,y in zip(switches,switches[1:]))
            for i,r in enumerate(path):
                rebuys += int(r["kind"]=="rebuy" and float(r["delta"])>0)
                if r["kind"]!="exit" or float(r["delta"])>=0:
                    continue
                exits += 1
                nxt = next((j for j in switches if j>i),None)
                before = float(r["before"])
                recovered = next((j-i for j in range(i+1,len(path)) if float(path[j]["qty"])>=.9*before), "")
                event = dict(meta, asset=a, day=r["day"], quantityBefore=before, soldPct=-100*float(r["delta"])/before,
                             soldNet=float(r["cashDelta"]), score=float(r["score"]), backBull=path[nxt]["day"] if nxt else "",
                             bearDays=nxt-i if nxt else "", recovered90=recovered, availableDays=len(path)-1-i)
                cf = counter.get((group,a,r["day"]),[])
                if cf:
                    assert len(cf)==min(91,len(path)-i)
                    assert all(abs(values[i+j]-float(x["withSale"]))<1e-5 for j,x in enumerate(cf))
                for h in DAYS:
                    complete=len(cf)>h
                    event[f"delta{h}"]=(values[i+h]-float(cf[h]["withoutSale"])) if complete else ""
                    event[f"ddSaved{h}"]=(dd([float(cf[0]["withoutSale"])]+[float(x["withoutSale"]) for x in cf[:h+1]]) -
                                           dd([float(cf[0]["withoutSale"])]+values[i:i+h+1])) if complete else ""
                    event[f"bagVsNoSale{h}"]=float(cf[h]["qtyWith"])-float(cf[h]["qtyWithout"]) if complete else ""
                events.append(rounded(event))
        rows = [r for series in data.values() for r in series]
        summaries.append(rounded(dict(meta, end=days[-1]["day"], final=values[-1], pnl=values[-1]-capital,
            returnPct=100*(values[-1]/capital-1), maxDD=dd([capital]+values), cashLeft=cash,
            meanExposure=mean(100*(1-float(r["free"])/float(r["value"])) for r in days),
            cost=sum(float(r["fee"]) for r in rows), switches=turns,shortRuns=short,exits=exits,rebuys=rebuys,
            buys=sum(float(r["delta"])>0 for r in rows),sells=sum(float(r["delta"])<0 for r in rows),
            qtyBTC=data["BTC"][-1]["qty"] if "BTC" in data else "",
            qtyETH=data["ETH"][-1]["qty"] if "ETH" in data else "",
            qtyPAXG=data["PAXG"][-1]["qty"] if "PAXG" in data else "")))
    write(name+"-summary",summaries)
    if events:
        write(name+"-events",events)
    return summaries,events

def jobs(rows):
    with (ROOT / 'jobs.csv').open('w',newline="") as file:
        w=csv.writer(file)
        for r in rows:
            w.writerow([r["venue"],r["assets"],r["start"],r["end"],r["cash"],r["method"],1])
        for r in rows:
            if r["assets"]=="BTC":
                w.writerow([r["venue"],"BTC-ETH",r["start"],r["end"],2000,r["method"],1])

def enrich(rows,events):
    by=defaultdict(list)
    for e in events:
        by[key(e)].append(e)
    results=[]
    for r in rows:
        series=by[key(r)]
        record=dict(r)
        for h in DAYS:
            group=[e for e in series if e["delta"+str(h)]!=""]
            diffs=[float(e["delta"+str(h)]) for e in group]
            saved=[float(e["ddSaved"+str(h)]) for e in group]
            record.update({f"n{h}":len(group), f"costly{h}":sum(x<0 for x in diffs),
                    f"grossLoss{h}":round(sum(-x for x in diffs if x<0),3),
                    f"grossBenefit{h}":round(sum(x for x in diffs if x>0),3),
                    f"unprotectedLoss{h}":sum(x<0 and y<1 for x,y in zip(diffs,saved)),
                    f"medianSaved{h}":round(median(saved),3) if saved else ""})
        record["rebuilt90By90"]=sum(e["recovered90"]!="" and float(e["recovered90"])<=90 for e in series if int(e["availableDays"])>=90)
        results.append(record)
    return results


def pick(rows):
    # Aucun regard sur la période de comparaison. Préserver la stabilité des jeux.
    grouped=defaultdict(list)
    for r in rows:
        if r["start"]=="2021-01-01" and "-" not in r["assets"]:
            grouped[r["assets"],r["method"]].append(r)
    selected={}
    for asset in ["BTC","ETH","PAXG"]:
        baseline=grouped[asset,"Mix"]
        def avg(group,k):
            return mean(float(r[k]) for r in group)
        admissible={}
        for (a,method),group in grouped.items():
            if a!=asset or avg(group,"shortRuns")>avg(baseline,"shortRuns"):
                continue
            if (avg(group,"maxDD")>avg(baseline,"maxDD")+1 or
                avg(group,"returnPct")<avg(baseline,"returnPct")-1):
                continue
            admissible[method]=(avg(group,"grossLoss60"),-avg(group,"returnPct"),avg(group,"maxDD"),method)
        selected[asset]=min(admissible,key=admissible.get)
    return selected

def checks():
    selection=pick(list(read("results")))
    with (ROOT / 'checks.csv').open('w',newline="") as file:
        w=csv.writer(file)
        for v in ("ONE","REV","KRA"):
            for assets in (["PAXG"] if v=="KRA" else ["BTC","ETH","BTC-ETH"]):
                selected=":".join(selection[a] for a in assets.split("-"))
                methods=["Mix","Mix_Orders",selected]
                if v!="KRA":
                    methods+=["Mix_Switch","Exit","Rebuy","Flat70","Reverse","NoExit","Slow_Both"]
                for start,end,budget in [('2021-01-01','2026-09-23',1000),('2024-01-01','2026-09-23',1000),
                                         ('2024-01-01','2026-09-23',500),('2024-01-01','2026-09-23',2000),
                                         ('2021-01-01','2023-12-31',1000)]:
                    for m in dict.fromkeys(methods):
                        w.writerow([v,assets,start,end,budget*len(assets.split("-")),m,int(start.startswith("2024") and budget==1000)])

def timing(stages=("detail",)):
    """Ventes exécutées pendant les baisses externes des deux sources."""
    from tools.research import trend_timing as t, trend_wick_alert as w
    pivots=t.rows(t.ROOT / "pivots.csv")
    refs={a:w.references(a) for a in ("BTC","ETH","PAXG")}
    out=[]
    for group, records in groupby((r for stage in stages for r in read(stage)), key):
        venue, asset, start, cash, method = group
        if start!="2024-01-01" or "-" in asset or int(cash)!=1000:
            continue
        by_day={r["day"]:r for r in records}
        for e in pivots:
            if (e["asset"]!=asset or e["scale"] not in ("major","swing") or e["side"]!="Bear" or
                e["method"]!="Mix" or e["status"]=="too_short" or e["pivot"]<start):
                continue
            prices=refs[asset][e["source"]]
            a,b=e["pivot"],e["end"]
            dates=[day for day in by_day if a<=day<b]
            openbag=float(by_day[a]["before"])
            sale=next((by_day[day] for day in dates if by_day[day]["kind"]=="exit" and float(by_day[day]["delta"])<0),None)
            first=next((day for k,day in enumerate(dates) if k+7<=len(dates) and
                        all(by_day[d]["set"]=="Bear" for d in dates[k:k+7])),None)
            def lag(d):
                return (date.fromisoformat(d)-date.fromisoformat(a)).days if d else ""
            def left(d):
                return 100*(prices[d]-prices[b])/(prices[a]-prices[b]) if d else ""
            out.append(rounded(dict(zip(KEYS,group)) | dict(source=e["source"],scale=e["scale"],peak=a,trough=b,
              dropPct=100*(prices[b]/prices[a]-1),bagAtPeak=openbag,firstBear=first or "",lag=lag(first),remaining=left(first),
              sale=sale["day"] if sale else "",saleLag=lag(sale["day"]) if sale else "",
              saleRemaining=left(sale["day"]) if sale else "",
              soldPct=-100*float(sale["delta"])/float(sale["before"]) if sale else "",
              netProceeds=float(sale["cashDelta"]) if sale else "")))
    write("timing",out)

def dates():
    with (ROOT / 'dates.csv').open('w',newline="") as file:
        w=csv.writer(file)
        for v in ("ONE","REV","KRA"):
            for assets in (["PAXG"] if v=="KRA" else ["BTC","ETH","BTC-ETH"]):
                methods=["Mix","Mix_Orders","S75","Slow","Slow_Both"] if v=="KRA" else [
                    "Mix","Rebuy","R30","Mix_Switch","Slow","S75","S75Rebuy","SlowRebuy"]
                if assets=="BTC-ETH":
                    methods+=["S75:Slow","S75Rebuy:SlowRebuy","Rebuy:SlowRebuy"]
                for start in ("2021-01-01","2022-01-01","2023-01-01","2023-10-01","2024-01-01",
                              "2024-04-01","2024-07-01","2025-01-01"):
                    for m in methods:
                        w.writerow([v,assets,start,"2026-09-23",1000*len(assets.split("-")),m,int(start=="2024-01-01")])

def wallet():
    with (ROOT / 'wallet.csv').open('w',newline="") as file:
        w=csv.writer(file)
        for v in ("ONE","REV"):
            for start in ("2021-01-01","2022-01-01","2023-01-01","2023-10-01","2024-01-01",
                          "2024-04-01","2024-07-01","2025-01-01"):
                for cash in ([1000,2000,4000] if start=="2024-01-01" else [2000]):
                    for m in ["Mix","S75:Rebuy","S75:Slow","S75:SlowRebuy","S75Rebuy:SlowRebuy",
                              "S75:Mix_Switch","SlowRebuy","S75:Mix","S75Rebuy:Rebuy"]:
                        w.writerow([v,"BTC-ETH",start,"2026-09-23",cash,m,int(start=="2024-01-01" and cash==2000)])


def finish(stage):
    rows,events=compute(stage)
    results=enrich(rows,events)
    fname={"detail":"results","rebuy-result":"rebuy-table","checks-result":"checks-table","dates-result":"dates-table",
           "wallet-result":"wallet-table"}[stage]
    write(fname,results)
    if stage=="detail":
        timing()
    return len(rows),len(events)


def publish():
    # Même scénario sous plusieurs lots : parité stricte, une seule fiche.
    allruns,exits={},{}
    for summary,table in (("results","detail"),("checks-table","checks-result"),
                          ("rebuy-table","rebuy-result"),("dates-table","dates-result"),("wallet-table","wallet-result")):
        for r in read(summary):
            k=key(r)+(r['end'],)
            if k in allruns:
                assert all(allruns[k][f]==r[f] for f in ('final','maxDD','exits','cost','cashLeft')),k
                if int(r["n60"])<=int(allruns[k]["n60"]):
                    continue
            allruns[k]=r
        for e in read(table+"-events"):
            if e["delta30"]=="" and e["delta60"]=="":
                continue
            k=key(e)+(e['asset'],e['day'])
            if k in exits:
                assert exits[k]==e,k
            exits[k]=e
    write("all-runs",list(allruns.values()))
    write("all-exits",list(exits.values()))
    def recent(r):
        return r["start"]=="2024-01-01" and int(r["cash"])==1000*len(r["assets"].split("-"))
    def translate(file,columns,group):
        with (ROOT / file).open("w",encoding="utf-8-sig",newline="") as out:
            writer=csv.writer(out,delimiter=";")
            writer.writerow(columns.values())
            for r in group:
                writer.writerow([r[k].replace(".",",") for k in columns])
    base=dict(venue="Plateforme",assets="Portefeuille",method="Variante")
    translate("synthese.csv",dict(base,cash="Capital USDC",final="Valeur finale USDC",pnl="Gain net USDC",
        returnPct="Gain (%)",maxDD="Drawdown maximal (%)",meanExposure="Exposition moyenne (%)",cost="Frais modélisés",
        switches="Changements de régime",shortRuns="Régimes courts",exits="Ventes au switch exécutées",
        n60="Comparables à J+60",costly60="Défavorables à J+60",grossLoss60="Somme des écarts négatifs en valeur absolue",
        grossBenefit60="Somme des écarts positifs",rebuilt90By90="Retour à 90 % du bag sous 90 j",
        cashLeft="Cash final",qtyBTC="BTC final",qtyETH="ETH final",qtyPAXG="PAXG final"),
        sorted(filter(recent,allruns.values()),key=lambda r:(r["assets"],r["venue"],r["method"])))
    translate("ventes.csv",dict(base,asset="Actif",day="Vente",soldPct="Part vendue (%)",soldNet="Produit net",
        score="Force signée",bearDays="Jours Bear",backBull="Retour Bull",recovered90="Jours pour retrouver 90 % du bag",
        delta30="Avantage USDC à 30 jours",delta60="Avantage USDC à 60 jours",delta90="Avantage USDC à 90 jours",
        ddSaved60="Drawdown évité à 60 jours (points)",bagVsNoSale60="Écart de quantité à 60 jours"),
        sorted(filter(recent,exits.values()),key=lambda r:(r["assets"],r["venue"],r["method"],r["day"])))
    print(len(allruns),"scénarios distincts,",len(exits),"ventes comparées à 30 jours ou plus")


def rebuy():
    with (ROOT / 'rebuy.csv').open('w',newline="") as file:
        w=csv.writer(file)
        for v in ("ONE","REV"):
            for assets in ["BTC","ETH","BTC-ETH"]:
                for start,end,budget in [('2021-01-01','2026-09-23',1000),('2024-01-01','2026-09-23',1000),
                                         ('2024-01-01','2026-09-23',500),('2024-01-01','2026-09-23',2000),
                                         ('2021-01-01','2023-12-31',1000)]:
                    for m in ['Mix','Rebuy','R10','R15','R25','R30','Opposite','ExitOnlyStrong']:
                        w.writerow([v,assets,start,end,budget*len(assets.split("-")),m,int(start.startswith("2024") and budget==1000)])


if __name__=="__main__":
    import sys
    step=sys.argv[1]
    if step=="grid":
        jobs(compute("grid")[0])
    elif step=="detail":
        finish("detail")
        checks()
    elif step=="checks":
        finish("checks-result")
        rebuy()
    elif step=="rebuy":
        finish("rebuy-result")
        dates()
    elif step=="dates":
        finish("dates-result")
        wallet()
    elif step=="wallet":
        finish("wallet-result")
        publish()
    else:
        raise ValueError(step)
