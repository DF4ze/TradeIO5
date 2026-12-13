package fr.ses10doigts.tradeIO5.service.tree.indicator.external.fred;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import java.time.LocalDate;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.AbstractExternalIndicator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** API FRED (Federal Reserve de St. Louis), {@code GET /series/observations}. La clé est en query : ne jamais loguer l'URI. */
@Component
@Slf4j
public class FredClient extends AbstractExternalIndicator implements FredSeriesProvider, FredHistoryProvider {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public List<Double> fetchLatest(ApiCredentialDTO credential, String seriesId, int limit) {
        if (credential == null) {
            return List.of();
        }
        try {
            String body = getWebClient(credential).get()
                    .uri(uri -> uri.path("/series/observations")
                            .queryParam("series_id", seriesId)
                            .queryParam("api_key", credential.apiKey())
                            .queryParam("file_type", "json")
                            .queryParam("sort_order", "desc")
                            .queryParam("limit", limit)
                            .build())
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(20))
                    .block();
            return parse(body);
        } catch (Exception e) {
            log.warn("FRED indisponible pour {} : {}", seriesId, e.getClass().getSimpleName());
            return List.of();
        }
    }

    /** Les jours sans cotation valent "." et sont ignorés. */
    @Override
    public List<DailyPoint> fetchHistory(ApiCredentialDTO credential, String seriesId, int limit) {
        if (credential == null) {
            return List.of();
        }
        try {
            return parseHistory(getWebClient(credential).get()
                    .uri(uri -> uri.path("/series/observations")
                            .queryParam("series_id", seriesId)
                            .queryParam("api_key", credential.apiKey())
                            .queryParam("file_type", "json")
                            .queryParam("sort_order", "desc")
                            .queryParam("limit", limit)
                            .build())
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(20))
                    .block());
        } catch (Exception e) {
            log.warn("FRED : historique {} indisponible ({})", seriesId, e.getClass().getSimpleName());
            return List.of();
        }
    }

    static List<DailyPoint> parseHistory(String body) {
        List<DailyPoint> points = new ArrayList<>();
        if (body == null) {
            return points;
        }
        try {
            for (JsonNode observation : MAPPER.readTree(body).path("observations")) {
                String raw = observation.path("value").asText("");
                if (!raw.isBlank() && !".".equals(raw)) {
                    points.add(new DailyPoint(LocalDate.parse(observation.path("date").asText()), Double.parseDouble(raw)));
                }
            }
        } catch (Exception e) {
            log.warn("FRED : réponse illisible ({})", e.getClass().getSimpleName());
            return new ArrayList<>();
        }
        return points.reversed();
    }

    static List<Double> parse(String body) {
        List<Double> values = new ArrayList<>();
        if (body == null) {
            return values;
        }
        try {
            for (JsonNode observation : MAPPER.readTree(body).path("observations")) {
                String raw = observation.path("value").asText("");
                if (!raw.isBlank() && !".".equals(raw)) {
                    values.add(Double.parseDouble(raw));
                }
            }
        } catch (Exception e) {
            log.warn("FRED : réponse illisible ({})", e.getClass().getSimpleName());
            return new ArrayList<>();
        }
        return values;
    }
}
