package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderStep;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepSide;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;
import fr.ses10doigts.tradeIO5.model.entity.user.UserTradingSettings;
import fr.ses10doigts.tradeIO5.repository.UserTradingSettingsRepository;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderStepRepository;
import fr.ses10doigts.tradeIO5.repository.notification.NotificationRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.UserTradingSettingsService;
import fr.ses10doigts.tradeIO5.service.doctor.JobOutcome;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Récap quotidien du flux USER : événements du jour agrégés (ordres réels exécutés, qui ne sont pas notifiés à l'unité, et notifications du user), à
 * l'heure choisie par le user ({@link NotificationSettingsService}, dans son fuseau). Le récap est une {@code Notification} {@code DAILY_RECAP} (INFO) :
 * canaux (ligne « récap quotidien » de la matrice), remises et purge sont ceux du modèle commun. Rien à dire dans la fenêtre ⇒ aucune notification.
 *
 * <p>Fenêtre = {@code [dernier récap, maintenant)} (jalon {@code last_recap_at}) : un arrêt du serveur est rattrapé au passage suivant sans trou ni
 * doublon. Le message est <b>sans montant ni solde</b> (comptes et actifs seulement) : il sort tel quel sur Mail et Telegram. Le job
 * ({@code DailyRecapJob}) passe toutes les 15 min ; un user n'est traité qu'une fois par jour de son fuseau.
 */
@Slf4j
@Service
public class DailyRecapService {

    private static final int MESSAGE_MAX = Notification.TEXT_MAX;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");

    private final UserRepository users;
    private final UserTradingSettingsRepository settingsRepository;
    private final NotificationSettingsService settings;
    private final RainbowLiveOrderStepRepository steps;
    private final NotificationRepository notifications;
    private final NotificationService notificationService;
    private final NotificationPreferenceService preferences;
    private final DomainClock clock;
    private final TransactionTemplate tx;

    public DailyRecapService(UserRepository users, UserTradingSettingsRepository settingsRepository, NotificationSettingsService settings,
                             RainbowLiveOrderStepRepository steps, NotificationRepository notifications, NotificationService notificationService,
                             NotificationPreferenceService preferences, DomainClock clock, PlatformTransactionManager txManager) {
        this.preferences = preferences;
        this.users = users;
        this.settingsRepository = settingsRepository;
        this.settings = settings;
        this.steps = steps;
        this.notifications = notifications;
        this.notificationService = notificationService;
        this.clock = clock;
        this.tx = new TransactionTemplate(txManager);
    }

    /** Passe sur tous les users actifs ; l'échec d'un user n'arrête pas les autres. Erreurs = users en échec. */
    public JobOutcome runDue() {
        int sent = 0;
        int errors = 0;
        int due = 0;
        for (User user : users.findByEnabledTrueAndArchivedAtIsNull()) {
            try {
                Boolean created = tx.execute(status -> process(user, clock.now()));
                if (created != null) {
                    due++;
                    if (created) {
                        sent++;
                    }
                }
            } catch (RuntimeException e) {
                errors++;
                log.warn("Récap quotidien : traitement impossible pour {} : {}", user.getUsername(), e.toString());
            }
        }
        return new JobOutcome(errors, due + " récap(s) dû(s), " + sent + " créé(s)");
    }

    /**
     * Traite un user : {@code null} s'il n'est pas dû, sinon {@code true} si un récap a été créé et {@code false} s'il n'y avait rien à dire. Dans les deux
     * cas dus, le jalon avance (et l'éventuel récap précédent est clos).
     */
    Boolean process(User user, Instant now) {
        UserTradingSettings row = settingsRepository.findByUser(user).orElseGet(() -> UserTradingSettings.builder().user(user)
                .riskCursor(UserTradingSettingsService.DEFAULT_RISK_CURSOR).build());
        NotificationSettingsService.Settings s = settings.get(user);
        ZoneId zone = ZoneId.of(s.timeZone());
        if (!isDue(s.recapMinute(), row.getLastRecapAt(), now, zone)) {
            return null;
        }
        Instant from = row.getLastRecapAt() != null ? row.getLastRecapAt() : now.minus(Duration.ofDays(1));
        row.setLastRecapAt(now);
        settingsRepository.save(row);
        closePrevious(user, now);
        Map<NotificationCatalog, Set<PreferenceChannel>> matrix = preferences.matrix(user);
        if (matrix.get(NotificationCatalog.DAILY_RECAP).isEmpty()) {
            return false;
        }
        Map<String, Integer> orders = matrix.get(NotificationCatalog.ORDERS_EXECUTED).contains(PreferenceChannel.RECAP)
                ? executedOrders(user, from, now) : Map.of();
        Optional<String> message = message(now.atZone(zone).toLocalDate(), orders, eventTypes(user, from, now, matrix));
        if (message.isEmpty()) {
            return false;
        }
        notificationService.publish(user, new NotificationEvent(NotificationFlow.USER, NotificationType.DAILY_RECAP, NotificationSeverity.INFO,
                NotificationType.DAILY_RECAP + ":" + now.atZone(zone).toLocalDate(), message.get(), null));
        return true;
    }

    /** Dû : l'heure du jour (fuseau du user) est passée et aucun récap n'a encore été traité ce jour-là. */
    static boolean isDue(int recapMinute, Instant lastRecapAt, Instant now, ZoneId zone) {
        LocalDate today = now.atZone(zone).toLocalDate();
        boolean reached = !now.isBefore(LocalTimes.at(today, recapMinute, zone, null));
        boolean doneToday = lastRecapAt != null && !lastRecapAt.atZone(zone).toLocalDate().isBefore(today);
        return reached && !doneToday;
    }

    /** Message du récap : vide s'il n'y a ni ordre exécuté ni événement. Comptes et actifs seulement (aucun montant). */
    static Optional<String> message(LocalDate day, Map<String, Integer> orders, Map<NotificationType, Integer> events) {
        if (orders.isEmpty() && events.isEmpty()) {
            return Optional.empty();
        }
        StringBuilder text = new StringBuilder("Récap du ").append(day.format(DAY)).append(" : ");
        if (!orders.isEmpty()) {
            text.append("ordres exécutés : ");
            appendCounts(text, orders);
        }
        if (!events.isEmpty()) {
            if (!orders.isEmpty()) {
                text.append(" ; ");
            }
            text.append("événements : ");
            Map<String, Integer> labelled = new TreeMap<>();
            events.forEach((type, n) -> labelled.merge(NotificationTexts.label(type), n, Integer::sum));
            appendCounts(text, labelled);
        }
        text.append('.');
        return Optional.of(text.length() <= MESSAGE_MAX ? text.toString() : text.substring(0, MESSAGE_MAX - 1) + "…");
    }

    private static void appendCounts(StringBuilder text, Map<String, Integer> counts) {
        boolean first = true;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            text.append(first ? "" : ", ").append(e.getKey()).append(" ×").append(e.getValue());
            first = false;
        }
    }

    /** Ordres réels exécutés dans la fenêtre, par « actif achat / vente ». */
    private Map<String, Integer> executedOrders(User user, Instant from, Instant to) {
        Map<String, Integer> out = new TreeMap<>();
        for (RainbowLiveOrderStep step : steps.findSentBetween(user, from, to, EnumSet.of(StepStatus.FILLED, StepStatus.PARTIAL))) {
            out.merge(step.getAssetSymbol() + " " + (step.getSide() == StepSide.SELL ? "vente" : "achat"), 1, Integer::sum);
        }
        return out;
    }

    /** Notifications du flux user créées dans la fenêtre (récap exclu) et voulues au récap, par type. */
    private Map<NotificationType, Integer> eventTypes(User user, Instant from, Instant to,
                                                      Map<NotificationCatalog, Set<PreferenceChannel>> matrix) {
        Map<NotificationType, Integer> out = new java.util.EnumMap<>(NotificationType.class);
        List<Notification> found = notifications.findByUserAndFlowAndTypeNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(user, NotificationFlow.USER,
                NotificationType.DAILY_RECAP, from, to);
        for (Notification n : found) {
            if (matrix.get(NotificationCatalog.of(n.getType(), n.getSeverity())).contains(PreferenceChannel.RECAP)) {
                out.merge(n.getType(), 1, Integer::sum);
            }
        }
        return out;
    }

    /** Clôt le récap précédent du user : il est remplacé (ou n'a plus lieu d'être), sans être touché par l'alignement du flux user. */
    private void closePrevious(User user, Instant now) {
        for (Notification open : notifications.findByUserAndFlowAndClearedAtIsNull(user, NotificationFlow.USER)) {
            if (open.getType() == NotificationType.DAILY_RECAP) {
                open.setClearedAt(now);
                notifications.save(open);
            }
        }
    }
}
