package fr.ses10doigts.tradeIO5.service.dca.atr;

import fr.ses10doigts.tradeIO5.service.tree.trend.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.*;

public class TrendGateStudy {
    enum Rule { MIX, ALL3, POSITIVE3, STRONG3, STRONG_UNTIL_RELEASE }
    record Run(TrendRegime[] result, int pending, int cancelled, int days, int maxDelay) {}
    static Run replay(TrendMixCalculator.Result mix, RainbowAtrDataset ds, int from, int loggingEnd, int n, Rule rule) {
        var p=TrendMixCalculator.Params.defaults();
        double[] sma=ds.sma(p.smaPeriod()), atr=ds.atr(p.atrPeriod());
        int[] dir=TrendMixKpi.directions(mix.regime(),n-1);
        TrendRegime[] out=Arrays.copyOf(mix.regime(),n);
        int current=dir[from-1], start=-1, pending=0, cancelled=0, days=0, maxDelay=0;
        boolean triggeredBySma=false;
        for(int i=from;i<n;i++){
            if(dir[i]==current){
                if(start>=0) cancelled++;
                start=-1;
            } else {
                if(start<0){
                    start=i;
                    triggeredBySma=mix.source()[i]==TrendMixCalculator.Source.SMA;
                }
                double support=current*(triggeredBySma?mix.score()[i]/p.enter():(ds.close(i)-sma[i])/(p.atrMultiplier()*atr[i]));
                boolean hold=switch(rule) {
                    case MIX -> false;
                    case ALL3 -> i-start<3;
                    case POSITIVE3 -> i-start<3 && support>0;
                    case STRONG3 -> i-start<3 && support>=1;
                    case STRONG_UNTIL_RELEASE -> support>=1;
                };
                if(!hold) {
                    current=dir[i];
                    start=-1;
                } else {
                    if(start==i) pending++;
                    days++;
                    maxDelay=Math.max(maxDelay,i-start+1);
                }
            }
            out[i]=current==1?TrendRegime.UP:TrendRegime.DOWN;
            if(loggingEnd==n && i>from && out[i]!=out[i-1] && dir[i]==dir[i-1])
                System.err.printf("%s %s %s%n",rule,Instant.ofEpochMilli(ds.time(i)).atZone(ZoneOffset.UTC).toLocalDate(),out[i]);
        }
        if(start>=0 && loggingEnd==n) throw new IllegalStateException("Unresolved at end");
        return new Run(out,pending,cancelled,days,maxDelay);
    }
    public static void main(String[] args) throws Exception {
        System.out.println("asset,rule,switches,shortRuns,pending,cancelled,daysHeld,maxDaysHeld,swingK7,majorK7,missed");
        for (String asset:List.of("BTC","ETH","PAXG")) {
            var data=RainbowAtrTrendBenchMain.load(Path.of("tools/rainbow-replay/data/d1_"+asset+".csv"),asset)
                 .stream().filter(m->!TrendStudy.day(m).isAfter(TrendStudy.END)).toList();
            int n=data.size();
            int from=(int)(LocalDate.of(2021,1,1).toEpochDay()-TrendStudy.day(data.getFirst()).toEpochDay());
            var ds=RainbowAtrDataset.fromMarketData(data);
            var p=TrendMixCalculator.Params.defaults();
            var r=TrendMixCalculator.compute(data,ds.sma(p.smaPeriod()),ds.atr(p.atrPeriod()),p);
            double[] close=IntStream.range(0,n).mapToDouble(ds::close).toArray();
            double a=ZigZag.medianAtrPct(ds);
            var sw=ZigZag.pivots(close,0,n-1,ZigZag.C_SWING*a);
            var ma=ZigZag.pivots(close,0,n-1,ZigZag.C_MAJOR*a);
            for (Rule rule:Rule.values()) {
                var v=replay(r,ds,from,n,n,rule);
                for (int end=from+7;end<n;end+=31)
                    if(!Arrays.equals(Arrays.copyOf(v.result(),end),replay(r,ds,from,n,end,rule).result()))
                        throw new IllegalStateException("Prefix changed");
                var k=TrendMixKpi.compute(close,v.result(),null,sw,ma,from,n-1);
                var m=TrendMixKpi.compute(close,v.result(),null,ma,ma,from,n-1);
                System.out.printf(Locale.ROOT,"%s,%s,%d,%d,%d,%d,%d,%d,%.4f,%.4f,%d%n",asset,rule,k.switches(),
                    k.bearInBull().size()+k.bullInBear().size(),v.pending(),v.cancelled(),v.days(),v.maxDelay(),
                    k.accord(),m.accord(),k.fronts().stream().filter(f->f.missed()).count());
            }
        }
    }
}
