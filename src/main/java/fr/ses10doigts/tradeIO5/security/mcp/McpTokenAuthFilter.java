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

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            tokens.authenticate(header.substring(BEARER.length()).trim()).ifPresent(owner -> {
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
