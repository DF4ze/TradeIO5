package fr.ses10doigts.tradeIO5.security.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Limite les tentatives de connexion échouées, en mémoire (perdue au redémarrage).
 * <p>
 * Deux compteurs : par compte (seuil bas, protège un mot de passe visé) et par IP (seuil haut : derrière le
 * tunnel SSH toutes les connexions amies arrivent de 127.0.0.1). Au-delà du seuil dans la fenêtre, toute
 * tentative est refusée jusqu'à expiration, sans révéler si le compte existe.
 */
@Slf4j
@Component
public class LoginAttemptService {

    @Value("${tradeio.login.max-failures-per-user:5}")
    private int maxPerUser = 5;

    @Value("${tradeio.login.max-failures-per-ip:30}")
    private int maxPerIp = 30;

    @Value("${tradeio.login.window-minutes:15}")
    private long windowMinutes = 15;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private SecurityAlertPublisher alerts;

    private Clock clock = Clock.systemUTC();

    private final Map<String, Deque<Instant>> byUser = new ConcurrentHashMap<>();
    private final Map<String, Deque<Instant>> byIp = new ConcurrentHashMap<>();

    /** @return true si une tentative est actuellement refusée (compte ou IP verrouillé). */
    public boolean isBlocked(String username, String ip) {
	return count(byUser, key(username)) >= maxPerUser || count(byIp, ip == null ? "?" : ip) >= maxPerIp;
    }

    public void recordFailure(String username, String ip) {
	add(byUser, key(username));
	add(byIp, ip == null ? "?" : ip);
	int userFailures = count(byUser, key(username));
	if (alerts != null && (userFailures == maxPerUser || count(byIp, ip == null ? "?" : ip) == maxPerIp)) {
	    alerts.alert("LOCK:" + (userFailures == maxPerUser ? key(username) : "ip-" + ip),
		    "connexions verrouillées pendant " + windowMinutes + " min (compte '" + key(username) + "', IP " + ip + ")");
	}
	if (isBlocked(username, ip)) {
	    log.warn("SECURITY_AUDIT login verrouillé : compte='{}' ip={} ({} échecs / {} min)", key(username), ip,
		    count(byUser, key(username)), windowMinutes);
	}
    }

    public void recordSuccess(String username) {
	byUser.remove(key(username));
    }

    private static String key(String username) {
	return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private void add(Map<String, Deque<Instant>> m, String k) {
	Deque<Instant> q = m.computeIfAbsent(k, x -> new ArrayDeque<>());
	synchronized (q) {
	    q.addLast(clock.instant());
	}
    }

    private int count(Map<String, Deque<Instant>> m, String k) {
	Deque<Instant> q = m.get(k);
	if (q == null) {
	    return 0;
	}
	Instant limit = clock.instant().minus(Duration.ofMinutes(windowMinutes));
	synchronized (q) {
	    while (!q.isEmpty() && q.peekFirst().isBefore(limit)) {
		q.pollFirst();
	    }
	    if (q.isEmpty()) {
		m.remove(k, q);
	    }
	    return q.size();
	}
    }

    // tests
    void setClock(Clock c) {
	this.clock = c;
    }
}
