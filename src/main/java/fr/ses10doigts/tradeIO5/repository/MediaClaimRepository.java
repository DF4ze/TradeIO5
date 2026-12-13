package fr.ses10doigts.tradeIO5.repository;

import fr.ses10doigts.tradeIO5.model.entity.media.MediaClaimEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import fr.ses10doigts.tradeIO5.model.enumerate.media.ClaimHorizon;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.model.entity.media.VideoContentEntity;
import org.springframework.transaction.annotation.Transactional;

public interface MediaClaimRepository extends JpaRepository<MediaClaimEntity, Long> {

    /**
     * Cutoff = borne large de requête (ex. 400 jours, cf. {@code MediaMarketOpinion}, Lot 3),
     * pas un mécanisme de fraîcheur — la décroissance par âge/horizon se calcule en mémoire côté
     * MediaMarketOpinion, pas en SQL (docs/archive/etudes/etude-veille-media-youtube.md §5).
     */
    List<MediaClaimEntity> findBySymbolAndVideoContent_PublishedAtAfter(String symbol, Instant cutoff);

    /** Avis des vidéos récentes, vidéo et chaîne chargées, vidéo la plus récente d'abord. */
    @Query("select c from MediaClaimEntity c join fetch c.videoContent v join fetch v.source "
            + "where v.publishedAt > :cutoff order by v.publishedAt desc, c.id")
    List<MediaClaimEntity> findRecentWithVideo(@Param("cutoff") Instant cutoff);

    /** Ligne légère pour la frise des avis (sans transcript). */
    interface OpinionRow {
        Instant getPublishedAt();

        String getChannel();

        String getSymbol();

        ClaimHorizon getHorizon();

        SignalType getSentiment();

        double getConfidence();

        double getCredibility();
    }

    @Query("select v.publishedAt as publishedAt, s.displayName as channel, c.symbol as symbol, c.horizon as horizon, "
            + "c.sentiment as sentiment, c.confidence as confidence, s.credibilityWeight as credibility from MediaClaimEntity c join c.videoContent v join v.source s where v.publishedAt > :cutoff")
    List<OpinionRow> findOpinionRows(@Param("cutoff") Instant cutoff);

    /** Remplacement des avis d'une vidéo rejouée. */
    @Transactional
    void deleteByVideoContent(VideoContentEntity videoContent);
}
