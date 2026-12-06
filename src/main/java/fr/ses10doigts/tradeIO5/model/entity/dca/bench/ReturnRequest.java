package fr.ses10doigts.tradeIO5.model.entity.dca.bench;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Demande de retour dans la bande d'exposition d'un wallet (une seule {@code ACTIVE} par utilisateur et wallet). Jamais supprimée :
 * {@code DONE} / {@code CANCELLED} restent en base. La bande demandée est figée à la création ; les jambes (prix de départ, prix
 * limite, quantités de départ et d'arrivée par actif, JSON) sont figées au premier jour calculé.
 */
@Entity
@Table(name = "return_request", indexes = @Index(name = "ix_return_request_wallet", columnList = "user_id,wallet_id,status"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnRequest {

    public static final int LEGS_MAX = 4000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "wallet_id", nullable = false)
    private Long walletId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private ReturnDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReturnMode mode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReturnStatus status;

    @Column(name = "band_min", nullable = false)
    private double bandMin;

    @Column(name = "band_max", nullable = false)
    private double bandMax;

    /** Mouvement limite en % (mode {@code LIMIT_PRICE}), appliqué à chaque actif. */
    @Column(name = "limit_pct")
    private Double limitPct;

    @Column(name = "start_day", nullable = false)
    private LocalDate startDay;

    @Column(name = "legs_json", length = LEGS_MAX)
    private String legsJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "end_reason", length = 64)
    private String endReason;
}
