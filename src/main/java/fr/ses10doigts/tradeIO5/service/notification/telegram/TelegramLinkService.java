package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramLink;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramLinkToken;
import fr.ses10doigts.tradeIO5.repository.notification.TelegramLinkRepository;
import fr.ses10doigts.tradeIO5.repository.notification.TelegramLinkTokenRepository;
import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Liaison d'un user à un chat Telegram : jeton à usage unique (deep link {@code https://t.me/<bot>?start=<jeton>}, 15 min, stocké haché),
 * consommé par la commande {@code /start <jeton>} du bot, déliaison par l'app ou par {@code /stop}. Le bot SYSTEM est réservé aux admins.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TelegramLinkService {

    public static final Duration TOKEN_TTL = Duration.ofMinutes(15);

    public record LinkToken(String url, Instant expiresAt) {
    }

    public enum LinkResult {
        LINKED, INVALID, CHAT_TAKEN
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final TelegramLinkRepository links;
    private final TelegramLinkTokenRepository tokens;
    private final TelegramBotsGateway bots;
    private final TelegramPreferencesService preferences;
    private final DomainClock clock;

    /** Nouveau jeton (l'ancien est invalidé) et son lien. {@code 403} si le bot SYSTEM est demandé par un non-admin, {@code 503} si le bot est indisponible. */
    @Transactional
    public LinkToken createToken(User user, TelegramBotRole role) {
        requireAllowed(user, role);
        if (!bots.available(role)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Telegram indisponible");
        }
        Instant now = clock.now();
        String username;
        try {
            username = bots.info(role, now).username();
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Telegram injoignable ou bot refusé");
        }
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Nom du bot inconnu");
        }
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        tokens.deleteByUserAndBot(user, role);
        tokens.save(TelegramLinkToken.builder().user(user).bot(role).tokenHash(hash(token)).expiresAt(now.plus(TOKEN_TTL)).build());
        return new LinkToken("https://t.me/" + username + "?start=" + token, now.plus(TOKEN_TTL));
    }

    /** Consomme le jeton reçu par {@code /start} : lie le chat au user. Jeton inconnu, expiré, déjà utilisé ou d'un autre bot ⇒ {@link LinkResult#INVALID}. */
    @Transactional
    public LinkResult consume(TelegramBotRole role, String token, Long chatId) {
        if (token == null || token.isBlank() || chatId == null) {
            return LinkResult.INVALID;
        }
        Instant now = clock.now();
        Optional<TelegramLinkToken> found = tokens.findByTokenHash(hash(token.trim()));
        if (found.isEmpty() || found.get().getBot() != role || found.get().getUsedAt() != null || !now.isBefore(found.get().getExpiresAt())) {
            return LinkResult.INVALID;
        }
        TelegramLinkToken t = found.get();
        User user = t.getUser();
        if (user.getArchivedAt() != null || !user.isEnabled() || (role == TelegramBotRole.SYSTEM && !isAdmin(user))) {
            return LinkResult.INVALID;
        }
        Optional<TelegramLink> sameChat = links.findByChatIdAndBot(chatId, role);
        if (sameChat.isPresent() && !sameChat.get().getUser().getId().equals(user.getId())) {
            return LinkResult.CHAT_TAKEN;
        }
        t.setUsedAt(now);
        tokens.save(t);
        TelegramLink link = links.findByUserAndBot(user, role).orElseGet(() -> TelegramLink.builder().user(user).bot(role).build());
        link.setChatId(chatId);
        link.setLinkedAt(now);
        link.setBotUserId(currentBotId(role, now));
        links.save(link);
        if (role == TelegramBotRole.USER) {
            preferences.applyDefaultIfUnset(user);
        }
        log.info("Telegram : {} lié au bot {}", user.getUsername(), role);
        return LinkResult.LINKED;
    }

    @Transactional
    public void unlink(User user, TelegramBotRole role) {
        links.findByUserAndBot(user, role).ifPresent(l -> {
            links.delete(l);
            log.info("Telegram : {} délié du bot {}", user.getUsername(), role);
        });
        tokens.deleteByUserAndBot(user, role);
    }

    /** Déliaison demandée depuis le chat (/stop). @return true si une liaison existait. */
    @Transactional
    public boolean unlinkChat(TelegramBotRole role, Long chatId) {
        Optional<TelegramLink> link = links.findByChatIdAndBot(chatId, role);
        link.ifPresent(links::delete);
        return link.isPresent();
    }

    /**
     * Liaison valide du user pour ce bot. Si le token du bot a été remplacé par celui d'un autre bot (identité {@code getMe} différente de celle
     * enregistrée à la liaison), le chat n'appartient plus à ce bot : la liaison est supprimée. Identité inconnue (anciennes liaisons) : adoptée.
     * Telegram injoignable : liaison conservée.
     */
    @Transactional
    public Optional<TelegramLink> find(User user, TelegramBotRole role) {
        Optional<TelegramLink> link = links.findByUserAndBot(user, role);
        if (link.isEmpty() || !bots.available(role)) {
            return link;
        }
        Long current = currentBotId(role, clock.now());
        if (current == null) {
            return link;
        }
        TelegramLink l = link.get();
        if (l.getBotUserId() == null) {
            l.setBotUserId(current);
            links.save(l);
        } else if (!l.getBotUserId().equals(current)) {
            links.delete(l);
            log.info("Telegram : liaison de {} supprimée (le bot {} a changé de token)", user.getUsername(), role);
            return Optional.empty();
        }
        return link;
    }

    private Long currentBotId(TelegramBotRole role, Instant now) {
        try {
            return bots.available(role) ? bots.info(role, now).id() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Transactional(readOnly = true)
    public List<TelegramLink> linksOf(User user) {
        return links.findByUser(user);
    }

    /** Purge des jetons expirés ou utilisés. */
    @Transactional
    public int purgeTokens() {
        return tokens.purge(clock.now());
    }

    private static void requireAllowed(User user, TelegramBotRole role) {
        if (role == TelegramBotRole.SYSTEM && !isAdmin(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bot système réservé aux administrateurs");
        }
    }

    public static boolean isAdmin(User user) {
        return user.getRoles() != null && user.getRoles().stream().anyMatch(r -> r.getName() == ERole.ROLE_ADMIN);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
