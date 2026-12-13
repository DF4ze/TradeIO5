package fr.ses10doigts.tradeIO5.model.entity.market;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

/** Rapport journalier de marché (un par jour). */
@Entity
@Table(name = "market_report", uniqueConstraints = @UniqueConstraint(name = "uk_market_report_day", columnNames = "recorded_day"))
@Getter
@Setter
@NoArgsConstructor
public class MarketReportEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recorded_day", nullable = false)
    private LocalDate day;

    @Column(nullable = false)
    private Instant createdAt;

    /** Note des règles (-1 à 1), nulle sans aucune donnée. */
    private Double score;

    /** Jauges continues (-1 à 1) du jour. */
    private Double macroScore;
    private Double cryptoScore;

    @Column(nullable = false, length = 10)
    private String sentiment;

    /** Faits calculés, en texte. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String facts;

    /** JSON rédigé par le LLM, nul s'il était indisponible. */
    @Column(columnDefinition = "TEXT")
    private String content;

    public MarketReportEntity(LocalDate day) {
        this.day = day;
    }
}
