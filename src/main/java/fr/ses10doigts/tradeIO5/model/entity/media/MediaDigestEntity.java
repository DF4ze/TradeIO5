package fr.ses10doigts.tradeIO5.model.entity.media;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Résumé global daté ; les anciens sont conservés (matière du suivi historique). */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "media_digests")
public class MediaDigestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant createdAt;

    /** Nombre de vidéos à avis résumées. */
    @Column(nullable = false)
    private int videos;

    /** JSON de {@code GlobalSummary}. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;
}
