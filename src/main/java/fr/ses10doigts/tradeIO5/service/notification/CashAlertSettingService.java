package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.admin.AdminAction;
import fr.ses10doigts.tradeIO5.model.entity.admin.AdminActionOutcome;
import fr.ses10doigts.tradeIO5.model.entity.notification.CashAlertSetting;
import fr.ses10doigts.tradeIO5.repository.notification.CashAlertSettingRepository;
import fr.ses10doigts.tradeIO5.service.admin.AdminActionLogService;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Paliers de l'alerte cash bas : ligne absente = défauts ({@link NotificationDefaults}) ; écriture tracée au journal admin. */
@Service
@RequiredArgsConstructor
public class CashAlertSettingService {

    public static final String TARGET = "cash-alert-tiers";

    public record Tiers(int earlyDays, int midDays, int urgentDays) {
        /** Paliers du plus large au plus urgent. */
        public List<Integer> days() {
            return List.of(earlyDays, midDays, urgentDays);
        }
    }

    private final CashAlertSettingRepository repository;
    private final AdminActionLogService journal;
    private final DomainClock clock;

    public Tiers tiers() {
        return repository.findById(CashAlertSetting.SINGLETON_ID)
                .map(s -> new Tiers(s.getEarlyDays(), s.getMidDays(), s.getUrgentDays()))
                .orElseGet(() -> new Tiers(NotificationDefaults.CASH_ALERT_EARLY_DAYS, NotificationDefaults.CASH_ALERT_MID_DAYS,
                        NotificationDefaults.CASH_ALERT_URGENT_DAYS));
    }

    public Tiers update(Tiers in, String actor) {
        Tiers before = tiers();
        if (in.urgentDays() < 1 || in.midDays() <= in.urgentDays() || in.earlyDays() <= in.midDays()
                || in.earlyDays() > NotificationDefaults.CASH_ALERT_DAYS_MAX) {
            journal.record(actor, AdminAction.LIMITS, TARGET, AdminActionLogService.payload("error", "IllegalArgumentException"),
                    AdminActionOutcome.REFUSED);
            throw new IllegalArgumentException("paliers : strictement décroissants, de 1 à " + NotificationDefaults.CASH_ALERT_DAYS_MAX + " jours");
        }
        repository.save(new CashAlertSetting(CashAlertSetting.SINGLETON_ID, in.earlyDays(), in.midDays(), in.urgentDays(), actor, clock.now()));
        journal.record(actor, AdminAction.LIMITS, TARGET, AdminActionLogService.payload("before", before.days(), "after", in.days()),
                AdminActionOutcome.OK);
        return in;
    }
}
