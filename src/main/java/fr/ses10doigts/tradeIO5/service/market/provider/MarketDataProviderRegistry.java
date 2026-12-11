package fr.ses10doigts.tradeIO5.service.market.provider;

import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;
import fr.ses10doigts.tradeIO5.model.enumerate.market.TrendType;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.MarketDataApiClient;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.function.Function;

@Component
public class MarketDataProviderRegistry {

    private final Map<MarketDataSource, Function<Object, MarketDataProvider>> registry;

    public MarketDataProviderRegistry() {
        this.registry = Map.ofEntries(
                // InMemory
                Map.entry(MarketDataSource.MEMORY, param -> {
                    return new InMemoryMarketDataProvider((TrendType) param);
                }),
                // File
                Map.entry(MarketDataSource.FILE, param -> {
                    return new InFileMarketDataProvider((String) param);
                }),
                // Database (param optional)
                Map.entry(MarketDataSource.DATABASE, param -> {
                    return new InDatabaseMarketDataProvider();
                }),
                // Web : Binance (candles publiques, sans ApiCredential)
                Map.entry(MarketDataSource.BINANCE, param -> {
                    return new BinanceMarketDataProvider((MarketDataApiClient) param);
                }),
                // Web : Kraken (candles publiques, sans ApiCredential)
                Map.entry(MarketDataSource.KRAKEN, param -> {
                    return new KrakenMarketDataProvider((MarketDataApiClient) param);
                }),
                // Web : OKX (candles publiques, sans ApiCredential)
                Map.entry(MarketDataSource.OKX, param -> {
                    return new OkxMarketDataProvider((MarketDataApiClient) param);
                }),
                // Web : Revolut X (candles publiques, sans ApiCredential)
                Map.entry(MarketDataSource.REVOLUT_X, param -> {
                    return new PublicCandlesMarketDataProvider((MarketDataApiClient) param);
                }),
                // Web : One Trading (candles publiques, sans ApiCredential)
                Map.entry(MarketDataSource.ONE_TRADING, param -> {
                    return new PublicCandlesMarketDataProvider((MarketDataApiClient) param);
                }),
                // Web : Bitvavo (candles publiques, sans ApiCredential)
                Map.entry(MarketDataSource.BITVAVO, param -> {
                    return new PublicCandlesMarketDataProvider((MarketDataApiClient) param);
                }),
                // Web : Gate EU (candles publiques, sans ApiCredential)
                Map.entry(MarketDataSource.GATE_EU, param -> {
                    return new PublicCandlesMarketDataProvider((MarketDataApiClient) param);
                })
        );
    }

    public MarketDataProvider getProvider(MarketDataSource source, Object param) {
        Function<Object, MarketDataProvider> factory = registry.get(source);
        if (factory == null) {
            throw new IllegalStateException("No factory registered for source " + source);
        }
        return factory.apply(param);
    }
}
