package fr.ses10doigts.tradeIO5.model.entity.market;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Version vulgarisée de la lecture du marché ; la plus récente est servie. */
@Entity
@Table(name = "market_brief")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketBriefEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false, length = 64)
    private String factsHash;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;
}
