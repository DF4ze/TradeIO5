package fr.ses10doigts.tradeIO5.service.connector;

import com.openai.client.OpenAIClient;
import fr.ses10doigts.tradeIO5.configuration.properties.LlmProperties;
import fr.ses10doigts.tradeIO5.model.enumerate.LlmTier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("LlmService - résolution niveau -> modèle")
class LlmServiceTest {

    private LlmService serviceWith(String low, String medium, String high) {
        LlmProperties props = new LlmProperties(
                "fake-key",
                new LlmProperties.ModelTiers(low, medium, high),
                "https://openrouter.ai/api/v1",
                Map.of()
        );
        // Le client et le repository ne sont pas sollicités par resolveModel(), null suffit pour ces tests.
        return new LlmService((OpenAIClient) null, props, null, null);
    }

    @Test
    @DisplayName("Chaque niveau configuré résout vers son propre modèle")
    void resolveModel_returnsConfiguredModelForEachTier() {
        LlmService service = serviceWith("openai/gpt-4.1-mini", "openai/gpt-4.1", "openai/gpt-5.5");

        assertEquals("openai/gpt-4.1-mini", service.resolveModel(LlmTier.LOW));
        assertEquals("openai/gpt-4.1", service.resolveModel(LlmTier.MEDIUM));
        assertEquals("openai/gpt-5.5", service.resolveModel(LlmTier.HIGH));
    }

    @Test
    @DisplayName("HIGH non configuré -> repli sur MEDIUM")
    void resolveModel_fallsBackFromHighToMedium() {
        LlmService service = serviceWith("openai/gpt-4.1-mini", "openai/gpt-4.1", null);

        assertEquals("openai/gpt-4.1", service.resolveModel(LlmTier.HIGH));
    }

    @Test
    @DisplayName("HIGH et MEDIUM non configurés -> repli en cascade jusqu'à LOW")
    void resolveModel_fallsBackFromHighToLowThroughMedium() {
        LlmService service = serviceWith("openai/gpt-4.1-mini", null, null);

        assertEquals("openai/gpt-4.1-mini", service.resolveModel(LlmTier.HIGH));
        assertEquals("openai/gpt-4.1-mini", service.resolveModel(LlmTier.MEDIUM));
    }

    @Test
    @DisplayName("MEDIUM non configuré -> repli sur LOW")
    void resolveModel_fallsBackFromMediumToLow() {
        LlmService service = serviceWith("openai/gpt-4.1-mini", null, "openai/gpt-5.5");

        assertEquals("openai/gpt-4.1-mini", service.resolveModel(LlmTier.MEDIUM));
        assertEquals("openai/gpt-5.5", service.resolveModel(LlmTier.HIGH));
    }

    @Test
    @DisplayName("Aucun niveau configuré -> erreur, pas de fallback silencieux")
    void resolveModel_throwsWhenNothingConfigured() {
        LlmService service = serviceWith(null, null, null);

        assertThrows(IllegalStateException.class, () -> service.resolveModel(LlmTier.LOW));
        assertThrows(IllegalStateException.class, () -> service.resolveModel(LlmTier.MEDIUM));
        assertThrows(IllegalStateException.class, () -> service.resolveModel(LlmTier.HIGH));
    }
}
