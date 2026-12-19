package fr.ses10doigts.tradeIO5.security.ratelimit;

import java.time.Duration;

import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/** Plafonne le débit des endpoints coûteux (simulations, optimiseur) par utilisateur, sinon par IP : 429 au-delà. */
@Slf4j
public class RateLimitInterceptor implements HandlerInterceptor {

    private final SlidingWindowLimiter limiter;
    private final String scope;

    public RateLimitInterceptor(String scope, int maxPerMinute) {
	this.scope = scope;
	this.limiter = new SlidingWindowLimiter(maxPerMinute, Duration.ofMinutes(1));
    }

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler)
	    throws Exception {
	Authentication auth = SecurityContextHolder.getContext().getAuthentication();
	String who = auth != null && auth.isAuthenticated() ? auth.getName() : request.getRemoteAddr();
	if (limiter.tryAcquire(scope + ":" + who)) {
	    return true;
	}
	log.warn("SECURITY_AUDIT débit dépassé : scope={} qui={} chemin={}", scope, who, request.getRequestURI());
	response.sendError(429, "Trop de requêtes");
	return false;
    }
}
