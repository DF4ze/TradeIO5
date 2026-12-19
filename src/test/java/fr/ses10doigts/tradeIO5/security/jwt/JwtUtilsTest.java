package fr.ses10doigts.tradeIO5.security.jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.test.util.ReflectionTestUtils;

class JwtUtilsTest {

    private static JwtUtils build(String secret, String profiles, boolean secure) {
	JwtUtils u = new JwtUtils();
	ReflectionTestUtils.setField(u, "jwtSecret", secret);
	ReflectionTestUtils.setField(u, "activeProfiles", profiles);
	ReflectionTestUtils.setField(u, "cookieSecure", secure);
	ReflectionTestUtils.setField(u, "jwtExpirationMs", 60_000);
	ReflectionTestUtils.setField(u, "jwtCookie", "tio");
	u.initSigningKey();
	return u;
    }

    @Test
    void prodRefusesShortSecret() {
	assertThrows(IllegalStateException.class, () -> build("court", "prod", false));
    }

    @Test
    void devAcceptsShortSecretAndRoundTrips() {
	JwtUtils u = build("court", "dev", false);
	String t = u.generateTokenFromUsername("clem");
	assertTrue(u.validateJwtToken(t));
	assertEquals("clem", u.getUserNameFromJwtToken(t));
    }

    @Test
    void tokenSignedWithOtherSecretIsRejected() {
	String strong1 = "a".repeat(64);
	String strong2 = "b".repeat(64);
	String t = build(strong1, "prod", false).generateTokenFromUsername("clem");
	assertFalse(build(strong2, "prod", false).validateJwtToken(t));
	assertTrue(build(strong1, "prod", false).validateJwtToken(t));
    }

    @Test
    void cleanAndIssuedCookiesShareSamePathAndStrictSameSite() {
	JwtUtils u = build("a".repeat(64), "prod", true);
	ResponseCookie clean = u.getCleanJwtResponseCookie();
	assertEquals("/", clean.getPath());
	assertEquals("Strict", clean.getSameSite());
	assertTrue(clean.isSecure());
	assertEquals("Strict", u.getCleanJwtCookie().getAttribute("SameSite"));
	assertEquals("/", u.getCleanJwtCookie().getPath());
    }
}
