package fr.ses10doigts.tradeIO5.service.mcp;

import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Protège les exchanges d'un agent en boucle, pour les tools qui les sollicitent : réponse rejouée pendant {@link #TTL}
 * (échecs partiels compris, que les caches soldes / frais ne retiennent pas), et au plus {@link #MAX_PER_MINUTE} calculs
 * par utilisateur et par minute. Les calculs d'un même utilisateur sont sérialisés.
 */
@Slf4j
@Component
public class McpCallGuard {

    public static final Duration TTL = Duration.ofSeconds(60);
    public static final int MAX_PER_MINUTE = 10;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private record Cached(String value, Instant at) {
    }

    private static final class UserState {
        private final Map<String, Cached> answers = new ConcurrentHashMap<>();
        private final Deque<Instant> computations = new ArrayDeque<>();
    }

    private final DomainClock clock;
    private final Map<Long, UserState> users = new ConcurrentHashMap<>();

    public McpCallGuard(DomainClock clock) {
        this.clock = clock;
    }

    /** @throws McpToolException budget de calculs épuisé */
    public String call(Long userId, String key, Supplier<String> computation) {
        UserState state = users.computeIfAbsent(userId, id -> new UserState());
        synchronized (state) {
            Instant now = clock.now();
            state.answers.values().removeIf(c -> !c.at().plus(TTL).isAfter(now));
            Cached cached = state.answers.get(key);
            if (cached != null) {
                return cached.value();
            }
            while (!state.computations.isEmpty() && !state.computations.getFirst().plus(WINDOW).isAfter(now)) {
                state.computations.removeFirst();
            }
            if (state.computations.size() >= MAX_PER_MINUTE) {
                long wait = Duration.between(now, state.computations.getFirst().plus(WINDOW)).toSeconds() + 1;
                log.warn("MCP : budget d'appels exchange épuisé user={}", userId);
                throw new McpToolException("Trop d'appels : réessayer dans " + wait + " s");
            }
            state.computations.addLast(now);
            String value = computation.get();
            state.answers.put(key, new Cached(value, clock.now()));
            return value;
        }
    }
}
