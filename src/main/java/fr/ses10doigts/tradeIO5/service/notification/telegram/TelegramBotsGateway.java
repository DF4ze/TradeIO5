package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.telegrambots.configuration.TelegramBotProperties;
import fr.ses10doigts.telegrambots.configuration.TelegramProperties;
import fr.ses10doigts.telegrambots.model.TelegramBotInfo;
import fr.ses10doigts.telegrambots.model.TelegramBotStatus;
import fr.ses10doigts.telegrambots.service.bot.TelegramBotRegistrationManager;
import fr.ses10doigts.telegrambots.service.sender.SimpleTelegramSender;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Seul point d'accès de TradeIO à la lib Telegram : deux bots (SYSTEM pour les admins, USER pour les users), identifiés par
 * {@code tradeio.telegram.system-bot-id} / {@code user-bot-id} dans la config {@code telegram.bots[]} de la lib. Propriété {@code telegram.enabled}
 * absente, ou bot non déclaré ⇒ bot indisponible ({@link #available}) : le canal se désactive proprement, rien ne plante.
 */
@Component
public class TelegramBotsGateway {

    static final Duration INFO_TTL = Duration.ofHours(1);

    private record CachedInfo(TelegramBotInfo info, Instant at) {
    }

    private final ObjectProvider<SimpleTelegramSender> sender;
    private final ObjectProvider<TelegramProperties> properties;
    private final ObjectProvider<TelegramBotRegistrationManager> registration;
    private final String systemBotId;
    private final String userBotId;
    private final String appUrl;
    private final Map<TelegramBotRole, CachedInfo> infos = new ConcurrentHashMap<>();

    public TelegramBotsGateway(ObjectProvider<SimpleTelegramSender> sender, ObjectProvider<TelegramProperties> properties,
                               ObjectProvider<TelegramBotRegistrationManager> registration,
                               @Value("${tradeio.telegram.system-bot-id:system}") String systemBotId,
                               @Value("${tradeio.telegram.user-bot-id:user}") String userBotId,
                               @Value("${tradeio.telegram.app-url:}") String appUrl) {
        this.sender = sender;
        this.properties = properties;
        this.registration = registration;
        this.systemBotId = systemBotId;
        this.userBotId = userBotId;
        this.appUrl = appUrl == null ? "" : appUrl.replaceAll("/+$", "");
    }

    public String botId(TelegramBotRole role) {
        return role == TelegramBotRole.SYSTEM ? systemBotId : userBotId;
    }

    public Optional<TelegramBotRole> roleOf(String botId) {
        if (botId == null) {
            return Optional.empty();
        }
        if (botId.equals(systemBotId)) {
            return Optional.of(TelegramBotRole.SYSTEM);
        }
        return botId.equals(userBotId) ? Optional.of(TelegramBotRole.USER) : Optional.empty();
    }

    /** Bot configuré (lib activée, bot déclaré, sender présent). Ne présume pas que le token soit accepté (voir le contrôle du Docteur). */
    public boolean available(TelegramBotRole role) {
        TelegramProperties props = properties.getIfAvailable();
        if (props == null || !props.isEnabled() || sender.getIfAvailable() == null) {
            return false;
        }
        String id = botId(role);
        return props.getBots().stream().map(TelegramBotProperties::getId).anyMatch(id::equals);
    }

    /** Identité du bot (getMe), mise en cache 1 h ; lève {@code TelegramSendException} si le token est rejeté ou Telegram injoignable. */
    public TelegramBotInfo info(TelegramBotRole role, Instant now) {
        CachedInfo cached = infos.get(role);
        if (cached != null && now.isBefore(cached.at().plus(INFO_TTL))) {
            return cached.info();
        }
        TelegramBotInfo info = requireSender().getBotInfo(botId(role));
        infos.put(role, new CachedInfo(info, now));
        return info;
    }

    /** Envoi texte ; lève {@code TelegramSendException} (cause typée) en cas d'échec. */
    public void send(TelegramBotRole role, Long chatId, String text) {
        requireSender().sendMessageOrThrow(botId(role), chatId, text);
    }

    /** Santé du polling du bot, ou vide si la lib est inactive. */
    public Optional<TelegramBotStatus> pollingStatus(TelegramBotRole role) {
        TelegramBotRegistrationManager manager = registration.getIfAvailable();
        if (manager == null || !available(role)) {
            return Optional.empty();
        }
        return Optional.of(manager.getStatus(botId(role)));
    }

    /** URL publique de l'app (sans « / » final), vide si non configurée : le texte Telegram n'a alors pas de lien. */
    public String appUrl() {
        return appUrl;
    }

    private SimpleTelegramSender requireSender() {
        SimpleTelegramSender s = sender.getIfAvailable();
        if (s == null) {
            throw new IllegalStateException("Telegram indisponible (telegram.enabled absent)");
        }
        return s;
    }
}
