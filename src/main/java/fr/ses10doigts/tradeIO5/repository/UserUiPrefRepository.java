package fr.ses10doigts.tradeIO5.repository;

import fr.ses10doigts.tradeIO5.model.entity.user.UserUiPref;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserUiPrefRepository extends JpaRepository<UserUiPref, Long> {

    Optional<UserUiPref> findByUserAndPrefKey(User user, String prefKey);

    long deleteByUserAndPrefKey(User user, String prefKey);
}
