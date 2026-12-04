package fr.ses10doigts.tradeIO5.repository.user;

import fr.ses10doigts.tradeIO5.model.entity.user.EmailVerificationToken;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, Long> {

    Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

    /** Émissions récentes d'un user, la plus récente d'abord (limitation de débit). */
    List<EmailVerificationToken> findByUserAndCreatedAtAfterOrderByCreatedAtDesc(User user, Instant after);

    @Modifying
    @Query("update EmailVerificationToken t set t.revokedAt = :now where t.user = :user and t.usedAt is null and t.revokedAt is null")
    int revokeActive(@Param("user") User user, @Param("now") Instant now);

    /** Révoque les jetons actifs émis avant {@code id}. */
    @Modifying
    @Query("update EmailVerificationToken t set t.revokedAt = :now where t.user = :user and t.id < :id and t.usedAt is null and t.revokedAt is null")
    int revokeActiveBefore(@Param("user") User user, @Param("id") Long id, @Param("now") Instant now);

    /** Consommation atomique : 1 si ce jeton était encore utilisable, 0 sinon. */
    @Modifying
    @Query("update EmailVerificationToken t set t.usedAt = :now where t.id = :id and t.usedAt is null and t.revokedAt is null and t.expiresAt > :now")
    int markUsed(@Param("id") Long id, @Param("now") Instant now);

    @Modifying
    @Query("delete from EmailVerificationToken t where t.createdAt < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff);
}
