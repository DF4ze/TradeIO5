"""Bande ATR adaptative du Mix, simulation Rainbow D1 uniquement."""
import csv
import shutil
import sys
from pathlib import Path
from tools.research import rainbow_economic as eco, rainbow_economic_setup as setup
from tools.research import trend_decay as dec, trend_wick_alert as w

ROOT = Path("target/rainbow-bands")
PREVIOUS = Path("target/rainbow-economic")
LAST = "2026-09-23"
BASE = {"BTC": "S75", "ETH": "SlowRebuy", "PAXG": "S75"}
ADAPT = ("Guard", "Smooth", "Wide", "Shock", "Dual", "Fast", "Wick", "Strong", "Pressure")
CONTROLS = ("Fix050","Fix075","Fix100","Fix125","Fix150","Fix175","Fix225","ForceOnly","RiskOnly")
CONSTANT = ("Asym125","Asym050")
STARTS = ("2021-01-01","2022-01-01","2023-01-01","2023-10-01","2024-01-01",
          "2024-04-01","2024-07-01","2025-01-01")
SIGNAL = setup.TEST / "BandSignalReplay.java"
ENGINE = setup.TEST / "BandEngine.java"
RUNNER = setup.TEST / "RainbowBandsTest.java"


def width(rule, normal, level, pressure, force, attack):
    """Résistance haute = bande large. Guard ne resserre que sur attaque en clôture."""
    if rule.startswith("Fix"):
        return int(rule[3:])/100
    if rule in ("Strong","ForceOnly"):
        level = force
    if rule in ("Pressure","RiskOnly"):
        level = 1 - pressure
    if rule == "Shock":
        return normal if not attack or pressure < .5 else .75 + (normal-.75)*level
    floor = .50 if rule in ("Fast","ForceOnly","RiskOnly") else .75
    ceiling = 2.25 if rule == "Wide" else 1.75
    value = floor + (ceiling-floor)*level
    if rule in ("Guard", "Dual", "Wide") and not attack:
        return max(normal, value)
    if rule == "Wick" and not attack:
        return max(2., value)
    return value


def replay(rows, asset, rule):
    # Même priorité de la régression et même mémoire SMA que TrendMixCalculator.
    period, normal = (100, 1.75) if asset == "ETH" else (75, 1.25)
    if rule == "Mix":
        period, normal = 100, 1.25
    current = last_reg = sma = start = 0
    policy = dec.Policy(10, "price")
    for i, row in enumerate(rows):
        before, old = sma, current
        reg = row["regression"]
        mu = row["means"][period]
        down = up = normal
        level = force = pressure = ""
        if mu is not None:
            if rule in CONSTANT and row["date"] >= w.t.DAYS[0]:
                down = int(rule[4:])/100
            if rule in ADAPT + CONTROLS and row["date"] >= w.t.DAYS[0] and old:
                side = -old
                p = w.PLANS[asset][0 if side == 1 else 1]
                force, pressure = row["support"][side, p]
                _, level = policy(rows, i, start, side, p, {"index": i})
                attack = side * (row["close"] - row["means"][p]) > 0
                k = width(rule, normal, level, pressure, force, attack)
                if old == 1:
                    down = k
                elif rule == "Dual":
                    up = k
            hit_down = row["low"] < mu - down * row["atr"]
            hit_up = row["close"] > mu + up * row["atr"]
            if hit_down and hit_up:
                sma = 1 if row["close"] >= mu else -1
            elif hit_up:
                sma = 1
            elif hit_down:
                sma = -1
        if reg and reg != last_reg:
            current = reg
        elif sma and (not reg or sma != before):
            current = sma
        if reg:
            last_reg = reg
            current = current or reg
        if current != old:
            start = i
        if row["date"] >= w.t.DAYS[0]:
            assert current in (-1, 1)
            yield (asset, rule, row["date"], current, down, up, force, pressure, level)


