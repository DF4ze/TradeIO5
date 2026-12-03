package fr.ses10doigts.tradeIO5.service.tree.event.engine;

import fr.ses10doigts.tradeIO5.model.enumerate.market.ExecutionMode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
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
