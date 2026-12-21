package fr.ses10doigts.tradeIO5.security.jwt;

import fr.ses10doigts.tradeIO5.security.service.impl.UserDetailsImpl;
import io.jsonwebtoken.*;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import jakarta.annotation.PostConstruct;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Date;

@Slf4j
@Component
public class JwtUtils {

    /** Secret JWT : variable d'environnement TRADEIO_JWT_SECRET en prod (>= 64 octets), repli sur l'ancienne propriété en dev. */
    @Value("${tradeio.jwt.secret:${bezkoder.app.jwtSecret:}}")
    private String jwtSecret;

    @Value("${spring.profiles.active:}")
    private String activeProfiles;

    /** Cookie Secure : à activer dès que l'accès passe par HTTPS (proxy TLS). */
    @Value("${tradeio.cookie.secure:false}")
    private boolean cookieSecure;

    private byte[] signingKey;

    static final int MIN_SECRET_BYTES = 64;

    @PostConstruct
    void initSigningKey() {
	byte[] raw = jwtSecret == null ? new byte[0] : jwtSecret.getBytes(StandardCharsets.UTF_8);
	if (raw.length >= MIN_SECRET_BYTES) {
	    signingKey = raw;
	    return;
	}
	if (activeProfiles != null && activeProfiles.contains("prod")) {
	    throw new IllegalStateException("Secret JWT trop court (" + raw.length + " octets, minimum " + MIN_SECRET_BYTES
		    + ") : définir la variable d'environnement TRADEIO_JWT_SECRET");
	}
	log.warn("Secret JWT < {} octets : dérivé par SHA-512 (dev uniquement)", MIN_SECRET_BYTES);
	try {
	    signingKey = MessageDigest.getInstance("SHA-512").digest(raw);
	} catch (NoSuchAlgorithmException e) {
	    throw new IllegalStateException(e);
	}
    }

    @Value("${bezkoder.app.jwtExpirationMs}")
    private int jwtExpirationMs;

    @Value("${bezkoder.app.jwtCookieName}")
    private String jwtCookie;

    public String getJwtFromCookies(HttpServletRequest request) {
	Cookie cookie = WebUtils.getCookie(request, jwtCookie);
	if (cookie != null) {
	    return cookie.getValue();
	} else {
	    return null;
	}
    }

    public ResponseCookie generateJwtResponseCookie(UserDetailsImpl userPrincipal) {
	String jwt = generateTokenFromUsername(userPrincipal.getUsername());
	ResponseCookie cookie = ResponseCookie.from(jwtCookie, jwt).path("/").maxAge(jwtExpirationMs / 1000L).httpOnly(true).secure(cookieSecure).sameSite("Strict")
		.build();
	return cookie;
    }

    public Cookie generateJwtCookie(UserDetailsImpl userPrincipal) {
	String jwt = generateTokenFromUsername(userPrincipal.getUsername());

	Cookie cookie = new Cookie(jwtCookie, jwt);
	cookie.setHttpOnly(true);
	cookie.setAttribute("SameSite", "Strict");
	cookie.setSecure(cookieSecure);
	cookie.setMaxAge(jwtExpirationMs / 1000);
	cookie.setPath("/");

	return cookie;
    }

    public ResponseCookie getCleanJwtResponseCookie() {
	ResponseCookie cookie = ResponseCookie.from(jwtCookie, "").path("/").maxAge(0).httpOnly(true).secure(cookieSecure).sameSite("Strict").build();
	return cookie;
    }

    public Cookie getCleanJwtCookie() {
	Cookie cookie = new Cookie(jwtCookie, null);
	cookie.setHttpOnly(true);
	cookie.setAttribute("SameSite", "Strict");
	cookie.setSecure(cookieSecure);
	cookie.setMaxAge(0);
	cookie.setPath("/");
	return cookie;
    }

    public String getUserNameFromJwtToken(String token) {
	return Jwts.parser().setSigningKey(signingKey).parseClaimsJws(token).getBody().getSubject();
    }

    public Date getExpirationFromJwtToken(String token) {
	return Jwts.parser().setSigningKey(signingKey).parseClaimsJws(token).getBody().getExpiration();
    }

    public Date getIssuedAtFromJwtToken(String token) {
	return Jwts.parser().setSigningKey(signingKey).parseClaimsJws(token).getBody().getIssuedAt();
    }

    public boolean validateJwtToken(String authToken) {
	try {
	    Jwts.parser().setSigningKey(signingKey).parseClaimsJws(authToken);
	    return true;
	} catch (SignatureException e) {
	    log.debug("Invalid JWT signature: {}", e.getMessage());
	} catch (MalformedJwtException e) {
	    log.error("Invalid JWT token: {}", e.getMessage());
	} catch (ExpiredJwtException e) {
	    log.debug("JWT token is expired: {}", e.getMessage());
	} catch (UnsupportedJwtException e) {
	    log.error("JWT token is unsupported: {}", e.getMessage());
	} catch (IllegalArgumentException e) {
	    // logger.error("JWT claims string is empty: {}", e.getMessage());
	}

	return false;
    }

    public String generateTokenFromUsername(String username) {
	return Jwts.builder()
		.setSubject(username)
		.setIssuedAt(new Date())
		.setExpiration(new Date((new Date()).getTime() + jwtExpirationMs))
		.signWith(SignatureAlgorithm.HS512, signingKey)
		.compact();
    }
}