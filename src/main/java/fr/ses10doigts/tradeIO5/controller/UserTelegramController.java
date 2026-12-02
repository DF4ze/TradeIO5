package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramBotsGateway;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramLinkService;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramLinkService.LinkToken;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramPreferencesService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Canal Telegram de l'utilisateur connecté : état des liaisons, lien de liaison à usage unique ({@code /start <jeton>}), déliaison, types d'événements
 * envoyés. Le bot {@code system} (alarmes Docteur) est réservé aux administrateurs ; le bot {@code user} sert aux événements du compte.
 * Aucune donnée sensible dans les réponses (ni token de bot, ni chat_id).
 */
@RestController
@RequestMapping("/api/user/telegram")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class UserTelegramController {

    private final TelegramLinkService links;
    private final TelegramPreferencesService preferences;
    private final TelegramBotsGateway bots;
    private final IAuthenticationFacade authenticationFacade;
    private final org.springframework.core.env.Environment environment;

    /** {@code available} : bot configuré côté serveur (sinon le canal est masqué dans l'UI) ; {@code linked} : un chat est lié. */
    public record BotState(String role, boolean available, boolean linked, Instant linkedAt) {
    }

    public record TelegramState(List<BotState> bots, Set<AlertType> types, Set<AlertType> defaultTypes, boolean testEnabled) {
    }

    public record TypesRequest(Set<AlertType> types) {
    }

    @GetMapping
    public TelegramState get() {
        User user = authenticationFacade.getConnectedUser();
        List<BotState> states = new ArrayList<>();
        for (TelegramBotRole role : TelegramBotRole.values()) {
            if (role == TelegramBotRole.SYSTEM && !TelegramLinkService.isAdmin(user)) {
                continue;
            }
            var link = links.find(user, role);
            states.add(new BotState(path(role), bots.available(role), link.isPresent(), link.map(l -> l.getLinkedAt()).orElse(null)));
        }
        return new TelegramState(states, preferences.types(user), TelegramPreferencesService.DEFAULT_TYPES, devProfile());
    }

    /** Nouveau lien {@code https://t.me/<bot>?start=<jeton>} valable 15 min (remplace le précédent). */
    @PostMapping("/{role}/link")
    public LinkToken link(@PathVariable String role) {
        return links.createToken(authenticationFacade.getConnectedUser(), parse(role));
    }

    /** Dev seulement : envoie un message basique au chat lié (404 hors profil dev, 409 si non lié, 502 si Telegram refuse). */
    @PostMapping("/{role}/test")
    public void test(@PathVariable String role) {
        if (!devProfile()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        TelegramBotRole r = parse(role);
        User user = authenticationFacade.getConnectedUser();
        var link = links.find(user, r).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Telegram non lié"));
        try {
            bots.send(r, link.getChatId(), "✅ TradeIO — message de test (" + path(r) + ")");
        } catch (fr.ses10doigts.telegrambots.exception.TelegramSendException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Envoi refusé : " + e.getReason());
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Envoi impossible");
        }
    }

    @DeleteMapping("/{role}")
    public void unlink(@PathVariable String role) {
        links.unlink(authenticationFacade.getConnectedUser(), parse(role));
    }

    /** Remplace les types d'événements envoyés sur Telegram (flux user, bot {@code user}). */
    @PutMapping("/types")
    public Set<AlertType> types(@RequestBody TypesRequest request) {
        return preferences.setTypes(authenticationFacade.getConnectedUser(), request.types());
    }

    private boolean devProfile() {
        return environment.acceptsProfiles(org.springframework.core.env.Profiles.of("dev"));
    }

    private static String path(TelegramBotRole role) {
        return role.name().toLowerCase(Locale.ROOT);
    }

    private static TelegramBotRole parse(String role) {
        try {
            return TelegramBotRole.valueOf(role.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bot inconnu");
        }
    }
}
