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
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.telegram.TelegramBotsGateway;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Bots Telegram (SYSTEM et USER) déclarés mais en panne : token rejeté par Telegram (CRIT) ou long polling arrêté (CRIT). Telegram injoignable =
 * inconnu (pas d'alarme sur une coupure réseau, couverte par INTERNET_ACCESS). Aucun bot configuré = aucun résultat : canal désactivé proprement.
 * Le lien du bot SYSTEM étant la voie d'alerte des admins, sa panne se lit aussi dans la page Diagnostic.
 */
@Component
public class TelegramBotCheck implements DoctorCheck {

    private final TelegramBotsGateway bots;
    private final DomainClock clock;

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
        Optional<TelegramBotStatus> status = bots.pollingStatus(role);
        if (status.isPresent() && status.get().isPollingDown()) {
            String cause = status.get().lastError() == null ? "cause inconnue" : status.get().lastError();
            return CheckResult.crit(subject, "Long polling arrêté : " + cause);
        }
        try {
            return CheckResult.ok(subject, "Bot @" + bots.info(role, clock.now()).username() + " opérationnel");
        } catch (TelegramSendException e) {
            if (e.getReason() == TelegramSendErrorReason.UNAUTHORIZED) {
                return CheckResult.crit(subject, "Token rejeté par Telegram (révoqué ou erroné)");
            }
            return CheckResult.unknown(subject, "Telegram injoignable : " + e.getReason());
        } catch (RuntimeException e) {
            return CheckResult.unknown(subject, "Sonde impossible : " + e.getMessage());
        }
    }
}
