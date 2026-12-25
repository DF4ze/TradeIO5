package fr.ses10doigts.tradeIO5.security;

import fr.ses10doigts.tradeIO5.security.mcp.McpPrincipal;
import fr.ses10doigts.tradeIO5.security.service.impl.UserDetailsImpl;
import fr.ses10doigts.tradeIO5.service.logging.LogContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Ajoute l'id du compte authentifié au MDC. S'exécute après la chaîne Spring Security (ordre par défaut). */
@Component
public class MdcUserFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        try (LogContext ignored = LogContext.with(LogContext.USER, userId(SecurityContextHolder.getContext().getAuthentication()))) {
            filterChain.doFilter(request, response);
        }
    }

    private static Long userId(Authentication authentication) {
        Object principal = authentication == null ? null : authentication.getPrincipal();
        if (principal instanceof UserDetailsImpl user) {
            return user.getId();
        }
        return principal instanceof McpPrincipal mcp ? mcp.userId() : null;
    }
}