def features():
    with (ROOT/"bands.csv").open("w", newline="") as out:
        writer = csv.writer(out)
        for asset, prior in BASE.items():
            rows, mix = w.prepare(asset)
            for rule in ("Mix", prior, *ADAPT, *CONTROLS, *CONSTANT):
                signals = list(replay(rows,asset,rule))
                if rule == "Mix":
                    assert [x[3] for x in signals] == mix, asset
                writer.writerows(signals)


def scenarios():
    for venue in ("ONE", "REV", "KRA"):
        for asset in (["PAXG"] if venue=="KRA" else ["BTC","ETH","BTC-ETH"]):
            previous = ":".join(BASE[a] for a in asset.split("-"))
            for method in ("Mix", previous, *ADAPT):
                for start, end in (("2021-01-01","2023-12-31"), ("2024-01-01", LAST)):
                    yield [venue,asset,start,end,2000 if "-" in asset else 1000,method,1]


def jobs(name, rows):
    with (ROOT / (name+".csv")).open("w",newline="") as file:
        csv.writer(file).writerows(rows)


def replace(text, old, new):
    assert text.count(old) == 1, old
    return text.replace(old, new)


def generate():
    src = Path("src/main/java") / setup.PACKAGE
    sig = (src / "LinkSignalReplay.java").read_text(encoding="utf-8")
    # Garder les types Config, Audit et Prepared de la classe originale.
    sig = sig[:sig.index("public final class LinkSignalReplay")] + (
        "final class BandSignalReplay {\n" + next(line for line in sig.splitlines() if "double EPSILON =" in line)
        + "\n" + sig[sig.index("    private final Config cfg;"):])
    sig = replace(sig, "import java.util.List;", "import java.util.List;\nimport fr.ses10doigts.tradeIO5.service.expert.simulation.LinkSignalReplay.*;")
    sig = replace(sig, "LinkSignalReplay(Config cfg)", "BandSignalReplay(Config cfg)")
    sig = replace(sig, "this.regime = regimes(cfg);", "this.regime = RainbowBandsTest.regimes(cfg);")
    engine = (src / "MultiLinkReplayEngine.java").read_text(encoding="utf-8").replace("MultiLinkReplayEngine","BandEngine")
    engine = replace(engine, "SizingCore.decide(asset, p.demand(), tradable, ledger,", "RainbowBandsTest.size(asset, p, tradable, ledger,")
    engine = replace(engine, "Map<Long, LinkSignalReplay>", "Map<Long, BandSignalReplay>")
    engine = replace(engine, "LinkSignalReplay replay = new LinkSignalReplay(", "BandSignalReplay replay = new BandSignalReplay(")
    test = Path("tools/research/RainbowEconomicTest.java.in").read_text(encoding="utf-8")
    test = test.replace("RainbowEconomicTest","RainbowBandsTest").replace("StudyEngine","BandEngine").replace("target/rainbow-economic","target/rainbow-bands")
    test = replace(test, "import org.junit.jupiter.api.Test;", """import org.junit.jupiter.api.Test;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendRegime;""")
    test = replace(test, "    static void load() throws Exception {", """    static final Map<String,Map<LocalDate, TrendRegime>> bands = new HashMap<>();
    static final Map<String, TrendRegime[]> cache = new HashMap<>();
    static final Map<String, String> labels = new HashMap<>();

    static TrendRegime[] regimes(LinkSignalReplay.Config cfg) {
        String asset = DS.entrySet().stream().filter(e -> e.getValue()==cfg.ds()).findFirst().orElseThrow().getKey();
        String key = asset + "/" + labels.get(asset);
        return cache.computeIfAbsent(key, k -> {
            assertTrue(cfg.priceOverride().isEmpty());
            var raw = LinkSignalReplay.regimes(cfg);
            var custom = bands.get(k);
            int matched=0;
            for (int i=0;i<raw.length;i++) {
                LocalDate date=day(cfg.candles().get(i));
                var value=custom.get(date);
                if(value==null) {
                    assertTrue(date.isBefore(LocalDate.of(2021,1,1)));
                    continue;
                }
                matched++;
                if(Set.of("Mix","S75","SlowRebuy").contains(labels.get(asset))) assertEquals(raw[i],value,k+" "+date);
                else raw[i]=value;
            }
            assertEquals(custom.size(),matched);
            return raw;
        });
    }

    static void load() throws Exception {
        for(String line:Files.readAllLines(ROOT.resolve("bands.csv"))) {
            var p=line.split(",");
            bands.computeIfAbsent(p[0]+"/"+p[1], k->new HashMap<>()).put(LocalDate.parse(p[2]),z(p,3)==1?TrendRegime.UP:TrendRegime.DOWN);
        }""")
    test = replace(test, "String method=parts", "String labelMethod=parts")
    test = replace(test, '            if (method.equals("S75Rebuy")', '''            labels.put(a,labelMethod);
            String method=Set.of("Mix","S75","SlowRebuy").contains(labelMethod)?labelMethod:(a.equals("ETH")?"SlowRebuy":"S75");
            if (method.equals("S75Rebuy")''')
    for file, text in [(SIGNAL,sig),(ENGINE,engine),(RUNNER,test)]:
        setup.write(file,text)


