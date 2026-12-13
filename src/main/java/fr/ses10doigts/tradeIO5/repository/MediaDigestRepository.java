package fr.ses10doigts.tradeIO5.repository;

import fr.ses10doigts.tradeIO5.model.entity.media.MediaDigestEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MediaDigestRepository extends JpaRepository<MediaDigestEntity, Long> {

    Optional<MediaDigestEntity> findFirstByOrderByCreatedAtDesc();

    List<MediaDigestEntity> findByCreatedAtAfterOrderByCreatedAtDesc(Instant cutoff);
}
