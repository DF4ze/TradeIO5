package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRecipientResolver;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramBotsGateway;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Vue de la matrice de préférences pour l'interface : sections (user, administration), thèmes, cases et état de configuration des canaux. */
@Service
@RequiredArgsConstructor
public class NotificationMatrixService {

    /** Colonne ; {@code configured} faux : rien ne partira ({@code reason} dit pourquoi), les réglages sont conservés. */
    public record Column(PreferenceChannel channel, String label, boolean configured, String reason) {
    }

    /** Case applicable ({@code locked} : forcée). Une case absente de la ligne n'existe pas pour cet événement. */
    public record Cell(boolean enabled, boolean locked, boolean defaultEnabled) {
    }

    public record Row(String code, String label, String help, NotificationCatalog.Level level, Map<PreferenceChannel, Cell> cells) {
    }

    public record Group(String label, List<Row> rows) {
    }

    public record Section(NotificationFlow flow, List<Column> columns, List<Group> groups) {
    }

    public record Matrix(List<Section> sections) {
    }

    private final NotificationPreferenceService preferences;
    private final TelegramBotsGateway bots;
    private final TelegramLinkService links;
    private final MailGateway mail;
    private final MailRecipientResolver recipients;

    @Transactional(readOnly = true)
    public Matrix view(User user) {
        Map<NotificationCatalog, Set<PreferenceChannel>> effective = preferences.matrix(user);
        List<Section> sections = new ArrayList<>();
        sections.add(section(user, NotificationFlow.USER, effective));
        if (NotificationPreferenceService.isAdmin(user)) {
            sections.add(section(user, NotificationFlow.ADMIN, effective));
        }
        return new Matrix(sections);
    }

    private Section section(User user, NotificationFlow flow, Map<NotificationCatalog, Set<PreferenceChannel>> effective) {
        Map<NotificationCatalog.Theme, List<Row>> byTheme = new LinkedHashMap<>();
        for (NotificationCatalog event : NotificationCatalog.values()) {
            if (event.flow() != flow || !event.available()) {
                continue;
            }
            Map<PreferenceChannel, Cell> cells = new LinkedHashMap<>();
            for (PreferenceChannel channel : event.applicable()) {
                cells.put(channel, new Cell(effective.get(event).contains(channel), event.locked().contains(channel),
                        event.defaults().contains(channel)));
            }
            byTheme.computeIfAbsent(event.theme(), k -> new ArrayList<>())
                    .add(new Row(event.name(), event.label(), event.help(), event.level(), cells));
        }
        List<Column> columns = new ArrayList<>();
        columns.add(new Column(PreferenceChannel.ON_APP, "App", true, null));
        columns.add(telegram(user, TelegramBotRole.of(flow)));
        columns.add(mailColumn(user));
        if (flow == NotificationFlow.USER) {
            columns.add(new Column(PreferenceChannel.RECAP, "Récap", true, null));
        }
        return new Section(flow, columns,
                byTheme.entrySet().stream().map(e -> new Group(e.getKey().label(), e.getValue())).toList());
    }

    private Column telegram(User user, TelegramBotRole role) {
        String reason = !bots.available(role) ? "Telegram n'est pas configuré sur ce serveur."
                : links.find(user, role).isEmpty() ? (role == TelegramBotRole.SYSTEM
                ? "Bot système non lié : liez-le dans la carte Telegram." : "Telegram non lié : liez le bot dans la carte Telegram.") : null;
        return new Column(PreferenceChannel.TELEGRAM, "Telegram", reason == null, reason);
    }

    private Column mailColumn(User user) {
        String reason = !mail.available() ? "L'envoi d'e-mails n'est pas configuré sur ce serveur."
                : recipients.recipient(user).isEmpty() ? "Adresse e-mail non vérifiée ou non distribuable : voir la carte E-mail." : null;
        return new Column(PreferenceChannel.MAIL, "E-mail", reason == null, reason);
    }
}
