package fr.ses10doigts.tradeIO5.model.entity.execution;

import fr.ses10doigts.tradeIO5.service.market.instrument.ExecutionDefaults;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Interrupteurs et plafonds <b>globaux</b> de l'exécution (une seule ligne, id {@value #SINGLETON_ID}), lus à chaque étape
 * sans cache : le kill switch agit sans redéploiement. Les plafonds ne portent que sur les <b>achats</b> : plafond fixe par ordre
 * ({@code absoluteMaxOrderUsd}) ; plafonds dédiés au retour dans la bande. Porte aussi les seuils du Fee Test (% de coût total :
 * avertissement / bloquant). Colonnes de plafonds et de seuils nullables : l'initializer les complète. Ligne absente => comportement le plus sûr ({@link #failClosed()}).
 */
@Entity
@Table(name = "execution_control")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExecutionControl {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id;

    /** Vrai => aucune nouvelle étape n'est envoyée (état initial : engagé). */
    @Column(nullable = false)
    private boolean killSwitch;

    /** Plafond fixe d'un ordre d'achat (USD). */
    @Column(precision = 19, scale = 4)
    private BigDecimal absoluteMaxOrderUsd;

    /** Interrupteur du retour dans la bande (défaut : coupé ; coupé ou sans demande ACTIVE => comportement inchangé). */
    @Column(nullable = false)
    private boolean returnEnabled;

    /** Plafond d'un ordre de retour (USD) ; nul => défaut applicatif. */
    @Column(precision = 19, scale = 4)
    private BigDecimal returnMaxOrderUsd;

    /** Plafond d'une journée d'ordres de retour par utilisateur (USD) ; nul => défaut applicatif. */
    @Column(precision = 19, scale = 4)
    private BigDecimal returnMaxDayUsd;

    /** Petits montants du retour : valeur tradable minimale d'un lien (USD) pour être éligible ; nul => défaut applicatif, 0 => aucun filtre. */
    @Column(precision = 19, scale = 4)
    private BigDecimal returnMinLinkValueUsd;

    /** Fee Test : seuil d'avertissement (% de coût total). */
    @Column(precision = 10, scale = 4)
    private BigDecimal feeWarnPct;

    /** Fee Test : seuil bloquant (% de coût total). */
    @Column(precision = 10, scale = 4)
    private BigDecimal feeRedPct;

    @Column(nullable = false)
    private Instant updatedAt;

    @Column(length = 64)
    private String updatedBy;

    /** Ligne par défaut : kill switch engagé ; plafonds et seuils laissés à l'initializer. */
    public static ExecutionControl initial(Instant now) {
        return ExecutionControl.builder().id(SINGLETON_ID).killSwitch(true).updatedAt(now).updatedBy("initializer").build();
    }

    /** Valeur à utiliser quand la ligne est absente : kill switch engagé. */
    public static ExecutionControl failClosed() {
        return initial(Instant.EPOCH);
    }
}
