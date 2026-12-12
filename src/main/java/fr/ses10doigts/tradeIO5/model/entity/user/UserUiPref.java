package fr.ses10doigts.tradeIO5.model.entity.user;

import fr.ses10doigts.tradeIO5.security.model.User;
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
 * Préférence d'affichage d'un utilisateur à synchroniser entre ses appareils (une ligne par utilisateur et par clé). Aujourd'hui une seule clé :
 * {@code home.layout} (disposition de l'accueil, JSON normalisé par {@code UserUiPrefService}). Absence de ligne = valeur par défaut côté front.
 */
@Entity
@Table(name = "user_ui_pref", uniqueConstraints = @UniqueConstraint(name = "uk_user_ui_pref_user_key", columnNames = {"user_id", "pref_key"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserUiPref {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "pref_key", nullable = false, length = 64)
    private String prefKey;

    @Column(name = "value_json", nullable = false, length = 8192)
    private String valueJson;

    @Column(nullable = false)
    private Instant updatedAt;
}
