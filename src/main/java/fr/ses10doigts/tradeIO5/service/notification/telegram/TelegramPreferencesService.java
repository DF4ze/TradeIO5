package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.tradeIO5.model.entity.user.UserTradingSettings;
import fr.ses10doigts.tradeIO5.model.enumerate.AlertType;
import fr.ses10doigts.tradeIO5.repository.UserTradingSettingsRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Types d'alertes que le user veut recevoir sur Telegram (bot user). Opt-in par type ; un type coupé dans l'app ({@code alertsDisabled}) ne notifie pas non plus Telegram. */
@Service
@RequiredArgsConstructor
public class TelegramPreferencesService {

    /** Défaut posé à la première liaison du bot user : les deux événements qui demandent une action du user. */
    public static final Set<AlertType> DEFAULT_TYPES = Set.copyOf(EnumSet.of(AlertType.CREDENTIAL_PROBLEM, AlertType.PLAN_PROBLEM));

    private final UserTradingSettingsRepository repository;

    @Transactional(readOnly = true)
    public Set<AlertType> types(User user) {
        return repository.findByUser(user).map(s -> parse(s.getTelegramTypes())).orElseGet(() -> EnumSet.noneOf(AlertType.class));
    }

    @Transactional
    public Set<AlertType> setTypes(User user, Set<AlertType> types) {
        UserTradingSettings s = settingsOf(user);
        Set<AlertType> clean = types == null || types.isEmpty() ? EnumSet.noneOf(AlertType.class) : EnumSet.copyOf(types);
        s.setTelegramTypes(clean.stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
        repository.save(s);
        return clean;
    }

    /** À la première liaison seulement (jamais réglé) : pose {@link #DEFAULT_TYPES}. Un réglage existant, même vide, est conservé. */
    @Transactional
    public void applyDefaultIfUnset(User user) {
        UserTradingSettings s = settingsOf(user);
        if (s.getTelegramTypes() == null) {
            setTypes(user, DEFAULT_TYPES);
        }
    }

    private UserTradingSettings settingsOf(User user) {
        return repository.findByUser(user).orElseGet(() -> UserTradingSettings.builder().user(user)
                .riskCursor(UserTradingSettingsService.DEFAULT_RISK_CURSOR).build());
    }

    static Set<AlertType> parse(String csv) {
        Set<AlertType> out = EnumSet.noneOf(AlertType.class);
        if (csv == null || csv.isBlank()) {
            return out;
        }
        Arrays.stream(csv.split(",")).map(String::trim).filter(v -> !v.isEmpty()).forEach(v -> {
            try {
                out.add(AlertType.valueOf(v));
            } catch (IllegalArgumentException ignored) {
                // type retiré du code : ignoré
            }
        });
        return out;
    }
}
