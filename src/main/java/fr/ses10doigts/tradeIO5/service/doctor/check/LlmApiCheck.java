package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.service.connector.LlmAccountClient;
import fr.ses10doigts.tradeIO5.service.connector.LlmCallMonitor;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorDefaults;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * API LLM : {@code llm-calls} = dernier appel réel (clé, crédit, quota, panne), {@code llm-account} = sonde du compte
 * (au plus toutes les {@link DoctorDefaults#LLM_PROBE_INTERVAL_MINUTES} min).
 */
@Component
@RequiredArgsConstructor
public class LlmApiCheck implements DoctorCheck {

    private static final String CALLS = "llm-calls";
    private static final String ACCOUNT = "llm-account";

    private final LlmCallMonitor monitor;
    private final LlmAccountClient account;
    private final DomainClock clock;

    private CheckResult accountResult;
    private Instant probedAt;

    @Override
    public String id() {
        return "LLM_API";
    }

    @Override
    public String label() {
        return "API LLM : clé, crédit et appels";
    }

    @Override
    public DoctorFamily family() {
        return DoctorFamily.INFRA;
    }

    @Override
    public DoctorImpact impact() {
        return DoctorImpact.QUALITY;
    }

    @Override
    public AlarmCategory category() {
        return AlarmCategory.SYSTEM;
    }

    @Override
    public List<CheckResult> run() {
        Instant now = clock.now();
        if (probedAt == null || !now.isBefore(probedAt.plus(Duration.ofMinutes(DoctorDefaults.LLM_PROBE_INTERVAL_MINUTES)))) {
            accountResult = probe();
            probedAt = now;
        }
        return List.of(calls(), accountResult);
    }

    private CheckResult calls() {
        if (!monitor.hasCalled()) {
            return CheckResult.unknown(CALLS, "Aucun appel LLM depuis le démarrage");
        }
        return monitor.lastFailure().map(failure -> {
            Integer status = failure.status();
            String message = "Dernier appel LLM en échec" + (status == null ? "" : " (HTTP " + status + ")") + " : " + failure.message();
            boolean blocking = status != null && (status == 401 || status == 402 || status == 403 || status == 429);
            return blocking ? CheckResult.crit(CALLS, message) : CheckResult.warn(CALLS, message);
        }).orElseGet(() -> CheckResult.ok(CALLS, "Dernier appel LLM réussi"));
    }

    private CheckResult probe() {
        try {
            return account.remainingUsd().map(this::balance)
                    .orElseGet(() -> CheckResult.ok(ACCOUNT, "Clé acceptée (solde non communiqué)"));
        } catch (HttpClientErrorException.Unauthorized e) {
            return CheckResult.crit(ACCOUNT, "Clé LLM refusée (tradeio.llm.apiKey)");
        } catch (RestClientException e) {
            return accountResult != null ? accountResult : CheckResult.unknown(ACCOUNT, "Compte LLM injoignable : " + e.getMessage());
        }
    }

    private CheckResult balance(BigDecimal usd) {
        String message = "Crédit LLM restant : " + usd.setScale(2, RoundingMode.DOWN) + " $";
        if (usd.signum() <= 0) {
            return CheckResult.crit(ACCOUNT, message);
        }
        return usd.compareTo(DoctorDefaults.LLM_CREDIT_WARN_USD) < 0 ? CheckResult.warn(ACCOUNT, message) : CheckResult.ok(ACCOUNT, message);
    }
}
