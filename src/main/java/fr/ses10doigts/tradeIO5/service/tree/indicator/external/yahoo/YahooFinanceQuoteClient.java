package fr.ses10doigts.tradeIO5.service.tree.indicator.external.yahoo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.exceptions.ExternalApiException;
import fr.ses10doigts.tradeIO5.model.dto.provider.web.ApiCredentialDTO;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.AbstractExternalIndicator;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientResponse;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;

/**
 * Client Yahoo Finance pour SP500/NASDAQ (endpoint {@code /v8/finance/chart/{symbol}}, public,
 * sans clé API) — retenu le 2026-07-15 après vérification en réel que les tickers Twelve Data
 * {@code SPX}/{@code IXIC} sont verrouillés au palier payant (404 explicite "available starting
 * with the Grow or Venture plan" pour {@code SPX}/{@code NDX} ; {@code IXIC} en plus invalide en
 * tant que symbole Twelve Data). {@code DXY} n'est pas concerné, reste sur
 * {@code TwelveDataQuoteClient} (déjà fonctionnel).
 * <p>
 * <b>Header {@code User-Agent} obligatoire</b> : confirmé par test réel — sans lui, Yahoo répond
 * {@code 429} systématiquement (probablement un filtrage anti-bot sur le User-Agent par défaut de
 * reactor-netty), avec un {@code User-Agent} de navigateur classique la même requête répond
 * {@code 200}. D'où le header explicite sur chaque appel ci-dessous plutôt qu'une config globale
 * sur {@link AbstractExternalIndicator#getWebClient}, pour ne pas affecter les autres clients.
 * <p>
 * Format de réponse vérifié contre un appel réel le 2026-07-15 (contrairement à
 * {@code TwelveDataQuoteClient} au moment de son écriture) :
 * <pre>
 * {"chart":{"result":[{"meta":{"regularMarketPrice":7543.59,"regularMarketTime":1784062596,...}}],"error":null}}
 * </pre>
 * et en cas de symbole invalide/inconnu :
 * <pre>
 * {"chart":{"result":null,"error":{"code":"Not Found","description":"No data found, symbol may be delisted"}}}
 * </pre>
 * Parsing défensif via {@link JsonNode} (jamais d'exception, {@code null}/entrée absente plutôt
 * qu'une valeur par défaut) — même garde-fou que {@code TwelveDataQuoteClient}.
 */
@Component
@Slf4j
public class YahooFinanceQuoteClient extends AbstractExternalIndicator implements YahooFinanceQuoteProvider, YahooFinanceHistoryProvider {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // cf. javadoc de classe : header obligatoire, sinon 429 systématique côté Yahoo.
    private static final String BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    /**
     * Âge max d'une quote reprise quand Yahoo est injoignable (panne DNS/réseau ponctuelle) : couvre un
     * week-end, valeur macro journalière. Cache en mémoire (perdu au redémarrage). Le timestamp d'origine
     * ({@code regularMarketTime}) est conservé : un consommateur voit la vraie fraîcheur.
     */
    static final Duration STALE_QUOTE_MAX_AGE = Duration.ofDays(3);

    private record CachedQuote(YahooFinanceQuote quote, java.time.Instant fetchedAt) {
    }

    private final Map<String, CachedQuote> lastGoodQuotes = new ConcurrentHashMap<>();

    /** Horloge du cache de repli, remplaçable en test. */
    Clock clock = Clock.systemUTC();

    @Override
    public Map<String, YahooFinanceQuote> fetchQuotes(ApiCredentialDTO credential, List<String> symbols) {
        if (symbols == null || symbols.isEmpty()) {
            return Map.of();
        }

        Map<String, YahooFinanceQuote> result = new LinkedHashMap<>();
        for (String symbol : symbols) {
            YahooFinanceQuote quote = fetchOne(credential, symbol);
            if (quote != null) {
                lastGoodQuotes.put(symbol, new CachedQuote(quote, clock.instant()));
            } else {
                quote = staleQuote(symbol);
            }
            if (quote != null) {
                result.put(symbol, quote);
            }
        }
        return result;
    }

    private YahooFinanceQuote staleQuote(String symbol) {
        CachedQuote cached = lastGoodQuotes.get(symbol);
        if (cached == null) {
            return null;
        }
        Duration age = Duration.between(cached.fetchedAt(), clock.instant());
        if (age.compareTo(STALE_QUOTE_MAX_AGE) > 0) {
            return null;
        }
        log.warn("Yahoo Finance : {} indisponible, dernière quote reprise (âge {} min)", symbol, age.toMinutes());
        return cached.quote();
    }

