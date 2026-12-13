package fr.ses10doigts.tradeIO5.service.connector;

import com.fasterxml.jackson.databind.JsonNode;
import fr.ses10doigts.tradeIO5.configuration.properties.LlmProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

/** Lecture du compte OpenRouter (validité de la clé, solde restant). Aucun coût : pas d'appel à un modèle. */
@Component
public class LlmAccountClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final RestClient restClient;

    public LlmAccountClient(LlmProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(TIMEOUT);
        factory.setReadTimeout(TIMEOUT);
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .baseUrl(props.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey())
                .build();
    }

    /**
     * Solde restant en USD : plafond de la clé ({@code /key}) et solde du compte ({@code /credits}), le plus bas des deux ;
     * vide si aucun n'est lisible. {@code /credits} peut être réservé aux clés de gestion (401/403) : ignoré.
     *
     * @throws HttpClientErrorException.Unauthorized clé refusée
     */
    public Optional<BigDecimal> remainingUsd() {
        JsonNode remaining = get("/key").path("data").path("limit_remaining");
        BigDecimal result = remaining.isNumber() ? remaining.decimalValue() : null;
        try {
            JsonNode data = get("/credits").path("data");
            if (data.path("total_credits").isNumber() && data.path("total_usage").isNumber()) {
                BigDecimal balance = data.path("total_credits").decimalValue().subtract(data.path("total_usage").decimalValue());
                result = result == null ? balance : result.min(balance);
            }
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
            // solde du compte non lisible avec cette clé
        }
        return Optional.ofNullable(result);
    }

    private JsonNode get(String path) {
        return restClient.get().uri(path).retrieve().body(JsonNode.class);
    }
}
