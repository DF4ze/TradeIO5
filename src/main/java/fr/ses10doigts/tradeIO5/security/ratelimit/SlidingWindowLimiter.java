package fr.ses10doigts.tradeIO5.security.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Limiteur à fenêtre glissante, en mémoire : au plus {@code max} appels par clé sur {@code window}. */
public class SlidingWindowLimiter {

    private final int max;
    private final Duration window;
    private Clock clock = Clock.systemUTC();
    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

    public SlidingWindowLimiter(int max, Duration window) {
	this.max = max;
	this.window = window;
    }

    /** @return vrai si l'appel est autorisé (et compté), faux s'il dépasse le plafond. */
    public boolean tryAcquire(String key) {
	Deque<Instant> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
	Instant now = clock.instant();
	synchronized (q) {
	    Instant limit = now.minus(window);
	    while (!q.isEmpty() && q.peekFirst().isBefore(limit)) {
		q.pollFirst();
	    }
	    if (q.size() >= max) {
		return false;
	    }
	    q.addLast(now);
	    return true;
	}
    }

    void setClock(Clock c) {
	this.clock = c;
    }
}
