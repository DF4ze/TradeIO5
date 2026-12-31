package fr.ses10doigts.tradeIO5.service.preferences;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.entity.user.UserUiPref;
import fr.ses10doigts.tradeIO5.repository.UserUiPrefRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("UserUiPrefService : disposition de l'accueil (home.layout)")
@ExtendWith(MockitoExtension.class)
class UserUiPrefServiceTest {

    @Mock
    private UserUiPrefRepository repository;

    private final ObjectMapper mapper = new ObjectMapper();
    private final User user = User.builder().id(1L).username("alice").build();
    private UserUiPrefService service;

    @BeforeEach
    void setUp() {
        service = new UserUiPrefService(repository, mapper);
    }

    private JsonNode json(String s) throws Exception {
        return mapper.readTree(s);
    }

    @Test
    @DisplayName("PUT valide : normalisé (champs inconnus retirés) et écrit en base")
    void putNormalizesAndSaves() throws Exception {
        when(repository.findByUserAndPrefKey(user, "home.layout")).thenReturn(Optional.empty());
        JsonNode out = service.put(user, "home.layout", json("""
                {"version":1,"extra":"x","widgets":[{"id":"patrimoine","size":"L","params":{"period":"90d"},"junk":1},{"id":"journal","size":"M"}]}"""));
        assertEquals("""
                {"version":1,"widgets":[{"id":"patrimoine","size":"L","params":{"period":"90d"}},{"id":"journal","size":"M"}]}""", mapper.writeValueAsString(out));
        ArgumentCaptor<UserUiPref> saved = ArgumentCaptor.forClass(UserUiPref.class);
        verify(repository).save(saved.capture());
        assertEquals("home.layout", saved.getValue().getPrefKey());
        assertEquals(mapper.writeValueAsString(out), saved.getValue().getValueJson());
        assertEquals(user, saved.getValue().getUser());
    }

    @Test
    @DisplayName("PUT met à jour la ligne existante (une seule ligne par utilisateur et clé)")
    void putUpdatesExistingRow() throws Exception {
        UserUiPref existing = UserUiPref.builder().id(5L).user(user).prefKey("home.layout").valueJson("{}").build();
        when(repository.findByUserAndPrefKey(user, "home.layout")).thenReturn(Optional.of(existing));
        service.put(user, "home.layout", json("{\"version\":1,\"widgets\":[]}"));
        verify(repository).save(existing);
        assertEquals("{\"version\":1,\"widgets\":[]}", existing.getValueJson());
    }

    @Test
    @DisplayName("Layout vide accepté (accueil volontairement vide)")
    void emptyLayoutAccepted() throws Exception {
        JsonNode out = service.put(user, "home.layout", json("{\"version\":1,\"widgets\":[]}"));
        assertTrue(out.path("widgets").isEmpty());
    }

    @Test
    @DisplayName("Valeurs refusées : rien n'est écrit")
    void invalidValuesRefused() throws Exception {
        String[] bad = {
                "null", "[]", "{\"widgets\":[]}", "{\"version\":2,\"widgets\":[]}", "{\"version\":1}", "{\"version\":1,\"widgets\":{}}",
                "{\"version\":1,\"widgets\":[{\"id\":\"inconnu\",\"size\":\"S\"}]}",
                "{\"version\":1,\"widgets\":[{\"id\":\"cash\",\"size\":\"XL\"}]}",
                "{\"version\":1,\"widgets\":[{\"id\":\"cash\"}]}",
                "{\"version\":1,\"widgets\":[{\"id\":\"cash\",\"size\":\"S\"},{\"id\":\"cash\",\"size\":\"M\"}]}",
                "{\"version\":1,\"widgets\":[{\"id\":\"cash\",\"size\":\"S\",\"params\":[1]}]}",
                "{\"version\":1,\"widgets\":[{\"id\":\"cash\",\"size\":\"S\",\"params\":{\"bad key\":1}}]}",
                "{\"version\":1,\"widgets\":[{\"id\":\"cash\",\"size\":\"S\",\"params\":{\"a\":{\"b\":1}}}]}",
                "{\"version\":1,\"widgets\":[{\"id\":\"cash\",\"size\":\"S\",\"params\":{\"a\":\"" + "x".repeat(40) + "\"}}]}",
        };
        for (String b : bad) {
            assertThrows(IllegalArgumentException.class, () -> service.put(user, "home.layout", json(b)), b);
        }
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Plus de 30 widgets refusé")
    void tooManyWidgets() throws Exception {
        StringBuilder sb = new StringBuilder("{\"version\":1,\"widgets\":[");
        for (int i = 0; i < 31; i++) sb.append(i > 0 ? "," : "").append("{\"id\":\"cash\",\"size\":\"S\"}");
        sb.append("]}");
        assertThrows(IllegalArgumentException.class, () -> service.put(user, "home.layout", json(sb.toString())));
    }

    @Test
    @DisplayName("home.touchHint : seul le booléen dismissed est gardé ; sinon refusé")
    void touchHint() throws Exception {
        JsonNode out = service.put(user, "home.touchHint", json("{\"dismissed\":true,\"x\":1}"));
        assertEquals("{\"dismissed\":true}", mapper.writeValueAsString(out));
        assertThrows(IllegalArgumentException.class, () -> service.put(user, "home.touchHint", json("{}")));
    }

    @Test
    @DisplayName("asset.countingStart : dates ISO par lien ; lien ou date invalide refusés")
    void countingStart() throws Exception {
        JsonNode out = service.put(user, "asset.countingStart", json("{\"starts\":{\"12\":\"2026-12-01\"},\"x\":1}"));
        assertEquals("{\"starts\":{\"12\":\"2026-12-01\"}}", mapper.writeValueAsString(out));
        assertThrows(IllegalArgumentException.class, () -> service.put(user, "asset.countingStart", json("{\"starts\":{\"12\":\"hier\"}}")));
        assertThrows(IllegalArgumentException.class, () -> service.put(user, "asset.countingStart", json("{\"starts\":{\"a\":\"2026-12-01\"}}")));
    }

    @Test
    @DisplayName("Clé inconnue refusée en lecture, écriture et suppression")
    void unknownKey() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> service.get(user, "autre"));
        assertThrows(IllegalArgumentException.class, () -> service.put(user, "autre", json("{}")));
        assertThrows(IllegalArgumentException.class, () -> service.delete(user, "autre"));
    }

    @Test
    @DisplayName("GET : valeur relue, ou vide sans ligne")
    void getReadsStoredValue() {
        when(repository.findByUserAndPrefKey(user, "home.layout")).thenReturn(Optional.empty());
        assertFalse(service.get(user, "home.layout").isPresent());
        when(repository.findByUserAndPrefKey(user, "home.layout")).thenReturn(Optional.of(
                UserUiPref.builder().user(user).prefKey("home.layout").valueJson("{\"version\":1,\"widgets\":[]}").build()));
        assertEquals(1, service.get(user, "home.layout").orElseThrow().path("version").asInt());
    }

    @Test
    @DisplayName("DELETE supprime la ligne de l'utilisateur")
    void deleteRemovesRow() {
        service.delete(user, "home.layout");
        verify(repository).deleteByUserAndPrefKey(user, "home.layout");
    }
}
