package fr.ses10doigts.tradeIO5.service.tree.event.engine;

import fr.ses10doigts.tradeIO5.model.enumerate.market.ExecutionMode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class EventStoreRegistry {

    private final InMemoryEventStore inMemoryStore;
    private final JpaEventStore jpaStore;

    public EventStore forMode(ExecutionMode mode) {
        return switch (mode) {
            case LIVE -> jpaStore;
            case DEV, BACKTEST -> inMemoryStore;
        };
    }
}
