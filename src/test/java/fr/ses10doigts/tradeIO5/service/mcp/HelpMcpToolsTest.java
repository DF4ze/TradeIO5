package fr.ses10doigts.tradeIO5.service.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.help.HelpPage;
import fr.ses10doigts.tradeIO5.service.help.HelpService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HelpMcpToolsTest {

    private final ObjectMapper json = new ObjectMapper();
    private final HelpService service = Mockito.mock(HelpService.class);
    private final HelpMcpTools tools = new HelpMcpTools(Mockito.mock(UserRepository.class), service);

    HelpMcpToolsTest() {
        HelpPage p = new HelpPage("demarrer", "Comment démarrer ?", "Démarrer", 1, "Premiers pas.", true, "# Comment démarrer ?");
        Mockito.when(service.list()).thenReturn(List.of(p));
        Mockito.when(service.find("demarrer")).thenReturn(java.util.Optional.of(p));
        Mockito.when(service.find("inconnu")).thenReturn(java.util.Optional.empty());
    }

    @Test
    void listHelp() throws Exception {
        JsonNode r = json.readTree(tools.listHelp());
        assertEquals("demarrer", r.get("pages").get(0).get("id").asText());
        assertFalse(r.get("pages").get(0).has("markdown"));
    }

    @Test
    void getHelp() throws Exception {
        JsonNode r = json.readTree(tools.getHelp(" demarrer "));
        assertEquals("# Comment démarrer ?", r.get("markdown").asText());
    }

    @Test
    void getHelpInconnuRenvoieUneErreurJson() throws Exception {
        JsonNode r = json.readTree(tools.getHelp("inconnu"));
        assertTrue(r.get("error").asBoolean());
        assertEquals("get_help", r.get("tool").asText());
    }
}
