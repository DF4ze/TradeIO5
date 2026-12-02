package fr.ses10doigts.tradeIO5.security.jwt;
import java.io.IOException;
import java.util.Date;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.security.service.UserDetailsServiceImpl;
import fr.ses10doigts.tradeIO5.security.service.impl.UserDetailsImpl;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class AuthTokenFilter extends OncePerRequestFilter {
    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private UserDetailsServiceImpl userDetailsService;

    @Autowired
    private UserRepository userRepository;

    @Value("${tradeio.auth.last-login-throttle-minutes:15}")
    private long lastLoginThrottleMinutes;

    /** Session glissante : le cookie JWT est réémis quand il reste moins de ce nombre d'heures de validité. */
    @Value("${tradeio.auth.jwt-renew-threshold-hours:12}")
    private long jwtRenewThresholdHours;

    private static final Logger logger = LoggerFactory.getLogger(AuthTokenFilter.class);

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
	    @NonNull FilterChain filterChain)
	    throws ServletException, IOException {
	try {
	    String jwt = parseJwt(request);
	    if (jwt != null && jwtUtils.validateJwtToken(jwt)) {
		String username = jwtUtils.getUserNameFromJwtToken(jwt);
		UserDetails userDetails = userDetailsService.loadUserByUsername(username);

		UsernamePasswordAuthenticationToken authentication =
			new UsernamePasswordAuthenticationToken(userDetails,
				null,
				userDetails.getAuthorities());

		authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

		SecurityContextHolder.getContext().setAuthentication(authentication);

		updateLastLoginIfStale(userDetails);
		renewJwtIfNeeded(jwt, userDetails, response);
	    }
	} catch (Exception e) {
	    logger.error("Cannot set user authentication " + e.getMessage());
	}

	filterChain.doFilter(request, response);
    }

    private String parseJwt(HttpServletRequest request) {
	return jwtUtils.getJwtFromCookies(request);
    }

    private void renewJwtIfNeeded(String jwt, UserDetails principal, HttpServletResponse response) {
	if (!(principal instanceof UserDetailsImpl userDetails)) {
	    return;
	}
	Date expiration = jwtUtils.getExpirationFromJwtToken(jwt);
	if (expiration != null
		&& expiration.toInstant().isBefore(Instant.now().plus(jwtRenewThresholdHours, ChronoUnit.HOURS))) {
	    response.addCookie(jwtUtils.generateJwtCookie(userDetails));
	    logger.debug("Cookie JWT renouvelé pour '{}'", userDetails.getUsername());
	}
    }

    private void updateLastLoginIfStale(UserDetails principal) {
	if (!(principal instanceof UserDetailsImpl userDetails)) {
	    return;
	}
	userRepository.findById(userDetails.getId()).ifPresent(u -> {
	    Instant now = Instant.now();
	    if (u.getLastLogin() == null
		    || u.getLastLogin().isBefore(now.minus(lastLoginThrottleMinutes, ChronoUnit.MINUTES))) {
		u.setLastLogin(now);
		userRepository.save(u);
	    }
	});
    }
}