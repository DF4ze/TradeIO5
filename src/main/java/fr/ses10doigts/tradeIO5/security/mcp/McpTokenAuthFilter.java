package fr.ses10doigts.tradeIO5.security.mcp;

import fr.ses10doigts.tradeIO5.service.user.mcp.McpTokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * {@code Authorization: Bearer} de {@code /mcp}. Pose uniquement l'autorité {@link McpSecurityConfig#AUTHORITY}
 * (jamais les rôles web). Volontairement pas un bean : sinon Spring Boot l'appliquerait à toutes les routes.
 */
@RequiredArgsConstructor
class McpTokenAuthFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final McpTokenService tokens;
    private final SecurityContextRepository contextRepository;
    private final fr.ses10doigts.tradeIO5.security.ratelimit.LoginAttemptService attempts;

    /** Clé du compteur d'échecs de jeton MCP (par IP, indépendant des comptes web). */
    private static final String MCP_KEY = "mcp-token";

    /** Plafond de requêtes MCP par utilisateur et par minute. */
    private static final fr.ses10doigts.tradeIO5.security.ratelimit.SlidingWindowLimiter RATE =
            new fr.ses10doigts.tradeIO5.security.ratelimit.SlidingWindowLimiter(120, java.time.Duration.ofMinutes(1));
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(McpTokenAuthFilter.class);

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            String ip = request.getRemoteAddr();
            if (attempts.isBlocked(MCP_KEY + ip, ip)) {
                response.sendError(429);
                return;
            }
            var authenticated = tokens.authenticate(header.substring(BEARER.length()).trim());
            if (authenticated.isEmpty()) {
                attempts.recordFailure(MCP_KEY + ip, ip);
            }
            if (authenticated.isPresent() && !RATE.tryAcquire("mcp:" + authenticated.get().userId())) {
                LOG.warn("SECURITY_AUDIT MCP débit dépassé : compte='{}' ip={}", authenticated.get().username(), ip);
                response.sendError(429);
                return;
            }
            authenticated.ifPresent(owner -> {
                LOG.info("SECURITY_AUDIT MCP usage : compte='{}' ip={} chemin={}", owner.username(), ip, request.getRequestURI());
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(new UsernamePasswordAuthenticationToken(
                        new McpPrincipal(owner.userId(), owner.username()), null,
                        List.of(new SimpleGrantedAuthority(McpSecurityConfig.AUTHORITY))));
                SecurityContextHolder.setContext(context);
                // relu par les dispatchs asynchrones du transport Streamable HTTP
                contextRepository.saveContext(context, request, response);
            });
        }
        filterChain.doFilter(request, response);
    }
}
