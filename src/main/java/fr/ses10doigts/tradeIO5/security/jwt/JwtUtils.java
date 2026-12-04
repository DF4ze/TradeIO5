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

import java.util.Date;

@Slf4j
@Component
public class JwtUtils {

    @Value("${bezkoder.app.jwtSecret}")
    private String jwtSecret;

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
	ResponseCookie cookie = ResponseCookie.from(jwtCookie, jwt).path("/api").maxAge(24 * 60 * 60).httpOnly(true).sameSite("Lax")
		.build();
	return cookie;
    }

    public Cookie generateJwtCookie(UserDetailsImpl userPrincipal) {
	String jwt = generateTokenFromUsername(userPrincipal.getUsername());

	Cookie cookie = new Cookie(jwtCookie, jwt);
	cookie.setHttpOnly(true);
	cookie.setAttribute("SameSite", "Lax");
	cookie.setMaxAge(24 * 60 * 60);
	cookie.setPath("/");

	return cookie;
    }

    public ResponseCookie getCleanJwtResponseCookie() {
	ResponseCookie cookie = ResponseCookie.from(jwtCookie, "").path("/").maxAge(0).httpOnly(true).sameSite("Lax").build();
	return cookie;
    }

    public Cookie getCleanJwtCookie() {
	Cookie cookie = new Cookie(jwtCookie, null);
	cookie.setHttpOnly(true);
	cookie.setAttribute("SameSite", "Lax");
	cookie.setMaxAge(0);
	cookie.setPath("/");
	return cookie;
    }

    public String getUserNameFromJwtToken(String token) {
	return Jwts.parser().setSigningKey(jwtSecret).parseClaimsJws(token).getBody().getSubject();
    }

    public Date getExpirationFromJwtToken(String token) {
	return Jwts.parser().setSigningKey(jwtSecret).parseClaimsJws(token).getBody().getExpiration();
    }

    public Date getIssuedAtFromJwtToken(String token) {
	return Jwts.parser().setSigningKey(jwtSecret).parseClaimsJws(token).getBody().getIssuedAt();
    }

    public boolean validateJwtToken(String authToken) {
	try {
	    Jwts.parser().setSigningKey(jwtSecret).parseClaimsJws(authToken);
	    return true;
	} catch (SignatureException e) {
	    log.error("Invalid JWT signature: {}", e.getMessage());
	} catch (MalformedJwtException e) {
	    log.error("Invalid JWT token: {}", e.getMessage());
	} catch (ExpiredJwtException e) {
	    log.error("JWT token is expired: {}", e.getMessage());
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
		.signWith(SignatureAlgorithm.HS512, jwtSecret)
		.compact();
    }
}