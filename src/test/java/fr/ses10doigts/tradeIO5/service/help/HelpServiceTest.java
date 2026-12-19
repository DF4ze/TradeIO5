package fr.ses10doigts.tradeIO5.service.help;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HelpServiceTest {

    private static HelpPage page(String id, int ordre, boolean isPublic) {
        return new HelpPage(id, "T " + id, "Pages", ordre, "r", isPublic, "# " + id);
    }

    @Test
    void listeTrieeEtSansBrouillon() {
        HelpService service = new HelpService(List.of(page("b", 2, true), page("brouillon", 1, false), page("a", 0, true)));
        assertEquals(List.of("a", "b"), service.list().stream().map(HelpPage::id).toList());
        assertTrue(service.find("brouillon").isEmpty());
        assertEquals("b", service.find("b").orElseThrow().id());
    }
}
