package fr.ses10doigts.tradeIO5.service.support.dataset;

import fr.ses10doigts.tradeIO5.model.dto.market.MarketData;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketDatasetRequest;
import fr.ses10doigts.tradeIO5.model.dto.market.MarketDataset;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TimeFrame;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class InMemoryMarketDataGenerator {

    private InMemoryMarketDataGenerator() {}

    /**
     * Marché en tendance haussière simple et régulière
     * Utile pour EMA / MACD
     */
    public static MarketDataset simpleUptrend(MarketDatasetRequest request) {
        TimeFrame timeFrame = request.timeFrame();
        int lookBack = request.lookBack();

        List<MarketData> data = new ArrayList<>();

        Instant startTime = request.endTime().minus((long) request.timeFrame().getAmount() * request.lookBack(), request.timeFrame().getUnit() );
        BigDecimal price = BigDecimal.valueOf(100);

        for (int i = 0; i < lookBack; i++) {

            BigDecimal open = price;
            BigDecimal close = price.add(BigDecimal.valueOf(1)); // hausse régulière
            BigDecimal high = close.add(BigDecimal.valueOf(0.5));
            BigDecimal low  = open.subtract(BigDecimal.valueOf(0.5));
            BigDecimal volume = BigDecimal.valueOf(1000 + i * 10L);

            data.add(MarketData.builder()
                    .timeFrame(timeFrame)
                    .timestamp(startTime.plus((long) timeFrame.getAmount() * i, timeFrame.getUnit()))
                    .open(open)
                    .high(high)
                    .low(low)
                    .close(close)
                    .volume(volume)
                    .build()
            );

            price = close;
        }

        if( data.isEmpty() )
            log.error("Error generating data!!!");
        else
            log.debug("UP_TREND : Generated values startTime at {} end at {}", data.get(0).getClose(), data.get(data.size()-1).getClose());

        return MarketDataset.builder()
                .timeFrame(timeFrame)
                .marketDatas(data)
                .build();
    }

    public static MarketDataset flatMarket(MarketDatasetRequest request) {
        TimeFrame timeFrame = request.timeFrame();
        int lookback = request.lookBack();

        List<MarketData> data = new ArrayList<>();

        Instant startTime = request.endTime().minus((long) request.timeFrame().getAmount() * request.lookBack(), request.timeFrame().getUnit());
        BigDecimal price = BigDecimal.valueOf(100);

        for (int i = 0; i < lookback; i++) {

            BigDecimal open = price;
            BigDecimal close = price.add(BigDecimal.valueOf(0)); // Flat
            BigDecimal high = close.add(BigDecimal.valueOf(0.5));
            BigDecimal low  = open.subtract(BigDecimal.valueOf(0.5));
            BigDecimal volume = BigDecimal.valueOf( 1000 + i * 10L);

            data.add(MarketData.builder()
                    .timeFrame(timeFrame)
                    .timestamp(startTime.plus((long) timeFrame.getAmount() * i, timeFrame.getUnit()))
                    .open(open)
                    .high(high)
                    .low(low)
                    .close(close)
                    .volume(volume)
                    .build()
            );

            price = close;
        }

        if( data.isEmpty() )
            log.error("Error generating data!!!");
        else
            log.debug("FLAT_MARKET : Generated values start at {} end at {}", data.get(0).getClose(), data.get(data.size()-1).getClose());

        return MarketDataset.builder()
                .timeFrame(timeFrame)
                .marketDatas(data)
                .build();
    }

    public static MarketDataset downtrend(MarketDatasetRequest request) {
        TimeFrame timeFrame = request.timeFrame();
        int lookback = request.lookBack();

        List<MarketData> data = new ArrayList<>();

        Instant startTime = request.endTime().minus((long) request.timeFrame().getAmount() * request.lookBack(), request.timeFrame().getUnit());
        BigDecimal price = BigDecimal.valueOf(100);

        for (int i = 0; i < lookback; i++) {

            BigDecimal open = price;
            BigDecimal close = price.add(BigDecimal.valueOf(-1)); // baisse régulière
            BigDecimal high = close.add(BigDecimal.valueOf(0.5));
            BigDecimal low  = open.subtract(BigDecimal.valueOf(0.5));
            BigDecimal volume = BigDecimal.valueOf( 1000 + i * 10L);

            data.add(MarketData.builder()
                    .timeFrame(timeFrame)
                    .timestamp(startTime.plus((long) timeFrame.getAmount() * i, timeFrame.getUnit()))
                    .open(open)
                    .high(high)
                    .low(low)
                    .close(close)
                    .volume(volume)
                    .build()
            );

            price = close;
        }

        if( data.isEmpty() )
            log.error("Error generating data!!!");
        else
            log.debug("DOWN_TREND : Generated values start at {} end at {}", data.get(0).getClose(), data.get(data.size()-1).getClose());

        return MarketDataset.builder()
                .timeFrame(timeFrame)
                .marketDatas(data)
                .build();
    }

    public static MarketDataset volatileMarket(MarketDatasetRequest request) {
        return null;
    }
}