package fr.ses10doigts.tradeIO5.service.connector.http;

import fr.ses10doigts.tradeIO5.exceptions.ExternalApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
import reactor.util.retry.Retry;

import java.net.UnknownHostException;
import java.time.Duration;

/**
 * Fabrique unique des {@link WebClient} sortants (exchanges, indicateurs externes).
 * <p>
 * Deux protections contre les échecs DNS ponctuels du VPS (Netty : {@code Failed to resolve ... after
 * 4 queries} alors que le résolveur système répond) :
 * <ul>
 *   <li>résolveur JDK ({@code getaddrinfo}, retries et cache de la glibc) à la place du résolveur UDP
 *       asynchrone de Netty ;</li>
 *   <li>retry court sur {@link UnknownHostException} uniquement : la requête n'est alors jamais partie,
 *       le rejeu est sans risque, y compris pour un ordre signé.</li>
 * </ul>
 * Décision et contexte : {@code docs/operations/configuration.md} (VPS : résolveur DNS).
 */
@Slf4j
public final class ResilientWebClient {

    /** Nombre de rejeux après le premier échec DNS. */
    static final int DNS_RETRIES = 2;
    static final Duration DNS_RETRY_FIRST_BACKOFF = Duration.ofMillis(500);
    static final Duration DNS_RETRY_MAX_BACKOFF = Duration.ofSeconds(2);

    private ResilientWebClient() {
    }

    /** {@link HttpClient} avec résolveur JDK. */
    public static HttpClient httpClient() {
        return HttpClient.create().resolver(io.netty.resolver.DefaultAddressResolverGroup.INSTANCE);
    }

    /** Builder préconfiguré : résolveur JDK + retry DNS. À utiliser à la place de {@code WebClient.builder()}. */
    public static WebClient.Builder builder() {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient()))
                .filter(dnsRetryFilter());
    }

    /** Rejoue l'échange tant que l'échec est une résolution DNS ; relance l'erreur d'origine à l'épuisement. */
    public static ExchangeFilterFunction dnsRetryFilter() {
        // defer : chaque rejeu ré-invoque exchange() (nouvelle connexion, nouvelle résolution DNS)
        return (request, next) -> Mono.defer(() -> next.exchange(request))
                .retryWhen(Retry.backoff(DNS_RETRIES, DNS_RETRY_FIRST_BACKOFF)
                        .maxBackoff(DNS_RETRY_MAX_BACKOFF)
                        .filter(ResilientWebClient::isDnsFailure)
                        .doBeforeRetry(s -> log.debug("DNS : échec sur {} (essai {}), nouvelle tentative",
                                request.url().getHost(), s.totalRetries() + 1))
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure()));
    }

    /**
     * Après épuisement des retries, un échec DNS devient une {@link ExternalApiException} : les clients
     * d'indicateurs externes la loguent en WARN d'une ligne (sans stack, donc sans alarme
     * {@code LOG_ERRORS}). À déclarer <b>avant</b> {@link #dnsRetryFilter()} (filtre externe).
     */
    public static ExchangeFilterFunction dnsAsExternalApiFilter() {
        return (request, next) -> next.exchange(request)
                .onErrorMap(ResilientWebClient::isDnsFailure,
                        e -> new ExternalApiException("DNS : résolution de " + request.url().getHost() + " impossible"));
    }

    public static boolean isDnsFailure(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof UnknownHostException) {
                return true;
            }
        }
        return false;
    }
}
