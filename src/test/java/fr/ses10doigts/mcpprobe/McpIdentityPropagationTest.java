package fr.ses10doigts.mcpprobe;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * L'identité posée par un filtre HTTP sur {@code /mcp} est lisible via {@link SecurityContextHolder} dans le thread
 * qui exécute le tool, sans fuite entre deux clients parallèles. Hors du package applicatif : contexte minimal.
 */
@SpringBootTest(classes = McpIdentityPropagationTest.ProbeApp.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.ai.mcp.server.protocol=STREAMABLE", "spring.ai.mcp.server.type=SYNC",
                "spring.autoconfigure.exclude="
                        + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration,"
                        + "com.openai.springboot.OpenAIClientAutoConfiguration"})
class McpIdentityPropagationTest {

    private static final String USER_HEADER = "X-Probe-User";

    @LocalServerPort
    private int port;

    @Test
    void toolSeesTheIdentityOfItsOwnRequestOnly() {
        try (McpSyncClient alice = client("alice"); McpSyncClient bob = client("bob");
             McpSyncClient anonymous = client(null);
             ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<McpSyncClient> clients = List.of(alice, bob, anonymous);
            List<String> expected = List.of("alice", "bob", "none");

            List<CompletableFuture<Void>> calls = IntStream.range(0, 60)
                    .mapToObj(i -> CompletableFuture.runAsync(
                            () -> assertEquals(expected.get(i % 3), whoAmI(clients.get(i % 3))), pool))
                    .toList();
            calls.forEach(CompletableFuture::join);
        }
    }

    private McpSyncClient client(String user) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://localhost:" + port)
                .endpoint("/mcp")
                .customizeRequest(request -> {
                    if (user != null) {
                        request.header(USER_HEADER, user);
                    }
                })
                .build();
        McpSyncClient client = McpClient.sync(transport).build();
        client.initialize();
        return client;
    }

    private static String whoAmI(McpSyncClient client) {
        McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest("probe_whoami", Map.of()));
        return ((McpSchema.TextContent) result.content().getFirst()).text().replace("\"", "");
    }

    static class ProbeTools {
        @Tool(name = "probe_whoami", description = "test")
        public String whoAmI() throws InterruptedException {
            Thread.sleep(20);
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            return auth == null || "anonymousUser".equals(auth.getName()) ? "none" : auth.getName();
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class ProbeApp {
        @Bean
        ToolCallbackProvider probeToolCallbackProvider() {
            return MethodToolCallbackProvider.builder().toolObjects(new ProbeTools()).build();
        }

        @Bean
        SecurityFilterChain probeFilterChain(HttpSecurity http) throws Exception {
            OncePerRequestFilter headerAuth = new OncePerRequestFilter() {
                @Override
                protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                                FilterChain chain) throws ServletException, IOException {
                    String user = request.getHeader(USER_HEADER);
                    if (user != null) {
                        SecurityContextHolder.getContext()
                                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
                    }
                    chain.doFilter(request, response);
                }
            };
            return http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .addFilterBefore(headerAuth, UsernamePasswordAuthenticationFilter.class)
                    .build();
        }
    }
}
