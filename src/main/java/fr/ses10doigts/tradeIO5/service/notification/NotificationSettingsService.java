package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.DeliveryChannel;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.user.UserTradingSettings;
import fr.ses10doigts.tradeIO5.repository.UserTradingSettingsRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

/**
 * Réglages de notification du user, hors types par canal : récap quotidien (activation, canaux, heure) et heures calmes (plage pendant laquelle les remises
 * Telegram / Mail sont différées ; On App inchangé). Heures en minutes depuis minuit, <b>heure de Paris fixe</b> ({@link NotificationDefaults#ZONE}).
 */
@Service
@RequiredArgsConstructor
public class NotificationSettingsService {

    /** Vue des réglages (valeurs effectives : les défauts sont déjà appliqués, sauf la plage calme où {@code null} = aucune). */
    public record Settings(boolean recapEnabled, boolean recapMail, boolean recapTelegram, int recapMinute, Integer quietStartMin, Integer quietEndMin) {
    }

    private final UserTradingSettingsRepository repository;

    @Transactional(readOnly = true)
    public Settings get(User user) {
        return repository.findByUser(user).map(NotificationSettingsService::view).orElseGet(() -> new Settings(true, true, true,
                NotificationDefaults.DEFAULT_RECAP_MINUTE, null, null));
    }

    /** Remplace les réglages ; heures hors bornes ou hors pas de 15 min : {@link IllegalArgumentException}. Une plage vide ({@code start == end}) = aucune. */
    @Transactional
    public Settings update(User user, Settings in) {
        checkMinute(in.recapMinute(), true);
        boolean noQuiet = in.quietStartMin() == null || in.quietEndMin() == null || in.quietStartMin().equals(in.quietEndMin());
        if (!noQuiet) {
            checkMinute(in.quietStartMin(), false);
            checkMinute(in.quietEndMin(), false);
        }
        UserTradingSettings s = repository.findByUser(user).orElseGet(() -> UserTradingSettings.builder().user(user)
                .riskCursor(UserTradingSettingsService.DEFAULT_RISK_CURSOR).build());
        s.setRecapEnabled(in.recapEnabled());
        s.setRecapMail(in.recapMail());
        s.setRecapTelegram(in.recapTelegram());
        s.setRecapMinute(in.recapMinute());
        s.setQuietStartMin(noQuiet ? null : in.quietStartMin());
        s.setQuietEndMin(noQuiet ? null : in.quietEndMin());
        return view(repository.save(s));
    }

    /** Le récap est-il voulu sur ce canal (récap actif et canal coché) ? ON_APP : toujours si le récap est actif. */
    @Transactional(readOnly = true)
    public boolean recapWanted(User user, DeliveryChannel channel) {
        Settings s = get(user);
        return s.recapEnabled() && switch (channel) {
            case MAIL -> s.recapMail();
            case TELEGRAM -> s.recapTelegram();
            default -> true;
        };
    }

    /**
     * Fin des heures calmes si {@code now} est dans la plage du destinataire, sinon vide. Jamais différé : l'alarme SYSTEM CRIT du flux admin
     * ({@code DOCTOR_ALARM}, gravité ERROR). Tout le reste (actif à valider, flux user, récap) est différé.
     */
    @Transactional(readOnly = true)
    public Optional<Instant> deferUntil(Notification n, Instant now) {
        if (n.getFlow() == NotificationFlow.ADMIN && n.getType() == NotificationType.DOCTOR_ALARM && n.getSeverity() == NotificationSeverity.ERROR) {
            return Optional.empty();
        }
        Settings s = get(n.getUser());
        return quietEnd(s.quietStartMin(), s.quietEndMin(), now, NotificationDefaults.ZONE);
    }

    /** Pure : fin de la plage {@code [start, end)} (peut franchir minuit) qui contient {@code now}, vide si {@code now} est hors plage ou la plage vide. */
    public static Optional<Instant> quietEnd(Integer start, Integer end, Instant now, ZoneId zone) {
        if (start == null || end == null || start.equals(end)) {
            return Optional.empty();
        }
        ZonedDateTime local = now.atZone(zone);
        int minute = local.getHour() * 60 + local.getMinute();
        boolean crossing = start > end;
        boolean inside = crossing ? (minute >= start || minute < end) : (minute >= start && minute < end);
        if (!inside) {
            return Optional.empty();
        }
        LocalDate endDate = crossing && minute >= start ? local.toLocalDate().plusDays(1) : local.toLocalDate();
        return Optional.of(ZonedDateTime.of(endDate, LocalTime.of(end / 60, end % 60), zone).toInstant());
    }

    private static Settings view(UserTradingSettings s) {
        return new Settings(!Boolean.FALSE.equals(s.getRecapEnabled()), !Boolean.FALSE.equals(s.getRecapMail()), !Boolean.FALSE.equals(s.getRecapTelegram()),
                s.getRecapMinute() == null ? NotificationDefaults.DEFAULT_RECAP_MINUTE : s.getRecapMinute(), s.getQuietStartMin(), s.getQuietEndMin());
    }

    private static void checkMinute(Integer minute, boolean step) {
        if (minute == null || minute < 0 || minute >= 24 * 60 || (step && minute % NotificationDefaults.RECAP_STEP_MINUTES != 0)) {
            throw new IllegalArgumentException("heure invalide (minutes depuis minuit, 0 à 1439, pas de " + NotificationDefaults.RECAP_STEP_MINUTES + " min)");
        }
    }
}
