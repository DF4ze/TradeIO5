package fr.ses10doigts.tradeIO5.service.user.password;

import fr.ses10doigts.tradeIO5.repository.user.PasswordResetTokenRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Écriture du mot de passe : hachage, date de changement (invalide les sessions antérieures) et révocation des liens de réinitialisation. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordService {

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final DomainClock clock;

    /** Changement par l'utilisateur connecté. @throws IllegalArgumentException avec un message affichable */
    @Transactional
    public User change(Long userId, String current, String password, String confirmation) {
        User user = users.findById(userId).orElseThrow();
        if (current == null || !encoder.matches(current, user.getPassword())) {
            throw new IllegalArgumentException("Mot de passe actuel incorrect");
        }
        PasswordPolicy.require(password, confirmation);
        if (current.equals(password)) {
            throw new IllegalArgumentException("Le nouveau mot de passe est identique à l'actuel");
        }
        apply(user, password);
        return user;
    }

    /** Pose un mot de passe déjà validé. */
    @Transactional
    public void apply(User user, String password) {
        Instant now = clock.now();
        user.setPassword(encoder.encode(password));
        // à la seconde : précision de la date d'émission d'un JWT
        user.setPasswordChangedAt(now.truncatedTo(ChronoUnit.SECONDS));
        users.save(user);
        tokens.revokeActive(user, now);
        log.info("Mot de passe modifié pour l'utilisateur {}", user.getId());
    }
}
