package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailGateway;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailRedirectService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Redirection des e-mails active : plus aucun utilisateur ne reçoit les siens (WARN). Aucun relais ou aucune boîte configurée : aucun résultat. */
@Component
@RequiredArgsConstructor
public class MailRedirectCheck implements DoctorCheck {

    private final MailGateway gateway;
    private final MailRedirectService redirect;

    @Override
    public String id() {
        return "MAIL_REDIRECT";
    }

    @Override
    public String label() {
        return "Redirection des e-mails active";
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
        MailRedirectService.State state = redirect.state();
        if (!gateway.available() || state.address() == null) {
            return List.of();
        }
        String subject = "redirection des e-mails";
        return List.of(state.active()
                ? CheckResult.warn(subject, "Tous les e-mails (liens de vérification compris) partent vers la boîte de test ; à décocher dans Administration > Utilisateurs")
                : CheckResult.ok(subject, "E-mails envoyés à leurs destinataires"));
    }
}
