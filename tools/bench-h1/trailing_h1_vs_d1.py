# Trailing stop D1 contre H1 (touche / clôture H1). Lancer depuis un dossier hors repo (cache <SYM>.json).
import json,urllib.request,time,statistics as st,sys
def get(sym):
    import os,concurrent.futures as cf
    f=sym+".json"
    if os.path.exists(f): return json.load(open(f))
    def one(t):
        for _ in range(4):
            try: return json.load(urllib.request.urlopen(f"https://data-api.binance.vision/api/v3/klines?symbol={sym}&interval=1h&limit=1000&startTime={t}&endTime={t+999*3600000}",timeout=25))
            except Exception as e: err=e
        raise err
    ts=range(1514764800000,int(time.time()*1000),1000*3600000)
    with cf.ThreadPoolExecutor(12) as ex: parts=list(ex.map(one,ts))
    out=[(x[0],float(x[2]),float(x[3]),float(x[4]),float(x[1])) for k in parts for x in k]
    json.dump(out,open(f,"w")); return out
for sym in ["BTCUSDT","ETHUSDT","PAXGUSDT"]:
    h=get(sym); days={}
    for c in h: days.setdefault(c[0]//86400000,[]).append(c)
    D=[days[k] for k in sorted(days)]
    C=[d[-1][3] for d in D]; H=[max(x[1] for x in d) for d in D]; L=[min(x[2] for x in d) for d in D]
    tr=[H[i]-L[i] if i==0 else max(H[i]-L[i],abs(H[i]-C[i-1]),abs(L[i]-C[i-1])) for i in range(len(D))]
    def zone(i,s): 
        m=sum(C[i-49:i+1])/50; a=sum(tr[i-13:i+1])/14
        return (C[i]-m)*s > 2*a
    print(sym,len(D),"jours",time.strftime('%Y-%m',time.gmtime(h[0][0]/1000)))
    for side in ("VENTE","ACHAT"):
        s=1 if side=="VENTE" else -1
        for pct in (2,3,5,10):
            x=pct/100
            def run(i,mode):
                ext=C[i]
                for d in D[i+1:i+91]:
                    if mode=="D1":
                        c=d[-1][3]; ext=max(ext,c) if s>0 else min(ext,c)
                        if (c-ext*(1-s*x))*s<0: return c
                    else:
                        for t,hi,lo,cl,op in d:
                            stop=ext*(1-s*x)
                            if mode=="touch":
                                if (s>0 and lo<=stop) or (s<0 and hi>=stop): return min(op,stop) if s>0 else max(op,stop)
                                ext=max(ext,hi) if s>0 else min(ext,lo)
                            else:
                                ext=max(ext,cl) if s>0 else min(ext,cl)
                                if (cl-ext*(1-s*x))*s<0: return cl
                return None
            for lbl,filt in (("tous",lambda i:True),("zone",lambda i:zone(i,s))):
                res={"touch":[],"h1close":[]}
                for i in range(50,len(D)-91):
                    if not filt(i): continue
                    r=run(i,"D1")
                    if r is None: continue
                    for m in res:
                        p=run(i,m)
                        if p is not None: res[m].append(((p/r-1) if s>0 else (r/p-1))*100)
                print(side,pct,lbl,*(f"{m}: n={len(v)} moy={st.mean(v):+.2f} med={st.median(v):+.2f} mieux={100*sum(a>0 for a in v)/len(v):.0f}%" for m,v in res.items() if v),sep=" | ")
