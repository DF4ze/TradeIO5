package fr.ses10doigts.tradeIO5.service.connector.http;

import fr.ses10doigts.tradeIO5.exceptions.ExternalApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.net.UnknownHostException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Connector HTTP - ResilientWebClient")
class ResilientWebClientTest {

    private static final ClientRequest REQUEST = ClientRequest.create(HttpMethod.GET, URI.create("https://api.example.test/x")).build();

    private static Throwable dnsFailure() {
        return new WebClientRequestException(new UnknownHostException("api.example.test"), HttpMethod.GET, REQUEST.url(), REQUEST.headers());
    }

    @Test
    @DisplayName("isDnsFailure() détecte UnknownHostException dans la chaîne de causes, rien d'autre")
    void isDnsFailure_walksCauseChain() {
        assertTrue(ResilientWebClient.isDnsFailure(dnsFailure()));
        assertFalse(ResilientWebClient.isDnsFailure(new IllegalStateException("boom")));
        assertFalse(ResilientWebClient.isDnsFailure(new java.net.ConnectException("refused")));
    }

    @Test
    @DisplayName("dnsRetryFilter() rejoue après un échec DNS puis laisse passer la réponse")
    void retryFilter_retriesThenSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        ClientResponse ok = ClientResponse.create(org.springframework.http.HttpStatus.OK).build();
        ExchangeFunction next = req -> calls.incrementAndGet() < 3 ? Mono.error(dnsFailure()) : Mono.just(ok);

        ClientResponse response = ResilientWebClient.dnsRetryFilter().filter(REQUEST, next).block();

        assertSame(ok, response);
        assertEquals(3, calls.get());
    }

    @Test
    @DisplayName("dnsRetryFilter() s'arrête après DNS_RETRIES rejeux et relance l'erreur d'origine")
    void retryFilter_givesUp_andRethrowsOriginal() {
        AtomicInteger calls = new AtomicInteger();
        Throwable failure = dnsFailure();
        ExchangeFunction next = req -> {
            calls.incrementAndGet();
            return Mono.error(failure);
        };

        Throwable thrown = assertThrows(Throwable.class, () -> ResilientWebClient.dnsRetryFilter().filter(REQUEST, next).block());

        assertSame(failure, thrown);
        assertEquals(1 + ResilientWebClient.DNS_RETRIES, calls.get());
    }

    @Test
    @DisplayName("dnsRetryFilter() ne rejoue pas une erreur non DNS")
    void retryFilter_doesNotRetryOtherErrors() {
        AtomicInteger calls = new AtomicInteger();
        ExchangeFunction next = req -> {
            calls.incrementAndGet();
            return Mono.error(new IllegalStateException("boom"));
        };

        assertThrows(IllegalStateException.class, () -> ResilientWebClient.dnsRetryFilter().filter(REQUEST, next).block());

        assertEquals(1, calls.get());
    }

    @Test
    @DisplayName("dnsAsExternalApiFilter() convertit l'échec DNS en ExternalApiException, pas les autres erreurs")
    void externalApiFilter_mapsOnlyDnsFailures() {
        ExchangeFunction dns = req -> Mono.error(dnsFailure());
        ExchangeFunction other = req -> Mono.error(new IllegalStateException("boom"));

        assertThrows(ExternalApiException.class, () -> ResilientWebClient.dnsAsExternalApiFilter().filter(REQUEST, dns).block());
        assertThrows(IllegalStateException.class, () -> ResilientWebClient.dnsAsExternalApiFilter().filter(REQUEST, other).block());
    }
}
