package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.enumerate.WebProviderCode;
import fr.ses10doigts.tradeIO5.model.enumerate.market.MarketDataSource;

/** Exchange des candles du signal d'un lien = exchange du wallet (le signal est lu là où l'ordre sera passé). */
public final class LiveCandleSource {

    private LiveCandleSource() {
    }

    /** {@code null} si le wallet n'est pas rattaché à un exchange de marché de confiance (testnet inclus : prix non réels). */
    public static MarketDataSource of(Wallet wallet) {
        return wallet == null ? null : forProvider(wallet.getWebProviderCode());
    }

    /** Source unique « exchange -> client de bougies publiques » ; {@code null} pour un exchange sans bougies. */
    public static MarketDataSource forProvider(WebProviderCode code) {
        if (code == null) {
            return null;
        }
        return switch (code) {
            case BINANCE -> MarketDataSource.BINANCE;
            case KRAKEN -> MarketDataSource.KRAKEN;
            case OKX -> MarketDataSource.OKX;
            case REVOLUT_X -> MarketDataSource.REVOLUT_X;
            case ONE_TRADING -> MarketDataSource.ONE_TRADING;
            case BITVAVO -> MarketDataSource.BITVAVO;
            case GATE_EU -> MarketDataSource.GATE_EU;
            default -> null;
        };
    }
}
