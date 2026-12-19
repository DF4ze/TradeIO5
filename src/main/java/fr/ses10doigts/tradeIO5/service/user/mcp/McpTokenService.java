package fr.ses10doigts.tradeIO5.service.user.mcp;

import fr.ses10doigts.tradeIO5.model.entity.user.McpToken;
import fr.ses10doigts.tradeIO5.repository.McpTokenRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.user.LinkTokens;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/** Tokens d'accès MCP : création (token rendu une seule fois), liste, révocation, authentification. */
@Slf4j
@Service
@RequiredArgsConstructor
public class McpTokenService {

    public static final String PREFIX = "tio_mcp_";
    public static final int MAX_ACTIVE_PER_USER = 10;
    private static final int NAME_MAX = 60;
    private static final int DISPLAY_PREFIX_LENGTH = PREFIX.length() + 4;

    public record TokenView(Long id, String name, String prefix, Instant createdAt, Instant lastUsedAt) {
    }

    public record Created(TokenView info, String token) {
        @Override
        public String toString() {
            return "Created[" + info + ", ***]";
        }
    }

    /** Porteur d'un token valide. */
    public record Owner(Long userId, String username) {
    }

    /** Plafond de tokens actifs atteint. */
    public static class LimitReachedException extends RuntimeException {
        public LimitReachedException() {
            super(MAX_ACTIVE_PER_USER + " accès au maximum : révoquez-en un");
        }
    }

    private final McpTokenRepository repository;

    @Value("${tradeio.mcp.last-used-throttle-minutes:15}")
    private long lastUsedThrottleMinutes;

    /** Durée de vie d'un nouveau token MCP, en jours. */
    @Value("${tradeio.mcp.token-ttl-days:90}")
    private long tokenTtlDays;

    @Transactional
    public Created create(User user, String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty() || clean.length() > NAME_MAX || clean.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Nom obligatoire (" + NAME_MAX + " caractères maximum)");
        }
        if (repository.countByUserIdAndRevokedAtIsNull(user.getId()) >= MAX_ACTIVE_PER_USER) {
            throw new LimitReachedException();
        }
        String token = PREFIX + LinkTokens.newToken();
        McpToken saved = repository.save(McpToken.builder()
                .user(user)
                .name(clean)
                .tokenHash(LinkTokens.hash(token))
                .tokenPrefix(token.substring(0, DISPLAY_PREFIX_LENGTH))
                .createdAt(Instant.now())
                .expiresAt(Instant.now().plus(tokenTtlDays, ChronoUnit.DAYS))
                .build());
        log.info("Token MCP {} créé pour '{}'", saved.getId(), user.getUsername());
        return new Created(view(saved), token);
    }

    @Transactional(readOnly = true)
    public List<TokenView> list(User user) {
        return repository.findByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(user.getId()).stream().map(McpTokenService::view).toList();
    }

    /** @return faux si le token n'existe pas, est déjà révoqué ou appartient à un autre utilisateur. */
    @Transactional
    public boolean revoke(User user, Long id) {
        return repository.findByIdAndUserIdAndRevokedAtIsNull(id, user.getId()).map(t -> {
            t.setRevokedAt(Instant.now());
            log.info("Token MCP {} révoqué par '{}'", id, user.getUsername());
            return true;
        }).orElse(false);
    }

    /** Relit le token et son utilisateur à chaque appel : révocation et désactivation immédiates. */
    @Transactional
    public Optional<Owner> authenticate(String token) {
        if (token == null || !token.startsWith(PREFIX) || !LinkTokens.isPlausible(token)) {
            return Optional.empty();
        }
        return repository.findActiveByHash(LinkTokens.hash(token))
                .filter(t -> t.getUser().isEnabled())
                .filter(t -> t.getExpiresAt() == null || t.getExpiresAt().isAfter(Instant.now()))
                .map(t -> {
                    Owner owner = new Owner(t.getUser().getId(), t.getUser().getUsername());
                    Instant now = Instant.now();
                    repository.touch(t.getId(), now, now.minus(lastUsedThrottleMinutes, ChronoUnit.MINUTES));
                    return owner;
                });
    }

    private static TokenView view(McpToken t) {
        return new TokenView(t.getId(), t.getName(), t.getTokenPrefix(), t.getCreatedAt(), t.getLastUsedAt());
    }
}
