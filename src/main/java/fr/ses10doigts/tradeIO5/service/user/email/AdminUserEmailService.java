package fr.ses10doigts.tradeIO5.service.user.email;

import fr.ses10doigts.tradeIO5.model.entity.admin.AdminAction;
import fr.ses10doigts.tradeIO5.model.entity.admin.AdminActionOutcome;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.admin.AdminActionLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Gestion par l'admin de l'adresse d'un utilisateur (y compris la sienne) ; compte technique System exclu. */
@Service
@RequiredArgsConstructor
public class AdminUserEmailService {

    public record Result(Long id, String email, EmailState state, LinkSendStatus sendStatus) {
    }

    private final UserRepository users;
    private final EmailPolicy policy;
    private final EmailVerificationService verification;
    private final AdminActionLogService audit;

    /** Change l'adresse (repasse « non vérifié ») et envoie le lien ; un envoi impossible n'annule pas le changement. */
    public Result change(String actor, Long userId, String rawEmail) {
        User user = require(userId);
        String email;
        try {
            email = policy.require(rawEmail);
        } catch (IllegalArgumentException e) {
            throw refused(actor, user, "CHANGE", HttpStatus.BAD_REQUEST, e.getMessage());
        }
        if (email.equalsIgnoreCase(user.getEmail())) {
            throw refused(actor, user, "CHANGE", HttpStatus.CONFLICT, "Adresse identique à l'actuelle");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw refused(actor, user, "CHANGE", HttpStatus.CONFLICT, "Adresse e-mail déjà utilisée");
        }
        verification.assign(user, email);
        LinkSendStatus status = verification.sendLink(user);
        record(actor, user, AdminActionOutcome.OK, "event", "CHANGE", "link", status.name());
        return new Result(user.getId(), user.getEmail(), EmailState.of(user), status);
    }

    /** Renvoie le lien ; {@code 429} si limité, {@code 409} si rien à vérifier. */
    public Result resend(String actor, Long userId) {
        User user = require(userId);
        if (policy.isBlocked(user.getEmail())) {
            throw refused(actor, user, "RESEND", HttpStatus.CONFLICT, "Saisir d'abord une adresse e-mail réelle");
        }
        if (user.isEmailVerified()) {
            throw refused(actor, user, "RESEND", HttpStatus.CONFLICT, "Adresse déjà vérifiée");
        }
        LinkSendStatus status = verification.sendLink(user);
        if (status == LinkSendStatus.RATE_LIMITED) {
            throw refused(actor, user, "RESEND", HttpStatus.TOO_MANY_REQUESTS, "Trop d'envois : 1 par minute, "
                    + EmailVerificationService.MAX_PER_DAY + " par 24 h");
        }
        record(actor, user, status == LinkSendStatus.SENT ? AdminActionOutcome.OK : AdminActionOutcome.ERROR, "event", "RESEND", "link", status.name());
        return new Result(user.getId(), user.getEmail(), EmailState.of(user), status);
    }

    private User require(Long id) {
        User user = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur inconnu"));
        if (User.SYSTEM_USERNAME.equals(user.getUsername())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Action refusée sur le compte technique System");
        }
        return user;
    }

    private ResponseStatusException refused(String actor, User user, String event, HttpStatus status, String reason) {
        record(actor, user, AdminActionOutcome.REFUSED, "event", event, "reason", reason);
        return new ResponseStatusException(status, reason);
    }

    private void record(String actor, User user, AdminActionOutcome outcome, Object... kv) {
        audit.record(actor, AdminAction.USER_EMAIL, "user:" + user.getUsername(), AdminActionLogService.payload(kv), outcome);
    }
}
