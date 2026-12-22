package fr.ses10doigts.tradeIO5.service.dca.atr;

import fr.ses10doigts.tradeIO5.service.tree.trend.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

public class TrendConflict {
    static int dir(TrendRegime x) {return x==TrendRegime.UP ? 1 : x==TrendRegime.DOWN ? -1 : 0;}
    public static void main(String[] args) throws Exception {
        System.out.println("asset,date,newMix,source,regState,smaState,otherState,regScore,closeMinusSmaInATR,otherSupportOldPrev,otherSupportOld,flipLT30,daysToFlipLT30,priceChangePct30,otherSupportOldD1,otherSupportOldD2,otherSupportOldD3,priceChangePct3");
        for (String asset:List.of("BTC","ETH","PAXG")) {
            var data=RainbowAtrTrendBenchMain.load(Path.of("tools/rainbow-replay/data/d1_"+asset+".csv"),asset)
                 .stream().filter(m->!TrendStudy.day(m).isAfter(TrendStudy.END)).toList();
            var ds=RainbowAtrDataset.fromMarketData(data);
            var p=TrendMixCalculator.Params.defaults();
            double[] sma=ds.sma(p.smaPeriod()), atr=ds.atr(p.atrPeriod());
            var r=TrendMixCalculator.compute(data,sma,atr,p);
            int[] d=TrendMixKpi.directions(r.regime(),ds.size()-1);
            for (int i=1;i<ds.size();i++) {
                var day=TrendStudy.day(data.get(i));
                if (day.getYear()<2021 || d[i-1]*d[i]!=-1) continue;
                boolean bySma=r.source()[i]==TrendMixCalculator.Source.SMA;
                int other=dir(bySma?r.regression()[i]:r.sma()[i]);
                double[] old=new double[5];
                for(int j=i-1;j<=i+3 && j<ds.size();j++)
                    old[j-i+1]=d[i-1]*(bySma?r.score()[j]/p.enter():(ds.close(j)-sma[j])/(atr[j]*p.atrMultiplier()));
                int lag=0;
                for(int j=i+1;j<i+30 && j<ds.size();j++) if (d[j]==d[i-1]) {lag=j-i; break;}
                System.out.printf(Locale.ROOT,"%s,%s,%s,%s,%s,%s,%s,%.5f,%.5f,%.5f,%.5f,%s,%s,%s,%.5f,%.5f,%.5f,%.2f%n",
                    asset,day,r.regime()[i],r.source()[i],r.regression()[i],r.sma()[i],
                    other==0?"neutral":other==d[i]?"agreement":"conflict",r.score()[i],(ds.close(i)-sma[i])/atr[i],
                    old[0],old[1],i+30<ds.size()? (lag>0?"yes":"no"):"NA",lag>0?""+lag:"",
                    i+30<ds.size()?String.format(Locale.ROOT,"%.2f",100*(ds.close(i+30)/ds.close(i)-1)):"",old[2],old[3],old[4],i+3<ds.size()?100*(ds.close(i+3)/ds.close(i)-1):Double.NaN);
            }
        }
    }
}
