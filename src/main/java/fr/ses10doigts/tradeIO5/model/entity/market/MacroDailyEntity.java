package fr.ses10doigts.tradeIO5.model.entity.market;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

/** Valeur d'une mesure macro un jour donné, relevée par {@code MacroHistorizationJob} (donnée publique partagée). */
@Entity
@Table(name = "macro_daily", uniqueConstraints = @UniqueConstraint(name = "uk_macro_daily", columnNames = {"metric", "recorded_day"}))
@Getter
@Setter
@NoArgsConstructor
public class MacroDailyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nom d'{@code IndicatorType}, ou {@code BTC_PRICE}. */
    @Column(nullable = false, length = 40)
    private String metric;

    @Column(name = "recorded_day", nullable = false)
    private LocalDate day;

    @Column(name = "metric_value", nullable = false)
    private Double value;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    public MacroDailyEntity(String metric, LocalDate day) {
        this.metric = metric;
        this.day = day;
    }
}
