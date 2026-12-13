package fr.ses10doigts.tradeIO5.service.macro;

import fr.ses10doigts.tradeIO5.model.dto.market.OrderBookSnapshot;
import fr.ses10doigts.tradeIO5.service.connector.apiclient.marketdata.BinanceOrderBookApiClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Zones de liquidité BTC pour la page Macro (lecture seule) : ordres en attente du carnet public Binance, cumulés par tranche de prix.
 * Instantané, sans historique ; partagé entre utilisateurs et gardé en mémoire {@link #TTL}.
 */
@Service
@RequiredArgsConstructor
public class MacroLiquidityService {

    static final Duration TTL = Duration.ofMinutes(1);
    static final String PAIR = "BTCUSDC";
    /** Largeur d'une tranche, en USDC. */
    static final double STEP = 250;
    /** Distance maximale au cours retenue. */
    static final double RANGE = 0.10;
    private static final int DEPTH = 5000;

    /** Tranche [price, price + step[ et montant en attente, en USDC. */
    public record Wall(double price, double amount) {
    }

    /** {@code price} nul et listes vides si le carnet est indisponible. Tranches par prix croissant. */
    public record Liquidity(Instant asOf, Double price, double step, List<Wall> bids, List<Wall> asks) {
    }

    private final BinanceOrderBookApiClient client;
    private Liquidity cached;

    public synchronized Liquidity liquidity() {
        Instant now = Instant.now();
        if (cached == null || cached.price() == null || cached.asOf().plus(TTL).isBefore(now)) {
            cached = group(now, client.getOrderBook(PAIR, DEPTH));
        }
        return cached;
    }

    static Liquidity group(Instant asOf, OrderBookSnapshot book) {
        if (book == null || book.bids().isEmpty() || book.asks().isEmpty()) {
            return new Liquidity(asOf, null, STEP, List.of(), List.of());
        }
        double mid = (book.bids().getFirst().price().doubleValue() + book.asks().getFirst().price().doubleValue()) / 2;
        return new Liquidity(asOf, mid, STEP, walls(book.bids(), mid), walls(book.asks(), mid));
    }

    private static List<Wall> walls(List<OrderBookSnapshot.OrderBookLevel> levels, double mid) {
        Map<Double, Double> byStep = new TreeMap<>();
        for (OrderBookSnapshot.OrderBookLevel level : levels) {
            double price = level.price().doubleValue();
            if (Math.abs(price - mid) <= mid * RANGE) {
                byStep.merge(Math.floor(price / STEP) * STEP, price * level.quantity().doubleValue(), Double::sum);
            }
        }
        return byStep.entrySet().stream().map(e -> new Wall(e.getKey(), e.getValue())).toList();
    }
}
