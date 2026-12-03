package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.user.UserTradingSettings;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import fr.ses10doigts.tradeIO5.repository.UserTradingSettingsRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Types de notification que le user veut recevoir par e-mail. Opt-in par type ; un réglage jamais fait ({@code null}) vaut les défauts. Types user :
 * les {@link AlertType} ; types admin ({@link #ADMIN_TYPES}) : réservés aux administrateurs. Un type coupé dans l'app ({@code alertsDisabled}) ne
 * notifie pas non plus par mail (voir {@link MailDeliveryService}).
 */
@Service
@RequiredArgsConstructor
public class MailPreferencesService {

    /** Défaut user : les deux événements qui demandent une action du user (comme Telegram). */
    public static final Set<NotificationType> DEFAULT_USER_TYPES = Set.copyOf(EnumSet.of(NotificationType.CREDENTIAL_PROBLEM, NotificationType.PLAN_PROBLEM));
    /** Types du flux admin (alarmes SYSTEM CRIT, actif à valider), actifs par défaut chez un admin. */
    public static final Set<NotificationType> ADMIN_TYPES = Set.copyOf(EnumSet.of(NotificationType.DOCTOR_ALARM, NotificationType.ASSET_TO_VALIDATE));

    private final UserTradingSettingsRepository repository;

    /** Types proposés à ce user (les types admin seulement s'il est admin). */
    public static Set<NotificationType> choosable(User user) {
        Set<NotificationType> out = EnumSet.noneOf(NotificationType.class);
        for (AlertType type : AlertType.values()) {
            out.add(NotificationType.from(type));
        }
        if (TelegramLinkService.isAdmin(user)) {
            out.addAll(ADMIN_TYPES);
        }
        return out;
    }

    public static Set<NotificationType> defaults(User user) {
        Set<NotificationType> out = EnumSet.copyOf(DEFAULT_USER_TYPES);
        if (TelegramLinkService.isAdmin(user)) {
            out.addAll(ADMIN_TYPES);
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Set<NotificationType> types(User user) {
        String stored = repository.findByUser(user).map(UserTradingSettings::getMailTypes).orElse(null);
        Set<NotificationType> out = stored == null ? defaults(user) : parse(stored);
        out.retainAll(choosable(user));
        return out;
    }

    @Transactional
    public Set<NotificationType> setTypes(User user, Set<NotificationType> types) {
        Set<NotificationType> clean = EnumSet.noneOf(NotificationType.class);
        if (types != null) {
            clean.addAll(types);
        }
        clean.retainAll(choosable(user));
        UserTradingSettings s = settingsOf(user);
        s.setMailTypes(clean.stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
        repository.save(s);
        return clean;
    }

    /** Retire un type des envois par mail (lien de désinscription). */
    @Transactional
    public void unsubscribe(User user, NotificationType type) {
        if (type == NotificationType.DAILY_RECAP) {
            // Le récap n'est pas un type de la liste : il se coupe par son propre réglage (récap par mail).
            UserTradingSettings s = settingsOf(user);
            s.setRecapMail(false);
            repository.save(s);
            return;
        }
        Set<NotificationType> current = EnumSet.noneOf(NotificationType.class);
        current.addAll(types(user));
        current.remove(type);
        setTypes(user, current);
    }

    private UserTradingSettings settingsOf(User user) {
        return repository.findByUser(user).orElseGet(() -> UserTradingSettings.builder().user(user)
                .riskCursor(UserTradingSettingsService.DEFAULT_RISK_CURSOR).build());
    }

    static Set<NotificationType> parse(String csv) {
        Set<NotificationType> out = EnumSet.noneOf(NotificationType.class);
        if (csv == null || csv.isBlank()) {
            return out;
        }
        Arrays.stream(csv.split(",")).map(String::trim).filter(v -> !v.isEmpty()).forEach(v -> {
            try {
                out.add(NotificationType.valueOf(v));
            } catch (IllegalArgumentException ignored) {
                // type retiré du code : ignoré
            }
        });
        return out;
    }
}