    private YahooFinanceQuote fetchOne(ApiCredentialDTO credential, String symbol) {
        try {
            String body = getWebClient(credential).get()
                    .uri(uriBuilder -> uriBuilder.path("/v8/finance/chart/{symbol}")
                            .queryParam("interval", "1d")
                            .queryParam("range", "1d")
                            .build(symbol))
                    .header(HttpHeaders.USER_AGENT, BROWSER_USER_AGENT)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, this::toClientException)
                    .onStatus(HttpStatusCode::is5xxServerError, this::toServerException)
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(20))
                    .block();

            return parseQuote(body);
        } catch (ExternalApiException e) {
            log.warn("Yahoo Finance unavailable for {}: {}", symbol, e.getMessage());
            return null;
        } catch (Exception e) {
            log.error("Yahoo Finance unexpected error for {}", symbol, e);
            return null;
        }
    }

    /**
     * Isolé de l'appel réseau pour être testable en unitaire (patron
     * {@code TwelveDataQuoteClient.parseQuotes}). Retourne {@code null} sur corps invalide,
     * {@code result} absent/vide/null (symbole inconnu, cf. javadoc de classe), ou
     * {@code regularMarketPrice} manquant — jamais d'exception.
     */
    @Override
    public List<DailyPoint> fetchYear(ApiCredentialDTO credential, String symbol) {
        return fetchRange(credential, symbol, "1y");
    }

    @Override
    public List<DailyPoint> fetchRange(ApiCredentialDTO credential, String symbol, String range) {
        try {
            return parseHistory(getWebClient(credential).get()
                    .uri(uriBuilder -> uriBuilder.path("/v8/finance/chart/{symbol}")
                            .queryParam("interval", "1d")
                            .queryParam("range", range)
                            .build(symbol))
                    .header(HttpHeaders.USER_AGENT, BROWSER_USER_AGENT)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, this::toClientException)
                    .onStatus(HttpStatusCode::is5xxServerError, this::toServerException)
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(20))
                    .block());
        } catch (Exception e) {
            log.warn("Yahoo Finance : historique {} indisponible ({})", symbol, e.getClass().getSimpleName());
            return List.of();
        }
    }

    static List<DailyPoint> parseHistory(String body) {
        List<DailyPoint> points = new ArrayList<>();
        JsonNode root = readTree(body);
        if (root == null) {
            return points;
        }
        JsonNode result = root.path("chart").path("result").path(0);
        JsonNode times = result.path("timestamp");
        JsonNode closes = result.path("indicators").path("quote").path(0).path("close");
        for (int i = 0; i < times.size() && i < closes.size(); i++) {
            if (closes.get(i).isNumber()) {
                points.add(new DailyPoint(Instant.ofEpochSecond(times.get(i).asLong()).atZone(ZoneOffset.UTC).toLocalDate(),
                        closes.get(i).asDouble()));
            }
        }
        return points;
    }

    static YahooFinanceQuote parseQuote(String body) {
        JsonNode root = readTree(body);
        if (root == null) {
            return null;
        }

        JsonNode result = root.path("chart").path("result");
        if (!result.isArray() || result.isEmpty()) {
            return null;
        }

        JsonNode meta = result.get(0).path("meta");
        if (meta.isMissingNode() || !meta.has("regularMarketPrice") || meta.get("regularMarketPrice").isNull()) {
            return null;
        }

        double price = meta.get("regularMarketPrice").asDouble();
        Long timestamp = meta.has("regularMarketTime") && !meta.get("regularMarketTime").isNull()
                ? meta.get("regularMarketTime").asLong()
                : null;
        Double previousClose = readPreviousClose(meta);

        return new YahooFinanceQuote(price, timestamp, previousClose);
    }

    /**
     * {@code previousClose}, avec repli sur {@code chartPreviousClose} (cf. javadoc
     * {@link YahooFinanceQuote}) — jamais vérifié pour tous les symboles contre un appel réel
     * (seul {@code regularMarketPrice}/{@code regularMarketTime} l'ont été le 2026-07-15), d'où le
     * repli défensif plutôt qu'un seul nom de champ supposé fiable.
     */
    private static Double readPreviousClose(JsonNode meta) {
        if (meta.has("previousClose") && !meta.get("previousClose").isNull()) {
            return meta.get("previousClose").asDouble();
        }
        if (meta.has("chartPreviousClose") && !meta.get("chartPreviousClose").isNull()) {
            return meta.get("chartPreviousClose").asDouble();
        }
        return null;
    }

    private static JsonNode readTree(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readTree(body);
        } catch (Exception e) {
            return null;
        }
    }

    private Mono<? extends Throwable> toClientException(ClientResponse response) {
        return response.bodyToMono(String.class)
                .map(body -> new ExternalApiException("Yahoo Finance 4xx: " + body));
    }

    private Mono<? extends Throwable> toServerException(ClientResponse response) {
        return response.bodyToMono(String.class)
                .map(body -> new ExternalApiException("Yahoo Finance 5xx: " + body));
    }
}
