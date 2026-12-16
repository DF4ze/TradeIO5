package fr.ses10doigts.tradeIO5.repository;

import fr.ses10doigts.tradeIO5.model.entity.user.McpToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface McpTokenRepository extends JpaRepository<McpToken, Long> {

    @Query("select t from McpToken t join fetch t.user where t.tokenHash = :hash and t.revokedAt is null")
    Optional<McpToken> findActiveByHash(@Param("hash") String hash);

    List<McpToken> findByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(Long userId);

    Optional<McpToken> findByIdAndUserIdAndRevokedAtIsNull(Long id, Long userId);

    long countByUserIdAndRevokedAtIsNull(Long userId);

    /** Écrit « dernier usage » seulement s'il date d'avant {@code staleBefore}. */
    @Transactional
    @Modifying
    @Query("update McpToken t set t.lastUsedAt = :now where t.id = :id and (t.lastUsedAt is null or t.lastUsedAt < :staleBefore)")
    int touch(@Param("id") Long id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);
}