def prepare():
    ROOT.mkdir(exist_ok=True,parents=True)
    if any((ROOT / x).exists() for x in ("checks.csv","rebuy.csv","dates.csv","wallet.csv")):
        raise FileExistsError("Préparer un dossier de résultats neuf avant de recommencer.")
    for name in ("presets.csv","strength.csv"):
        shutil.copyfile(PREVIOUS/name,ROOT/name)
    features()
    jobs("jobs",scenarios())
    generate()


def clean():
    for path in (SIGNAL,ENGINE,RUNNER):
        setup.write(path)


def summarize(stage):
    eco.ROOT = ROOT
    totals, events = eco.compute(stage)
    results = eco.enrich(totals, events)
    by = eco.defaultdict(list)
    for e in events:
        if e["bearDays"] != "" and e["bearDays"] < 30 and e["delta60"] != "":
            by[eco.key(e)].append(e["delta60"])
    for r in results:
        series = by[eco.key(r)]
        r.update(flip60=len(series),badFlip60=sum(x<0 for x in series),
                 flipLoss60=round(sum(-x for x in series if x<0),3))
    eco.write(stage+"-results",results)
    if stage=="detail":
        eco.timing()
    print(len(results), "simulations,", sum(r["n60"] for r in results), "ventes à 60 jours")


def robust_jobs():
    for venue in ("ONE", "REV", "KRA"):
        for asset in (["PAXG"] if venue=="KRA" else ["BTC","ETH","BTC-ETH"]):
            previous = ":".join(BASE[a] for a in asset.split("-"))
            candidates = {"BTC": ("Guard","Wide","Fast"), "PAXG": ("Guard","Wide","Fast"),
                          "ETH": ("Guard","Wide","Fast","Shock"),
                          "BTC-ETH": ("S75:Guard","S75:Wide","S75:Fast","S75:Shock","Wide",
                                      "Wide:Fast","Guard:Fast","Fast","Guard")}[asset]
            factor = 2 if "-" in asset else 1
            for method in ("Mix",previous,*candidates):
                if ":" in method and method != previous:
                    yield [venue,asset,"2021-01-01","2023-12-31",2000,method,1]
                for start in STARTS:
                    for budget in ((500,1000,2000) if start=="2024-01-01" else (1000,)):
                        if start=="2024-01-01" and budget==1000 and (":" not in method or method==previous):
                            continue
                        yield [venue,asset,start,LAST,budget*factor,method,int(start=="2024-01-01" and budget==1000)]


def detail():
    summarize("detail")
    jobs("checks",robust_jobs())


