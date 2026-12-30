package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.dto.portfolio.AutonomyDto;
import fr.ses10doigts.tradeIO5.model.entity.currency.Wallet;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BindingExecutionMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.portfolio.PortfolioSnapshot;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PortfolioStatus;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.portfolio.PortfolioSnapshotRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.portfolio.PortfolioQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Alerte « cash bas » : une notification par user regroupant ses wallets dont l'autonomie est sous un palier ({@link CashAlertSettingService}).
 * Évaluée une fois par jour après la passe Rainbow, sur les instantanés de portefeuille du jour (aucun appel exchange). Rappel tous les
 * {@link NotificationDefaults#CASH_ALERT_REMINDER_DAYS} jours, immédiat si un wallet franchit un palier plus urgent ; un wallet illisible
 * n'ouvre ni ne clôt rien.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CashAlertService {

    private static final String PREFIX = NotificationType.CASH_LOW + ":";

    private final UserRepository users;
    private final RainbowLiveBindingRepository bindings;
    private final PortfolioSnapshotRepository snapshots;
    private final PortfolioQueryService portfolio;
    private final CashAlertSettingService settings;
    private final NotificationService notifications;
    private final DomainClock clock;
    private final TransactionTemplate transaction;

    private record Low(Wallet wallet, double cash, double days, double dailySpend, int tier) {
    }

    /** Évalue tous les users actifs pour le jour de passe ; l'échec d'un user n'arrête pas les autres. */
    public void evaluateAll(LocalDate day) {
        for (User user : users.findByEnabledTrueAndArchivedAtIsNull()) {
            try {
                transaction.executeWithoutResult(status -> evaluate(user, day));
            } catch (RuntimeException e) {
                log.warn("Cash bas : évaluation impossible pour {} : {}", user.getUsername(), e.toString());
            }
        }
    }

    void evaluate(User user, LocalDate day) {
        List<Notification> open = notifications.openOf(user, NotificationType.CASH_LOW);
        Notification current = open.isEmpty() ? null : open.getLast();
        Map<Long, Integer> previous = current == null ? Map.of() : walletTiers(current.getDedupKey());
        List<Integer> tiers = settings.tiers().days();

        Map<Long, Wallet> linked = new LinkedHashMap<>();
        bindings.findByUserOrderByPriorityAscAssetSymbolAsc(user).stream()
                .filter(b -> b.executionMode() != BindingExecutionMode.DISABLED)
                .map(RainbowLiveBinding::getWallet).forEach(w -> linked.put(w.getId(), w));
        Map<Long, PortfolioSnapshot> read = snapshots.latestByUser(user.getId()).stream()
                .filter(s -> s.getDay().equals(day) && s.getStatus() == PortfolioStatus.OK && s.getCashUsd() != null)
                .collect(Collectors.toMap(s -> s.getWallet().getId(), s -> s));

        List<Low> low = new ArrayList<>();
        Map<Long, Integer> kept = new TreeMap<>();
        boolean escalated = false;
        for (Wallet wallet : linked.values()) {
            Integer before = previous.get(wallet.getId());
            PortfolioSnapshot snapshot = read.get(wallet.getId());
            if (snapshot == null) {
                if (before != null) {
                    kept.put(wallet.getId(), before);
                }
                continue;
            }
            AutonomyDto autonomy = portfolio.autonomy(user, snapshot.getCashUsd(), wallet.getId());
            if (autonomy.days() == null) {
                continue;
            }
            Integer tier = tier(tiers, autonomy.days(), before);
            if (tier == null) {
                continue;
            }
            low.add(new Low(wallet, autonomy.cash(), autonomy.days(), autonomy.dailySpend(), tier));
            kept.put(wallet.getId(), tier);
            escalated |= before == null || tier < before;
        }
        Set<Long> ids = kept.keySet();

        if (ids.isEmpty()) {
            open.forEach(notifications::clear);
            return;
        }
        if (low.isEmpty()) {
            return;
        }
        String key = PREFIX + kept.entrySet().stream().map(e -> e.getKey() + "@" + e.getValue()).collect(Collectors.joining(","));
        List<String> others = linked.values().stream().filter(w -> !ids.contains(w.getId()) && read.containsKey(w.getId()))
                .filter(w -> read.get(w.getId()).getCashUsd() >= 1)
                .map(w -> w.getName() + " " + Math.round(read.get(w.getId()).getCashUsd()) + " USDC").toList();
        String message = message(low, others);
        if (current != null && !escalated && !reminderDue(current)) {
            if (!key.equals(current.getDedupKey())) {
                notifications.amend(current, key, message);
            }
            return;
        }
        open.forEach(notifications::clear);
        notifications.publish(user, new fr.ses10doigts.tradeIO5.service.notification.NotificationEvent(NotificationFlow.USER,
                NotificationType.CASH_LOW, NotificationSeverity.WARNING, key, message, null, provider(low)));
    }

    private boolean reminderDue(Notification current) {
        return ChronoUnit.DAYS.between(LocalDate.ofInstant(current.getCreatedAt(), ZoneOffset.UTC),
                LocalDate.ofInstant(clock.now(), ZoneOffset.UTC)) >= NotificationDefaults.CASH_ALERT_REMINDER_DAYS;
    }

    /** Palier le plus urgent franchi ; un palier déjà signalé n'est quitté qu'à palier + marge. Nul = autonomie suffisante. */
    private static Integer tier(List<Integer> tiers, double days, Integer before) {
        Integer reached = null;
        for (int tier : tiers) {
            if (days < tier) {
                reached = tier;
            }
        }
        boolean held = before != null && days < before + NotificationDefaults.CASH_ALERT_MARGIN_DAYS;
        return held && (reached == null || reached > before) ? before : reached;
    }

    /** {@code CASH_LOW:<wallet>@<palier>,…} */
    private static Map<Long, Integer> walletTiers(String dedupKey) {
        return Arrays.stream(dedupKey.substring(PREFIX.length()).split(",")).map(part -> part.split("@"))
                .collect(Collectors.toMap(part -> Long.valueOf(part[0]), part -> part.length > 1 ? Integer.parseInt(part[1]) : NotificationDefaults.CASH_ALERT_URGENT_DAYS));
    }

    private static String provider(List<Low> low) {
        Wallet first = low.getFirst().wallet();
        return low.size() > 1 || first.getWebProviderCode() == null ? null : first.getWebProviderCode().name();
    }

    /** 1re ligne sans montant (seule à sortir de l'app, cf. {@code NotificationTexts.body}), puis le détail par wallet et le cash ailleurs. */
    private static String message(List<Low> low, List<String> others) {
        int tier = low.stream().mapToInt(Low::tier).min().orElseThrow();
        StringBuilder out = new StringBuilder("Cash bas (autonomie sous ").append(tier).append(" j) : ")
                .append(low.stream().map(l -> l.wallet().getName() + " " + (long) l.days() + " j").collect(Collectors.joining(", ")));
        low.forEach(l -> out.append('\n').append(l.wallet().getName()).append(" : ").append(Math.round(l.cash())).append(" USDC, ")
                .append((long) l.days()).append(" j restants, dépense moyenne ").append(Math.round(l.dailySpend())).append(" USDC/j"));
        if (!others.isEmpty()) {
            out.append("\nCash disponible ailleurs (virement manuel) : ").append(String.join(", ", others));
        }
        return out.toString();
    }
}
