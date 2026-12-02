package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailTransportException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Relais SMTP déclaré mais en panne : identifiants refusés (CRIT, ex. mot de passe d'application Gmail révoqué). Relais injoignable = inconnu (pas
 * d'alarme sur une coupure réseau, couverte par INTERNET_ACCESS). Aucun relais configuré = aucun résultat : canal désactivé proprement. Verdict mis en
 * cache {@value #TTL_MINUTES} min pour ne pas ouvrir une connexion SMTP à chaque passe.
 */
@Component
public class MailSmtpCheck implements DoctorCheck {

    static final long TTL_MINUTES = 10;

    private final MailGateway gateway;
    private final DomainClock clock;
    private Instant cachedAt;
    private CheckResult cached;

    public MailSmtpCheck(MailGateway gateway, DomainClock clock) {
        this.gateway = gateway;
        this.clock = clock;
    }

    @Override
    public String id() {
        return "MAIL_SMTP";
    }

    @Override
    public String label() {
        return "Envoi d'e-mails (identifiants SMTP refusés)";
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
    public synchronized List<CheckResult> run() {
        if (!gateway.available()) {
            return List.of();
        }
        Instant now = clock.now();
        if (cached == null || cachedAt == null || now.isAfter(cachedAt.plus(Duration.ofMinutes(TTL_MINUTES)))) {
            cached = probe();
            cachedAt = now;
        }
        return List.of(cached);
    }

    private CheckResult probe() {
        String subject = "relais SMTP";
        try {
            gateway.testConnection();
            return CheckResult.ok(subject, "Connexion et authentification SMTP opérationnelles");
        } catch (MailTransportException e) {
            return switch (e.getReason()) {
                case AUTH -> CheckResult.crit(subject, "Identifiants SMTP refusés (mot de passe d'application révoqué ou erroné)");
                default -> CheckResult.unknown(subject, "Relais SMTP injoignable : " + e.getReason());
            };
        } catch (RuntimeException e) {
            return CheckResult.unknown(subject, "Sonde impossible : " + e.getMessage());
        }
    }
}
