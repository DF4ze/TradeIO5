package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.execution.PlanStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderPlanAsset;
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
import fr.ses10doigts.tradeIO5.repository.WalletRepository;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanAssetRepository;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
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
    private final RainbowLiveOrderPlanAssetRepository planAssets;
    private final WalletRepository wallets;
    private final NotificationRepository notifications;
    private final NotificationService notificationService;
    private final NotificationPreferenceService preferences;
    private final DomainClock clock;
    private final TransactionTemplate tx;

    public DailyRecapService(UserRepository users, UserTradingSettingsRepository settingsRepository, NotificationSettingsService settings,
                             RainbowLiveOrderStepRepository steps, RainbowLiveOrderPlanAssetRepository planAssets, WalletRepository wallets,
                             NotificationRepository notifications, NotificationService notificationService,
                             NotificationPreferenceService preferences, DomainClock clock, PlatformTransactionManager txManager) {
        this.preferences = preferences;
        this.users = users;
        this.settingsRepository = settingsRepository;
        this.settings = settings;
        this.steps = steps;
        this.planAssets = planAssets;
        this.wallets = wallets;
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
        Map<String, Integer> simulations = matrix.get(NotificationCatalog.ORDERS_EXECUTED).contains(PreferenceChannel.RECAP)
                ? simulatedLines(user, from, now) : Map.of();
        Optional<String> message = message(now.atZone(zone).toLocalDate(), orders, simulations, eventTypes(user, from, now, matrix));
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

    /**
     * Message du récap : vide s'il n'y a rien à dire. Trois blocs séparés : ordres réels exécutés, simulations (jamais mélangées aux ordres réels),
     * événements. Comptes, actifs et providers seulement (aucun montant).
     */
    static Optional<String> message(LocalDate day, Map<String, Integer> orders, Map<String, Integer> simulations, Map<String, Integer> events) {
        if (orders.isEmpty() && simulations.isEmpty() && events.isEmpty()) {
            return Optional.empty();
        }
        List<String> blocks = new java.util.ArrayList<>();
        addBlock(blocks, "ordres exécutés", orders);
        addBlock(blocks, "simulations", simulations);
        addBlock(blocks, "événements", events);
        String text = "Récap du " + day.format(DAY) + " : " + String.join(" ; ", blocks) + ".";
        return Optional.of(text.length() <= MESSAGE_MAX ? text : text.substring(0, MESSAGE_MAX - 1) + "…");
    }

    private static void addBlock(List<String> blocks, String title, Map<String, Integer> counts) {
        if (!counts.isEmpty()) {
            StringBuilder b = new StringBuilder(title).append(" : ");
            appendCounts(b, counts);
            blocks.add(b.toString());
        }
    }

    private static void appendCounts(StringBuilder text, Map<String, Integer> counts) {
        boolean first = true;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            text.append(first ? "" : ", ").append(e.getKey()).append(" ×").append(e.getValue());
            first = false;
        }
    }

    /** Ordres réels exécutés dans la fenêtre, par « actif achat / vente (provider) ». */
    private Map<String, Integer> executedOrders(User user, Instant from, Instant to) {
        Map<String, Integer> out = new TreeMap<>();
        Map<Long, String> providers = new HashMap<>();
        for (RainbowLiveOrderStep step : steps.findSentBetween(user, from, to, EnumSet.of(StepStatus.FILLED, StepStatus.PARTIAL))) {
            out.merge(step.getAssetSymbol() + " " + (step.getSide() == StepSide.SELL ? "vente" : "achat") + providerSuffix(step.getWalletId(), providers),
                    1, Integer::sum);
        }
        return out;
    }

    /** Lignes d'actifs jouées en simulation dans la fenêtre (plans chiffrés, jamais exécutés), par « actif (provider) ». */
    private Map<String, Integer> simulatedLines(User user, Instant from, Instant to) {
        Map<String, Integer> out = new TreeMap<>();
        Map<Long, String> providers = new HashMap<>();
        for (RainbowLiveOrderPlanAsset a : planAssets.simulatedBetween(user, PlanStatus.SUPERSEDED, from, to)) {
            out.merge(a.getAssetSymbol() + providerSuffix(a.getWalletId(), providers), 1, Integer::sum);
        }
        return out;
    }

    /** « (KRAKEN) » du provider du wallet, vide si inconnu. */
    private String providerSuffix(Long walletId, Map<Long, String> cache) {
        if (walletId == null) {
            return "";
        }
        return cache.computeIfAbsent(walletId, id -> wallets.findById(id).map(Wallet::getWebProviderCode)
                .map(code -> " (" + code + ")").orElse(""));
    }

    /** Notifications du flux user créées dans la fenêtre (récap exclu) et voulues au récap, par « libellé (actifs) ». */
    private Map<String, Integer> eventTypes(User user, Instant from, Instant to, Map<NotificationCatalog, Set<PreferenceChannel>> matrix) {
        Map<String, Integer> out = new TreeMap<>();
        Map<String, Set<String>> assets = new HashMap<>();
        List<Notification> found = notifications.findByUserAndFlowAndTypeNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(user, NotificationFlow.USER,
                NotificationType.DAILY_RECAP, from, to);
        for (Notification n : found) {
            if (matrix.get(NotificationCatalog.of(n.getType(), n.getSeverity())).contains(PreferenceChannel.RECAP)) {
                String label = NotificationTexts.label(n.getType());
                out.merge(label, 1, Integer::sum);
                NotificationTexts.subject(n.getAssetSymbol(), n.getProvider()).ifPresent(x -> assets.computeIfAbsent(label, k -> new LinkedHashSet<>()).add(x));
            }
        }
        Map<String, Integer> labelled = new TreeMap<>();
        out.forEach((label, n) -> labelled.put(label + (assets.containsKey(label) ? " (" + String.join(", ", assets.get(label)) + ")" : ""), n));
        return labelled;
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