def controls():
    rows = []
    for venue in ("ONE","REV","KRA"):
        for asset in (["PAXG"] if venue=="KRA" else ["BTC","ETH","BTC-ETH"]):
            for rule in CONTROLS:
                method = "S75:"+rule if asset=="BTC-ETH" else rule
                for start,end in (("2021-01-01","2023-12-31"),("2024-01-01", LAST)):
                    rows.append([venue,asset,start,end,1000 if asset!="BTC-ETH" else 2000,method,1])
    jobs("rebuy", rows)


def dates():
    rows = []
    for venue in ("ONE","REV"):
        for asset in ("ETH","BTC-ETH"):
            factor = 1 if asset=="ETH" else 2
            for rule in ("Fix050","Fix125","ForceOnly","RiskOnly",*CONSTANT):
                method = "S75:"+rule if asset=="BTC-ETH" else rule
                for start in STARTS:
                    for budget in ((500,1000,2000) if start=="2024-01-01" else (1000,)):
                        if rule not in CONSTANT and start=="2024-01-01" and budget==1000:
                            continue
                        rows.append([venue,asset,start,LAST,budget*factor,method,int(start=="2024-01-01" and budget==1000)])
    jobs("dates", rows)


def partition():
    # Deux fins différentes pour les départs de 2021. Seule la fenêtre courte
    # a des omissions individuelles, séparer avant le regroupement par date initiale.
    from datetime import date
    from itertools import islice
    with (ROOT/"checks-result.csv").open("rb") as f, (ROOT/"short.csv").open("wb") as s, (ROOT/"long.csv").open("wb") as l:
        header = next(f)
        s.write(header)
        l.write(header)
        for venue,assets,start,end,cash,method,_ in robust_jobs():
            count = ((date.fromisoformat(end) - date.fromisoformat(start)).days+1)*len(assets.split("-"))
            first = next(f)
            assert first.startswith(f"{venue},{assets},{start},{cash},{method},".encode())
            dest = s if end!=LAST else l
            dest.write(first)
            dest.writelines(islice(f,count-1))
        assert not f.read(1)
    with (ROOT/"checks-result-cf.csv").open("rb") as f, (ROOT/"short-cf.csv").open("wb") as s, (ROOT/"long-cf.csv").open("wb") as l:
        header=next(f)
        s.write(header)
        l.write(header)
        for line in f:
            (s if line.split(b",",3)[2]==b"2021-01-01" else l).write(line)


def finish():
    partition()
    summarize("short")
    summarize("long")
    summarize("rebuy-result")
    summarize("dates-result")
    eco.timing(("detail","rebuy-result","dates-result"))
    totals, sales = [], []
    for stage in ("detail","short","long","rebuy-result","dates-result"):
        totals.extend(eco.read(stage+"-results"))
        sales.extend(e for e in eco.read(stage+"-events") if e["delta30"]!="")
    def ident(r):
        return eco.key(r)+(r['end'],)
    assert len(set(map(ident,totals))) == len(totals)
    eco.ROOT = PREVIOUS
    archive = {ident(r):r for r in eco.read("all-runs")}
    checked = 0
    for r in totals:
        old = archive.get(ident(r))
        if old is not None and r["method"] in ("Mix","S75","SlowRebuy","S75:SlowRebuy"):
            checked+=1
            for field in ("returnPct","maxDD","cost","final","shortRuns","exits","qtyBTC","qtyETH","qtyPAXG"):
                assert r[field]==old[field],(ident(r),field,r[field],old[field])
            if int(old["n60"]) and int(r["n60"]):
                assert r["grossLoss60"]==old["grossLoss60"]
    print(checked,"références identiques au dernier benchmark")
    eco.ROOT = ROOT
    eco.write("all-runs",totals)
    eco.write("all-exits",sales)
    print(len(totals),len(sales),sum(bool(r["delta60"]) for r in sales))


if __name__=="__main__":
    {"prepare":prepare, "detail":detail, "controls":controls, "dates":dates, "finish":finish, "clean":clean}[sys.argv[1]]()
