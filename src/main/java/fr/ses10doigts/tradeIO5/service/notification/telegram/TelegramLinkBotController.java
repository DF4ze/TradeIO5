package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.telegrambots.model.TelegramUpdateContext;
import fr.ses10doigts.telegrambots.service.poller.handler.annot.Command;
import fr.ses10doigts.telegrambots.service.poller.handler.annot.TelegramController;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.util.Optional;

/** Commandes des deux bots : {@code /start <jeton>} lie le chat au compte (jeton du deep link), {@code /stop} délie. Chat privé uniquement. Inactif sans {@code telegram.enabled}. */
@TelegramController
@ConditionalOnProperty(prefix = "telegram", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class TelegramLinkBotController {

    static final String PRIVATE_ONLY = "Utilisez ce bot en conversation privée.";
    static final String HOW_TO_LINK = "Pour lier ce chat, ouvrez le lien proposé dans TradeIO (Réglages utilisateur > Notifications).";
    static final String INVALID = "Lien invalide ou expiré. Générez-en un nouveau dans TradeIO (Réglages utilisateur > Notifications).";
    static final String LINKED = "✅ Compte lié. Les notifications TradeIO arriveront ici (détail dans l'app). /stop pour délier.";
    static final String TAKEN = "Ce chat est déjà lié à un autre compte TradeIO.";
    static final String UNLINKED = "Chat délié. Vous ne recevrez plus de notifications ici.";
    static final String NOT_LINKED = "Ce chat n'est lié à aucun compte.";

    private final TelegramBotsGateway bots;
    private final TelegramLinkService linkService;

    @Command(value = "/start", description = "Lier ce chat à votre compte TradeIO")
    public String start(TelegramUpdateContext ctx) {
        Optional<TelegramBotRole> role = bots.roleOf(ctx.getBotId());
        if (role.isEmpty()) {
            return null;
        }
        if (!isPrivateChat(ctx)) {
            return PRIVATE_ONLY;
        }
        if (ctx.getArgs() == null || ctx.getArgs().isEmpty()) {
            return HOW_TO_LINK;
        }
        return switch (linkService.consume(role.get(), ctx.getArgs().getFirst(), ctx.getChatId())) {
            case LINKED -> LINKED;
            case CHAT_TAKEN -> TAKEN;
            case INVALID -> INVALID;
        };
    }

    @Command(value = "/stop", description = "Délier ce chat de votre compte TradeIO")
    public String stop(TelegramUpdateContext ctx) {
        Optional<TelegramBotRole> role = bots.roleOf(ctx.getBotId());
        if (role.isEmpty()) {
            return null;
        }
        if (!isPrivateChat(ctx)) {
            return PRIVATE_ONLY;
        }
        return linkService.unlinkChat(role.get(), ctx.getChatId()) ? UNLINKED : NOT_LINKED;
    }

    private static boolean isPrivateChat(TelegramUpdateContext ctx) {
        return ctx.getMessage() != null && ctx.getMessage().getChat() != null && ctx.getMessage().getChat().isUserChat()
                && ctx.getChatId() != null;
    }
}
