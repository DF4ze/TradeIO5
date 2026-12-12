package fr.ses10doigts.tradeIO5.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.preferences.UserUiPrefService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** MockMvc standalone (même patron que {@code UserTradingSettingsControllerTest}) : routes, clé avec point, 404 sans valeur, 400 sur valeur invalide. */
@DisplayName("UserUiPrefController")
@ExtendWith(MockitoExtension.class)
class UserUiPrefControllerTest {

    @Mock
    private UserUiPrefService service;
    @Mock
    private IAuthenticationFacade authenticationFacade;

    private final ObjectMapper mapper = new ObjectMapper();
    private final User user = User.builder().id(1L).username("alice").build();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new UserUiPrefController(service, authenticationFacade)).build();
        when(authenticationFacade.getConnectedUser()).thenReturn(user);
    }

    @Test
    @DisplayName("GET : 404 tant que rien n'est enregistré")
    void getMissing() throws Exception {
        when(service.get(user, "home.layout")).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/user/ui-prefs/home.layout")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET : clé et valeur renvoyées (la clé contient un point)")
    void getStored() throws Exception {
        when(service.get(user, "home.layout")).thenReturn(Optional.of(mapper.readTree("{\"version\":1,\"widgets\":[]}")));
        mockMvc.perform(get("/api/user/ui-prefs/home.layout")).andExpect(status().isOk())
                .andExpect(content().json("{\"key\":\"home.layout\",\"value\":{\"version\":1,\"widgets\":[]}}"));
    }

    @Test
    @DisplayName("PUT : délègue au service et renvoie la valeur normalisée")
    void putDelegates() throws Exception {
        when(service.put(eq(user), eq("home.layout"), any())).thenReturn(mapper.readTree("{\"version\":1,\"widgets\":[]}"));
        mockMvc.perform(put("/api/user/ui-prefs/home.layout").contentType(MediaType.APPLICATION_JSON).content("{\"value\":{\"version\":1,\"widgets\":[]}}"))
                .andExpect(status().isOk()).andExpect(content().json("{\"key\":\"home.layout\",\"value\":{\"version\":1,\"widgets\":[]}}"));
    }

    @Test
    @DisplayName("PUT invalide : 400 avec le motif")
    void putInvalid() throws Exception {
        when(service.put(eq(user), eq("home.layout"), any())).thenThrow(new IllegalArgumentException("Widget inconnu : x"));
        mockMvc.perform(put("/api/user/ui-prefs/home.layout").contentType(MediaType.APPLICATION_JSON).content("{\"value\":{}}"))
                .andExpect(status().isBadRequest()).andExpect(content().json("{\"error\":\"Widget inconnu : x\"}"));
    }

    @Test
    @DisplayName("DELETE : 204")
    void deleteNoContent() throws Exception {
        mockMvc.perform(delete("/api/user/ui-prefs/home.layout")).andExpect(status().isNoContent());
        verify(service).delete(user, "home.layout");
    }
}
