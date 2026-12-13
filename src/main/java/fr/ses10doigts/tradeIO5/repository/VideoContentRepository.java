package fr.ses10doigts.tradeIO5.repository;

import fr.ses10doigts.tradeIO5.model.entity.media.ContentSourceEntity;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.media.VideoContentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface VideoContentRepository extends JpaRepository<VideoContentEntity, Long> {

    /** Idempotence du job d'ingestion (Lot 1b) : ne jamais retraiter une vidéo déjà connue. */
    boolean existsBySourceAndVideoId(ContentSourceEntity source, String videoId);

    /** Vidéos récentes d'un statut (reprise des erreurs). */
    List<VideoContentEntity> findByStatusAndPublishedAtAfter(VideoContentStatus status, Instant cutoff);

    /** Toutes les vidéos de la fenêtre, quel que soit leur statut (page Macro). */
    @EntityGraph(attributePaths = "source")
    List<VideoContentEntity> findByPublishedAtAfterOrderByPublishedAtDesc(Instant cutoff);

    /** Ligne légère pour le suivi historique (sans transcript). */
    interface DigestRow {
        Instant getPublishedAt();

        String getChannel();

        String getDigest();
    }

    @Query("select v.publishedAt as publishedAt, s.displayName as channel, v.digest as digest from VideoContentEntity v "
            + "join v.source s where v.digest is not null and v.publishedAt > :cutoff")
    List<DigestRow> findDigestRows(@Param("cutoff") Instant cutoff);

    /** Résumés JSON seuls (sans les transcripts). */
    @Query("select v.digest from VideoContentEntity v where v.digest is not null")
    List<String> findDigests();

    /** Résumés écrits avant les sujets : pas de tableau {@code topics}. */
    @Query("select v from VideoContentEntity v where v.digest is not null and v.digest not like '%\"topics\":[%'")
    List<VideoContentEntity> findWithUntaggedDigest();
}
