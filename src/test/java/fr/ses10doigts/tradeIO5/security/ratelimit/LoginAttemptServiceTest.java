package fr.ses10doigts.tradeIO5.security.ratelimit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class LoginAttemptServiceTest {

    @Test
    void blocksAfterFiveFailuresPerUserThenExpires() {
	LoginAttemptService s = new LoginAttemptService();
	Instant t0 = Instant.parse("2026-12-19T00:00:00Z");
	s.setClock(Clock.fixed(t0, ZoneOffset.UTC));
	for (int i = 0; i < 4; i++) {
	    s.recordFailure("Clem", "1.1.1.1");
	}
	assertFalse(s.isBlocked("clem", "1.1.1.1"));
	s.recordFailure("CLEM", "1.1.1.1");
	assertTrue(s.isBlocked("clem", "2.2.2.2"));
	assertFalse(s.isBlocked("autre", "2.2.2.2"));
	s.setClock(Clock.fixed(t0.plus(Duration.ofMinutes(16)), ZoneOffset.UTC));
	assertFalse(s.isBlocked("clem", "1.1.1.1"));
    }

    @Test
    void successResetsUserCounter() {
	LoginAttemptService s = new LoginAttemptService();
	for (int i = 0; i < 4; i++) {
	    s.recordFailure("clem", "1.1.1.1");
	}
	s.recordSuccess("clem");
	s.recordFailure("clem", "1.1.1.1");
	assertFalse(s.isBlocked("clem", "1.1.1.1"));
    }

    @Test
    void ipThresholdIsHigher() {
	LoginAttemptService s = new LoginAttemptService();
	for (int i = 0; i < 29; i++) {
	    s.recordFailure("u" + i, "127.0.0.1");
	}
	assertFalse(s.isBlocked("neuf", "127.0.0.1"));
	s.recordFailure("u30", "127.0.0.1");
	assertTrue(s.isBlocked("neuf", "127.0.0.1"));
    }

    @Test
    void alertsAdminsOnceWhenAccountGetsLocked() {
	LoginAttemptService s = new LoginAttemptService();
	SecurityAlertPublisher alerts = org.mockito.Mockito.mock(SecurityAlertPublisher.class);
	org.springframework.test.util.ReflectionTestUtils.setField(s, "alerts", alerts);
	for (int i = 0; i < 8; i++) {
	    s.recordFailure("clem", "1.1.1.1");
	}
	org.mockito.Mockito.verify(alerts, org.mockito.Mockito.times(1)).alert(org.mockito.ArgumentMatchers.anyString(),
		org.mockito.ArgumentMatchers.anyString());
    }
}
