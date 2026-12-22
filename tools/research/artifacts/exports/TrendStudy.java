package fr.ses10doigts.tradeIO5.service.dca.atr;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.service.tree.trend.*;
import static fr.ses10doigts.tradeIO5.service.tree.trend.TrendRegime.*;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.IntStream;

/** Comparaison descriptive hors ligne. Aucune connexion et aucune action de trading. */
public class TrendStudy {
    static final LocalDate END = LocalDate.parse("2026-09-23");

    static TrendRegime[] donchian(RainbowAtrDataset d, int period) {
        TrendRegime[] out = new TrendRegime[d.size()];
        TrendRegime state = RANGE;
        for (int i = period; i < d.size(); i++) {
            double hi = Double.NEGATIVE_INFINITY, lo = Double.POSITIVE_INFINITY;
            for (int j = i - period; j < i; j++) {
                hi = Math.max(hi, d.high(j));
                lo = Math.min(lo, d.low(j));
            }
            if (d.close(i) > hi) state = UP;
            if (d.close(i) < lo) state = DOWN;
            out[i] = state;
        }
        return out;
    }

    static TrendRegime[] ema(RainbowAtrDataset d) {
        TrendRegime[] out = new TrendRegime[d.size()];
        double fast = d.close(0), slow = fast;
        for (int i = 1; i < d.size(); i++) {
            fast += (d.close(i) - fast) * 2 / 21;
            slow += (d.close(i) - slow) * 2 / 51;
            if (i >= 49) out[i] = fast > slow ? UP : fast < slow ? DOWN : RANGE;
        }
        return out;
    }

    static TrendRegime[] supertrend(RainbowAtrDataset d) {
        TrendRegime[] out = new TrendRegime[d.size()];
        double[] a = d.atr(10);
        double upper = Double.POSITIVE_INFINITY, lower = Double.NEGATIVE_INFINITY;
        TrendRegime state = DOWN;
        for (int i = 9; i < d.size(); i++) {
            double mid = (d.high(i) + d.low(i)) / 2;
            double hi = mid + 3*a[i], lo = mid - 3*a[i];
            if (hi < upper || d.close(i-1) > upper) upper = hi;
            if (lo > lower || d.close(i-1) < lower) lower = lo;
            if (i > 9) {
                if (state == DOWN && d.close(i) > upper) state = UP;
                else if (state == UP && d.close(i) < lower) state = DOWN;
            }
            out[i] = state;
        }
        return out;
    }

    static TrendRegime[] filterER(RainbowAtrDataset d, TrendRegime[] mix) {
        TrendRegime[] out = new TrendRegime[d.size()];
        TrendRegime state = RANGE;
        for (int i = 20; i < d.size(); i++) {
            double path = 0;
            for (int j = i-19; j <= i; j++) path += Math.abs(d.close(j)-d.close(j-1));
            double er = path > 0 ? Math.abs(d.close(i)-d.close(i-20))/path : 0;
            if (er >= 0.25 && (mix[i] == UP || mix[i] == DOWN)) state = mix[i];
            out[i] = state;
        }
        return out;
    }

    static Map<String,TrendRegime[]> signals(List<MarketData> data) {
        RainbowAtrDataset d = RainbowAtrDataset.fromMarketData(data);
        var p = TrendMixCalculator.Params.defaults();
        var mix = TrendMixCalculator.compute(data,d.sma(p.smaPeriod()),d.atr(p.atrPeriod()),p);
        var q = new TrendMixCalculator.Params(p.shortWindow(),p.mediumWindow(),p.longWindow(),p.slopeScale(),
                p.enter(),p.exit(),p.confirm(),p.smaPeriod(),p.atrPeriod(),p.atrMultiplier(),false,false);
        Map<String,TrendRegime[]> all = new LinkedHashMap<>();
        all.put("Mix", mix.regime());
        all.put("MixClose", TrendMixCalculator.compute(data,d.sma(q.smaPeriod()),d.atr(q.atrPeriod()),q).regime());
        all.put("MixER20", filterER(d,mix.regime()));
        all.put("RegressionMix", mix.regression());
        all.put("SMAMix", mix.sma());
        all.put("EMA20/50", ema(d));
        all.put("Supertrend10x3", supertrend(d));
        all.put("Donchian20", donchian(d,20));
        all.put("Donchian55", donchian(d,55));
        return all;
    }

