package fr.ses10doigts.tradeIO5.security.mcp;

import fr.ses10doigts.tradeIO5.service.user.mcp.McpTokenService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Chaîne dédiée à {@code /mcp}, prioritaire sur la chaîne web : token Bearer seul (ni cookie JWT ni {@code X-Api-Key}),
 * 401 sinon. Hors {@code /mcp} le token n'est lu par aucun filtre.
 */
@Configuration
public class McpSecurityConfig {

    public static final String AUTHORITY = "MCP_ACCESS";

    /** Source unique du périmètre : utilisée aussi par les filtres web pour s'écarter de {@code /mcp}. */
    public static final RequestMatcher MCP_PATHS = new AntPathRequestMatcher("/mcp/**");

    @Bean
    @Order(1)
    SecurityFilterChain mcpFilterChain(HttpSecurity http, McpTokenService tokens,
            fr.ses10doigts.tradeIO5.security.ratelimit.LoginAttemptService attempts) throws Exception {
        SecurityContextRepository repository = new RequestAttributeSecurityContextRepository();
        http.securityMatcher(MCP_PATHS)
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .securityContext(context -> context.securityContextRepository(repository))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint((request, response, e) -> {
                            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                            response.setStatus(401);
                        }))
                .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority(AUTHORITY))
                .addFilterBefore(new McpTokenAuthFilter(tokens, repository, attempts), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
