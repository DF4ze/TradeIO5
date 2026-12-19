package fr.ses10doigts.tradeIO5.security.ratelimit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class SlidingWindowLimiterTest {

    @Test
    void capsPerKeyAndRecoversAfterWindow() {
	SlidingWindowLimiter l = new SlidingWindowLimiter(3, Duration.ofMinutes(1));
	Instant t0 = Instant.parse("2026-12-19T00:00:00Z");
	l.setClock(Clock.fixed(t0, ZoneOffset.UTC));
	assertTrue(l.tryAcquire("a"));
	assertTrue(l.tryAcquire("a"));
	assertTrue(l.tryAcquire("a"));
	assertFalse(l.tryAcquire("a"));
	assertTrue(l.tryAcquire("b"));
	l.setClock(Clock.fixed(t0.plusSeconds(61), ZoneOffset.UTC));
	assertTrue(l.tryAcquire("a"));
    }
}