    static LocalDate day(MarketData m) {return m.getTimestamp().atZone(ZoneOffset.UTC).toLocalDate();}

    public static void main(String[] args) throws Exception {
        System.out.println("asset,from,to,method,switches,perYear,shortRuns,medianDays,swingK7,majorK7,topLag,bottomLag,majorTops,majorBottoms,missed,swingPct,majorPct,swingK7Lag1");
        for (String asset : List.of("BTC","ETH","PAXG")) {
            var data = RainbowAtrTrendBenchMain.load(Path.of("tools/rainbow-replay/data/d1_"+asset+".csv"),asset)
                    .stream().filter(m -> !day(m).isAfter(END)).toList();
            int n = data.size();
            if (!day(data.getLast()).equals(END)) throw new IllegalStateException("Data end");
            for (int i=1;i<n;i++) if (!day(data.get(i-1)).plusDays(1).equals(day(data.get(i)))) throw new IllegalStateException("D1 gap");
            var ds = RainbowAtrDataset.fromMarketData(data);
            double[] close = IntStream.range(0,n).mapToDouble(ds::close).toArray();
            double a = ZigZag.medianAtrPct(ds);
            var sw = ZigZag.pivots(close,0,n-1,ZigZag.C_SWING*a);
            var ma = ZigZag.pivots(close,0,n-1,ZigZag.C_MAJOR*a);
            var all = signals(data);
            for (int len : new int[]{n/3, n/2, n-60}) {
                signals(data.subList(0,len)).forEach((name,partial) -> {
                    if (!Arrays.equals(partial,Arrays.copyOf(all.get(name),len))) throw new IllegalStateException(name);
                });
            }
            for (String window : List.of("2021-01-01/2026-09-23","2021-01-01/2023-12-31","2024-01-01/2026-09-23")) {
                int from = (int)(LocalDate.parse(window.substring(0,10)).toEpochDay()-day(data.getFirst()).toEpochDay());
                int to = (int)(LocalDate.parse(window.substring(11)).toEpochDay()-day(data.getFirst()).toEpochDay());
                all.forEach((name,series) -> {
                    var k = TrendMixKpi.compute(close,series,null,sw,ma,from,to);
                    if (k.dir()[from] == 0) throw new IllegalStateException("Warmup "+asset+name);
                    var major = TrendMixKpi.compute(close,series,null,ma,ma,from,to);
                    var lagged = new TrendRegime[n];
                    System.arraycopy(series,0,lagged,1,n-1);
                    double lag1 = TrendMixKpi.compute(close,lagged,null,sw,ma,from,to).accord();
                    var tops = k.fronts().stream().filter(f->f.high()).mapToInt(f->f.lag()).summaryStatistics();
                    System.out.printf(Locale.ROOT,"%s,%s,%s,%s,%d,%.2f,%d,%.1f,%.4f,%.4f,%.2f,%.2f,%d,%d,%d,%.2f,%.2f,%.4f%n",
                            asset, day(data.get(from)),day(data.get(to)),name,k.switches(),k.switches()/k.years(),
                            k.bearInBull().size()+k.bullInBear().size(),k.medianSegment(),k.accord(),major.accord(),
                            tops.getCount()==0?Double.NaN:tops.getAverage(),k.bottomLag(),tops.getCount(),k.fronts().size()-tops.getCount(),
                            k.fronts().stream().filter(f->f.missed()).count(),450*a,800*a,lag1);
                });
            }
        }
    }
}
