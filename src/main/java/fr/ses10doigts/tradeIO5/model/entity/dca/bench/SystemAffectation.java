package fr.ses10doigts.tradeIO5.model.entity.dca.bench;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Définition globale de l'Affectation Système d'un actif (une par actif) : nom + Trend + Rainbow Up + Rainbow Down, tous SYSTEM, modifiables
 * par l'administrateur seul. Les lignes {@link AssetAffectation} Système de chaque utilisateur la suivent (propagation en place). Sans ligne
 * pour un actif : trio des presets de base et nom « <actif> Système ».
 */
@Entity
@Table(name = "system_affectation", uniqueConstraints = @UniqueConstraint(name = "uk_system_affectation_asset", columnNames = "asset_symbol"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemAffectation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "asset_symbol", nullable = false, length = 16)
    private String assetSymbol;

    @Column(nullable = false, length = 64)
    private String name;

    @ManyToOne(optional = false)
    @JoinColumn(name = "trend_preset_id", nullable = false)
    private TrendPreset trendPreset;

    @ManyToOne(optional = false)
    @JoinColumn(name = "rainbow_up_id", nullable = false)
    private RainbowPreset rainbowUp;

    @ManyToOne(optional = false)
    @JoinColumn(name = "rainbow_down_id", nullable = false)
    private RainbowPreset rainbowDown;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Column(nullable = false)
    private Instant updatedAt;
}
