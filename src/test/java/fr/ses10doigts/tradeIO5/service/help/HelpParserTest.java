package fr.ses10doigts.tradeIO5.service.help;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HelpParserTest {

    private static String page(String isPublic, String body) {
        return "---\nstatut: courant\nid: demo\ntitre: Démo\ngroupe: Pages\nordre: 3\nrésumé: Une page.\npublic: " + isPublic
                + "\nmodifié_le: 2026-12-18\n---\n# Démo\n\n" + body + "\n";
    }

    @Test
    void parsePageValide() {
        HelpPage p = HelpParser.parse("x.md", page("true", "Voir [exchanges](#exchanges) et [site](https://example.org)."));
        assertEquals("demo", p.id());
        assertEquals(3, p.ordre());
        assertTrue(p.isPublic());
        assertTrue(p.markdown().startsWith("# Démo"));
    }

    @Test
    void crlfAccepte() {
        assertEquals("demo", HelpParser.parse("x.md", page("true", "ok").replace("\n", "\r\n")).id());
    }

    @Test
    void brouillonNonControle() {
        HelpPage p = HelpParser.parse("x.md", page("false", "<b>brut</b> formule"));
        assertFalse(p.isPublic());
    }

    @Test
    void enteteInvalide() {
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", "# sans en-tête"));
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("true", "ok").replace("id: demo", "id: Démo!")));
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("true", "ok").replace("ordre: 3", "ordre: trois")));
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("peut-être", "ok")));
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("true", "ok").replace("titre: Démo\n", "")));
    }

    @Test
    void contenuPublicInterdit() {
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("true", "<script>x</script>")));
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("true", "[x](javascript:alert(1))")));
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("true", "[x](../decisions/a.md)")));
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("true", "Le seuil de déclenchement")));
        assertThrows(IllegalArgumentException.class, () -> HelpParser.parse("x.md", page("true", "Voir docs/securite")));
    }
}
