package fr.ses10doigts.tradeIO5.security.mcp;

import fr.ses10doigts.tradeIO5.repository.McpTokenRepository;
import fr.ses10doigts.tradeIO5.security.jwt.JwtUtils;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.security.service.impl.UserDetailsImpl;
import fr.ses10doigts.tradeIO5.service.user.mcp.McpTokenService;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Authentification de {@code /mcp} sur l'application réelle : vrais filtres, vrais tokens, vrai serveur MCP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // le application.properties de test masque celui de prod : le transport MCP est redéclaré ici
        properties = {"tradeio.security.agent-api-key=cle-agent-de-test",
                "spring.ai.mcp.server.protocol=STREAMABLE", "spring.ai.mcp.server.type=SYNC",
                "spring.ai.mcp.server.annotation-scanner.enabled=false"})
class McpSecurityTest {

    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26",\
            "capabilities":{},"clientInfo":{"name":"t","version":"1"}}}""";

    @TestConfiguration
    static class Probe {
        @Bean
        ToolCallbackProvider probeToolCallbackProvider() {
            return MethodToolCallbackProvider.builder().toolObjects(new ProbeTools()).build();
        }
    }

    static class ProbeTools {
        @Tool(name = "probe_whoami", description = "test")
        public String whoAmI() throws InterruptedException {
            Thread.sleep(20);
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            McpPrincipal principal = (McpPrincipal) auth.getPrincipal();
            return principal.userId() + " " + auth.getAuthorities();
        }
    }

    @LocalServerPort
    private int port;
    @Autowired
    private McpTokenService tokens;
    @Autowired
    private McpTokenRepository tokenRepository;
    @Autowired
    private UserRepository users;
    @Autowired
    private JwtUtils jwtUtils;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<User> created = new ArrayList<>();
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        alice = user();
        bob = user();
    }

    @AfterEach
    void cleanUp() {
        users.deleteAll(users.findAllById(created.stream().map(User::getId).toList()));
    }

    @Test
    void refusesEverythingButAValidToken() throws Exception {
        assertEquals(401, initialize(null, null));
        assertEquals(401, initialize("Authorization", "Bearer tio_mcp_inconnu"));
        assertEquals(401, initialize("X-Api-Key", "cle-agent-de-test"));
        String cookie = jwtUtils.generateJwtCookie(UserDetailsImpl.build(alice)).getName() + "="
                + jwtUtils.generateJwtCookie(UserDetailsImpl.build(alice)).getValue();
        assertEquals(401, initialize("Cookie", cookie));

        McpTokenService.Created token = tokens.create(alice, "agent");
        assertEquals(200, initialize("Authorization", "Bearer " + token.token()));

        alice.setEnabled(false);
        users.save(alice);
        assertEquals(401, initialize("Authorization", "Bearer " + token.token()));
        alice.setEnabled(true);
        users.save(alice);

        assertTrue(tokens.revoke(alice, token.info().id()));
        assertEquals(401, initialize("Authorization", "Bearer " + token.token()));
    }

    @Test
    void validTokenListsAndCallsTools() {
        try (McpSyncClient client = client(tokens.create(alice, "agent").token())) {
            List<String> names = client.listTools().tools().stream().map(McpSchema.Tool::name).toList();
            assertTrue(names.containsAll(List.of("get_indicator", "evaluate_strategy", "get_opinion",
                    "calculate_dca", "get_macro_calendar", "check_macro_risk_window")));
            McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest("check_macro_risk_window",
                    Map.of("windowHours", 24, "minImpact", "HIGH")));
            assertFalse(Boolean.TRUE.equals(result.isError()));
        }
    }

    @Test
    void toolSeesTheIdentityOfItsOwnRequestOnly() {
        try (McpSyncClient first = client(tokens.create(alice, "a").token());
             McpSyncClient second = client(tokens.create(bob, "b").token());
             ExecutorService pool = Executors.newFixedThreadPool(8)) {
            IntStream.range(0, 40)
                    .mapToObj(i -> CompletableFuture.runAsync(() -> assertEquals(
                            (i % 2 == 0 ? alice : bob).getId() + " [" + McpSecurityConfig.AUTHORITY + "]",
                            whoAmI(i % 2 == 0 ? first : second)), pool))
                    .toList()
                    .forEach(CompletableFuture::join);
        }
    }

    @Test
    void tokenGivesNoAccessOutsideMcp() throws Exception {
        String token = tokens.create(alice, "agent").token();
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/api/user/mcp-tokens"))
                .header("Authorization", "Bearer " + token).GET());
        assertFalse(response.statusCode() == 200);
        assertFalse(response.body().contains("\"prefix\""));
    }

    @Test
    void usersOnlySeeAndRevokeTheirOwnTokens() {
        McpTokenService.Created token = tokens.create(alice, "agent");
        assertTrue(tokens.list(bob).isEmpty());
        assertFalse(tokens.revoke(bob, token.info().id()));
        assertEquals(1, tokens.list(alice).size());
    }

    @Test
    void expiredTokenIsRefusedAndNewTokensExpire() {
        McpTokenService.Created token = tokens.create(alice, "agent");
        var entity = tokenRepository.findById(token.info().id()).orElseThrow();
        assertNotNull(entity.getExpiresAt());
        assertTrue(tokens.authenticate(token.token()).isPresent());
        entity.setExpiresAt(java.time.Instant.now().minusSeconds(5));
        tokenRepository.save(entity);
        assertFalse(tokens.authenticate(token.token()).isPresent());
    }

    @Test
    void storesHashOnlyAndCapsTheNumberOfTokens() {
        McpTokenService.Created first = tokens.create(alice, "agent");
        String hash = tokenRepository.findById(first.info().id()).orElseThrow().getTokenHash();
        assertFalse(first.token().contains(hash));
        assertEquals(64, hash.length());
        assertTrue(tokens.authenticate(first.token()).isPresent());
        assertNotNull(tokens.list(alice).getFirst().lastUsedAt());
        for (int i = 1; i < McpTokenService.MAX_ACTIVE_PER_USER; i++) {
            tokens.create(alice, "agent " + i);
        }
        org.junit.jupiter.api.Assertions.assertThrows(McpTokenService.LimitReachedException.class,
                () -> tokens.create(alice, "de trop"));
    }

    @Test
    void deletingAUserDeletesItsTokens() {
        McpTokenService.Created token = tokens.create(alice, "agent");
        users.delete(users.findById(alice.getId()).orElseThrow());
        assertTrue(tokenRepository.findById(token.info().id()).isEmpty());
        assertTrue(tokens.authenticate(token.token()).isEmpty());
    }

    private User user() {
        String name = "mcp" + UUID.randomUUID().toString().substring(0, 8);
        User user = users.save(User.builder().username(name).email(name + "@example.org").password("x")
                .enabled(true).roles(new java.util.HashSet<>()).build());
        created.add(user);
        return user;
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private int initialize(String header, String value) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri("/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(INITIALIZE));
        if (header != null) {
            request.header(header, value);
        }
        return send(request).statusCode();
    }

    private McpSyncClient client(String token) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://localhost:" + port)
                .endpoint("/mcp")
                .customizeRequest(request -> request.header("Authorization", "Bearer " + token))
                .build();
        McpSyncClient client = McpClient.sync(transport).build();
        client.initialize();
        return client;
    }

    private static String whoAmI(McpSyncClient client) {
        McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest("probe_whoami", Map.of()));
        return ((McpSchema.TextContent) result.content().getFirst()).text().replace("\"", "");
    }
}
