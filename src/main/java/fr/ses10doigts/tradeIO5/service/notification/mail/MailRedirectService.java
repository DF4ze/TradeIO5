package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.MailRedirectSetting;
import fr.ses10doigts.tradeIO5.repository.notification.MailRedirectSettingRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Redirection des e-mails vers la boîte de test ({@code tradeio.mail.redirect-to}), activable / désactivable par la case à cocher Admin.
 * Jamais réglée : active dès que la propriété est renseignée. Propriété absente : jamais de redirection.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MailRedirectService {

    /** {@code address} : boîte configurée (nulle si aucune) ; {@code enabled} : état de la case ; {@code active} : redirection effective. */
    public record State(String address, boolean enabled, boolean active) {
    }

    private final MailGateway gateway;
    private final MailRedirectSettingRepository repository;
    private final DomainClock clock;

    public State state() {
        Optional<String> address = gateway.redirectTo();
        boolean enabled = repository.findById(MailRedirectSetting.SINGLETON_ID).map(MailRedirectSetting::isEnabled).orElse(true);
        return new State(address.orElse(null), enabled, enabled && address.isPresent());
    }

    /** Boîte vers laquelle réécrire les destinataires, si la redirection est effective. */
    public Optional<String> activeAddress() {
        State s = state();
        return s.active() ? Optional.of(s.address()) : Optional.empty();
    }

    public State setEnabled(String actor, boolean enabled) {
        repository.save(new MailRedirectSetting(MailRedirectSetting.SINGLETON_ID, enabled, actor, clock.now()));
        log.info("Redirection des e-mails {} par {}", enabled ? "activée" : "désactivée", actor);
        return state();
    }
}
