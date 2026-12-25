package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.telegrambots.exception.TelegramSendErrorReason;
import fr.ses10doigts.telegrambots.exception.TelegramSendException;
import fr.ses10doigts.telegrambots.model.TelegramBotStatus;
import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramBotsGateway;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Bots Telegram (SYSTEM et USER) déclarés mais en panne : token rejeté par Telegram (CRIT) ou long polling arrêté depuis
 * plus de {@link DoctorDefaults#TELEGRAM_POLLING_DOWN_GRACE} (WARN ; la réception ne sert qu'à lier / délier un chat). Telegram injoignable =
 * inconnu (pas d'alarme sur une coupure réseau, couverte par INTERNET_ACCESS). Aucun bot configuré = aucun résultat : canal désactivé proprement.
 * Le lien du bot SYSTEM étant la voie d'alerte des admins, sa panne se lit aussi dans la page Diagnostic.
 */
@Component
public class TelegramBotCheck implements DoctorCheck {

    private final TelegramBotsGateway bots;
    private final DomainClock clock;
    /** Début de l'arrêt du polling constaté, par bot (mémoire : repart de zéro au redémarrage). */
    private final Map<TelegramBotRole, Instant> pollingDownSince = new EnumMap<>(TelegramBotRole.class);

    public TelegramBotCheck(TelegramBotsGateway bots, DomainClock clock) {
        this.bots = bots;
        this.clock = clock;
    }

    @Override
    public String id() {
        return "TELEGRAM_BOT";
    }

    @Override
    public String label() {
        return "Bots Telegram (token rejeté, polling arrêté)";
    }

    @Override
    public DoctorFamily family() {
        return DoctorFamily.INFRA;
    }

    @Override
    public DoctorImpact impact() {
        return DoctorImpact.INFO;
    }

    @Override
    public AlarmCategory category() {
        return AlarmCategory.SYSTEM;
    }

    @Override
    public List<CheckResult> run() {
        List<CheckResult> results = new ArrayList<>();
        for (TelegramBotRole role : TelegramBotRole.values()) {
            if (bots.available(role)) {
                results.add(check(role));
            }
        }
        return results;
    }

    private CheckResult check(TelegramBotRole role) {
        String subject = "bot " + role;
        Instant now = clock.now();
        String username = null;
        String probeFailure = null;
        try {
            username = bots.info(role, now).username();
        } catch (TelegramSendException e) {
            if (e.getReason() == TelegramSendErrorReason.UNAUTHORIZED) {
                return CheckResult.crit(subject, "Token rejeté par Telegram (révoqué ou erroné)");
            }
            probeFailure = "Telegram injoignable : " + e.getReason();
        } catch (RuntimeException e) {
            probeFailure = "Sonde impossible : " + e.getMessage();
        }
        Optional<TelegramBotStatus> status = bots.pollingStatus(role);
        if (status.isPresent() && status.get().isPollingDown()) {
            Instant since = pollingDownSince.computeIfAbsent(role, r -> now);
            String cause = status.get().lastError() == null ? "cause inconnue" : status.get().lastError();
            String message = "Long polling arrêté depuis " + since + " : " + cause;
            return now.isBefore(since.plus(DoctorDefaults.TELEGRAM_POLLING_DOWN_GRACE))
                    ? CheckResult.unknown(subject, message) : CheckResult.warn(subject, message);
        }
        pollingDownSince.remove(role);
        return probeFailure == null ? CheckResult.ok(subject, "Bot @" + username + " opérationnel")
                : CheckResult.unknown(subject, probeFailure);
    }
}
