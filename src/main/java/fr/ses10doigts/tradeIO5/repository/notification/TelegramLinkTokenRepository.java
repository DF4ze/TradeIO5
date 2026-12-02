package fr.ses10doigts.tradeIO5.repository.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramBotRole;
import fr.ses10doigts.tradeIO5.model.entity.notification.TelegramLinkToken;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface TelegramLinkTokenRepository extends JpaRepository<TelegramLinkToken, Long> {

    Optional<TelegramLinkToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("delete from TelegramLinkToken t where t.user = :user and t.bot = :bot")
    int deleteByUserAndBot(@Param("user") User user, @Param("bot") TelegramBotRole bot);

    /** Purge : jetons expirés ou utilisés. */
    @Modifying
    @Query("delete from TelegramLinkToken t where t.expiresAt < :now or t.usedAt is not null")
    int purge(@Param("now") Instant now);
}
