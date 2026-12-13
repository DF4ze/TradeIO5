package fr.ses10doigts.tradeIO5.service.tree.indicator.external.feargreed;

import fr.ses10doigts.tradeIO5.exceptions.ExternalApiException;
import fr.ses10doigts.tradeIO5.model.dto.tree.indicator.external.FearAndGreedResponse;
import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.AbstractExternalIndicator;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;

import java.time.Duration;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class CoinstatsFearAndGreedClient extends AbstractExternalIndicator implements FearAndGreedProvider, FearAndGreedHistoryProvider {


    @Override
    public FearAndGreedResponse fetch(ApiCredentialDTO credential) {

        FearAndGreedResponse response;
        try {
            response = getFearAndGreed(credential);

        }catch (ExternalApiException e){
            log.warn("{} unavailable: {}", credential.provider(), e.getMessage());
            return FearAndGreedResponse.invalid();

        } catch (Exception e) {
            log.error("{} unexpected error", credential.provider(), e);
            return FearAndGreedResponse.invalid();
        }
         return response;
    }

    @Override
    public List<DailyPoint> fetchHistory(ApiCredentialDTO credential) {
        if (credential == null) {
            return List.of();
        }
        try {
            return parseHistory(getWebClient(credential).get()
                    .uri("/insights/fear-and-greed/chart")
                    .header("X-API-KEY", credential.apiKey())
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(20))
                    .block());
        } catch (Exception e) {
            log.warn("CoinStats : historique Fear & Greed indisponible ({})", e.getClass().getSimpleName());
            return List.of();
        }
    }

    static List<DailyPoint> parseHistory(String body) {
        List<DailyPoint> points = new ArrayList<>();
        if (body == null) {
            return points;
        }
        try {
            for (JsonNode item : new ObjectMapper().readTree(body).path("data")) {
                long epoch = item.path("timestamp").asLong();
                if (epoch > 0 && item.path("value").isNumber()) {
                    points.add(new DailyPoint(Instant.ofEpochSecond(epoch).atZone(ZoneOffset.UTC).toLocalDate(),
                            item.path("value").asDouble()));
                }
            }
        } catch (Exception e) {
            return new ArrayList<>();
        }
        points.sort(Comparator.comparing(DailyPoint::day));
        return points;
    }

    private FearAndGreedResponse getFearAndGreed(ApiCredentialDTO credential) {

        return getWebClient(credential).get()
                .uri("/insights/fear-and-greed") // TODO : Parametrize
                .header("X-API-KEY", credential.apiKey())
                .retrieve()
                .onStatus(
                        HttpStatusCode::is4xxClientError,
                        response -> response.bodyToMono(String.class)
                                .map(body -> new ExternalApiException(
                                        "CoinStats 4xx: " + body))
                )
                .onStatus(
                        HttpStatusCode::is5xxServerError,
                        response -> response.bodyToMono(String.class)
                                .map(body -> new ExternalApiException(
                                        "CoinStats 5xx: " + body))
                )
                .bodyToMono(FearAndGreedResponse.class)
                // 5s s'est avéré trop court en pratique (timeout systématique observé alors
                // qu'un curl direct répond en <1s) : 5s ne laisse pas de marge pour une
                // résolution DNS/handshake TLS un peu lente. 20s pour absorber ça sans pour
                // autant bloquer indéfiniment un appel MCP.
                .timeout(Duration.ofSeconds(20))
                .block();
    }

}