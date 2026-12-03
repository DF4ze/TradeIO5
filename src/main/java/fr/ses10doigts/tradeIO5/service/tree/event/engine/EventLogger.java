package fr.ses10doigts.tradeIO5.service.tree.event.engine;

import fr.ses10doigts.tradeIO5.model.enumerate.market.ExecutionMode;
import fr.ses10doigts.tradeIO5.model.dto.event.PersistableEvent;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;

import java.util.List;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor
@Slf4j
public class EventLogger {


    private final List<Class<?>> eventTypesToLog;
    private final ExecutionMode mode;   // LIVE, BACKTEST, etc
    private final EventStoreRegistry registry;  // retourne le EventStore en fonction du mode

    @PostConstruct
    public void init(EventBus bus) {
        for (Class<?> eventType : eventTypesToLog) {
            bus.subscribe(eventType, this::handleEvent);
        }
    }

    private <T> void handleEvent(T event) {
        if (!(event instanceof PersistableEvent persistable)){
            log.debug("Refused event: Not Persistable");
            return; // ignore les autres
        }

        EventStore store = registry.forMode(mode);
        if (store != null) {
            store.append(persistable);  // le store sait comment gérer le type d’event
        }
    }
}
