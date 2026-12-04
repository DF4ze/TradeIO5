package fr.ses10doigts.tradeIO5.service.user.email;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EmailPolicy : normalisation, format, domaines interdits")
class EmailPolicyTest {

    private final EmailPolicy policy = new EmailPolicy("example.com, Interdit.fr");

    @Test
    @DisplayName("adresse valide : trim et minuscules")
    void normalized() {
        assertEquals("ami.x+1@mail.fr", policy.require("  Ami.X+1@Mail.FR "));
    }

    @Test
    @DisplayName("format, longueur et domaines interdits (sous-domaines, placeholder toujours)")
    void refused() {
        for (String bad : new String[] { null, " ", "a", "a@b", "a b@mail.fr", "a..b@mail.fr", "a@mail.fr\r\nBcc: x@y.fr",
                "x".repeat(65) + "@mail.fr", "a@tradeio.local", "a@example.com", "a@sub.interdit.fr" }) {
            assertThrows(IllegalArgumentException.class, () -> policy.require(bad), String.valueOf(bad));
        }
        assertTrue(new EmailPolicy("").isBlocked("a@TRADEIO.local"));
    }
}
