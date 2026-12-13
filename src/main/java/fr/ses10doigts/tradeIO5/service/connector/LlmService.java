package fr.ses10doigts.tradeIO5.service.connector;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openai.client.OpenAIClient;
import com.openai.errors.OpenAIServiceException;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.completions.CompletionUsage;
import fr.ses10doigts.tradeIO5.configuration.properties.LlmProperties;
import fr.ses10doigts.tradeIO5.exceptions.LlmResponseParsingException;
import fr.ses10doigts.tradeIO5.model.dto.tree.opinion.LlmAdvice;
import fr.ses10doigts.tradeIO5.model.entity.llm.LlmCallLogEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.LlmTier;
import fr.ses10doigts.tradeIO5.repository.LlmCallLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class LlmService {

    private final OpenAIClient client;
    private final LlmProperties props;
    private final LlmCallLogRepository llmCallLogRepository;
    private final LlmCallMonitor callMonitor;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Envoie une requête au modèle pour le niveau donné et retourne directement un LlmAdvice.
     * Le niveau ({@link LlmTier}) est obligatoire : il n'y a volontairement pas de modèle par
     * défaut implicite, chaque appelant doit choisir explicitement son niveau de coût/capacité.
     * <p>
     * {@code callSite} identifie le site d'appel (ex. {@code "opinion:openai-advisor"},
     * {@code "media-watch:classification"}) pour permettre de suivre le coût LLM par cas d'usage.
     * Volontairement une {@code String} libre plutôt qu'un enum fermé : un enum obligerait à
     * modifier ce fichier à chaque nouveau site d'appel (ex. futur pipeline de veille média),
     * ce qui couple des modules qui n'ont pas à se connaître.
     */
    public LlmAdvice ask(String userInput, LlmTier tier, String callSite){
        try {
            LlmAdvice advice = ask(userInput, tier, callSite, LlmAdvice.class);
            advice.setValid(true);
            return advice;
        } catch (LlmResponseParsingException e) {
            log.error("Error mapping LLM response: {}\nPrompt: \n{}", e.getMessage(), userInput);
            return LlmAdvice.invalid();
        }
    }

    /**
     * Variante générique de {@link #ask(String, LlmTier, String)} : même appel/logging d'usage,
     * mais désérialise vers {@code responseType} au lieu de {@link LlmAdvice} — nécessaire pour
     * les sites d'appel dont le schéma JSON de réponse n'a rien à voir avec BUY/SELL/HOLD (ex.
     * classification/extraction de la veille média, cf.
     * prompt supprimé (docs/prompts retiré le 2026-11-10), Lot 2 item 0). Contrairement à
     * {@link #ask(String, LlmTier, String)}, ne retourne jamais de valeur "invalide" en silence :
     * lève {@link LlmResponseParsingException} sur réponse vide ou JSON non désérialisable, à
     * l'appelant de décider quoi en faire (pas de notion de "invalid()" générique hors contexte
     * trading).
     */
    public <T> T ask(String userInput, LlmTier tier, String callSite, Class<T> responseType){

        String model = resolveModel(tier);
        ChatCompletion response = call(userInput, model);

        log.debug("Input : {}", userInput);
        log.debug("Response : {}", response);
        logUsage(response, tier, model, callSite);

        List<String> texts = extractText(response);

        if (texts.isEmpty()) {
            throw new LlmResponseParsingException("Réponse LLM vide (callSite=" + callSite + ", tier=" + tier + ")");
        }

        try {
            return objectMapper.readValue(cleanString(texts.getFirst().replaceAll("```\\w*", "")), responseType);
        } catch (JsonProcessingException e) {
            throw new LlmResponseParsingException(
                    "Échec de désérialisation de la réponse LLM vers " + responseType.getSimpleName()
                            + " (callSite=" + callSite + ", tier=" + tier + ") : " + e.getMessage(), e);
        }
    }

    /**
     * Capte l'usage tokens réel remonté par l'API (uniquement disponible en mode non-streamé,
     * cf. en-tête de classe) et le persiste. Si l'API ne remonte rien (cas non censé arriver
     * en non-streamé, mais pas d'exception à lever pour autant), on se contente d'un warning :
     * pas de log LlmCallLogEntity créé pour cet appel.
     */
    /** Appel réseau ; l'issue est retenue pour le Docteur ({@link LlmCallMonitor}). */
    private ChatCompletion call(String userInput, String model) {
        try {
            ChatCompletion response = client.chat().completions().create(
                    ChatCompletionCreateParams.builder()
                            .model(model)
                            .addUserMessage(userInput)
                            .build()
            );
            callMonitor.success();
            return response;
        } catch (OpenAIServiceException e) {
            callMonitor.failure(e.statusCode(), e.getMessage());
            throw e;
        } catch (RuntimeException e) {
            callMonitor.failure(null, e.getMessage());
            throw e;
        }
    }

    private void logUsage(ChatCompletion response, LlmTier tier, String model, String callSite) {
        Optional<CompletionUsage> usage = response.usage();

        if (usage.isEmpty()) {
            log.warn("Pas d'usage token remonté par l'API LLM (callSite={}, tier={}, model={}) — rien persisté",
                    callSite, tier, model);
            return;
        }

        CompletionUsage responseUsage = usage.get();

        LlmCallLogEntity callLog = new LlmCallLogEntity();
        callLog.setCallSite(callSite);
        callLog.setTier(tier);
        callLog.setModel(model);
        callLog.setInputTokens(responseUsage.promptTokens());
        callLog.setOutputTokens(responseUsage.completionTokens());
        callLog.setTotalTokens(responseUsage.totalTokens());
        callLog.setOccurredAt(Instant.now());

        llmCallLogRepository.save(callLog);
    }

    /**
     * Résout le niveau logique demandé vers un modèle concret configuré. Si le niveau demandé
     * n'a pas de modèle configuré, bascule sur le niveau immédiatement inférieur (HIGH → MEDIUM → LOW).
     * Si aucun niveau, y compris LOW, n'est configuré, lève une exception (pas de fallback silencieux
     * en dessous de LOW).
     */
    String resolveModel(LlmTier tier) {
        LlmProperties.ModelTiers tiers = props.model();

        String model = switch (tier) {
            case HIGH -> tiers.high();
            case MEDIUM -> tiers.medium();
            case LOW -> tiers.low();
        };

        if (model != null && !model.isBlank()) {
            return model;
        }

        return switch (tier) {
            case HIGH -> {
                log.warn("Aucun modèle LLM configuré pour le niveau HIGH (tradeio.llm.model.high), fallback vers MEDIUM");
                yield resolveModel(LlmTier.MEDIUM);
            }
            case MEDIUM -> {
                log.warn("Aucun modèle LLM configuré pour le niveau MEDIUM (tradeio.llm.model.medium), fallback vers LOW");
                yield resolveModel(LlmTier.LOW);
            }
            case LOW -> throw new IllegalStateException(
                    "Aucun modèle LLM configuré : tradeio.llm.model.low doit définir au minimum un modèle de repli (medium/high sont optionnels)");
        };
    }

    private static String cleanString( String result ){
        result = result.replace("```json", "");
        result = result.replace("```", "");
        result = result.trim();
        return result;
    }

    private static List<String> extractText( ChatCompletion response ){
        return response.choices().stream()
                .map(choice -> choice.message().content())
                .flatMap(Optional::stream)
                .toList();
    }
}
