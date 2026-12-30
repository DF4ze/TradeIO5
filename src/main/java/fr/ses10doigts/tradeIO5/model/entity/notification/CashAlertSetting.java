package fr.ses10doigts.tradeIO5.model.entity.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Paliers de l'alerte cash bas en jours d'autonomie, décroissants, réglés par l'admin (une seule ligne, id {@value #SINGLETON_ID}). */
@Entity
@Table(name = "cash_alert_setting")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CashAlertSetting {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id;

    @Column(nullable = false)
    private int earlyDays;

    @Column(nullable = false)
    private int midDays;

    @Column(nullable = false)
    private int urgentDays;

    @Column(length = 64)
    private String updatedBy;

    @Column(nullable = false)
    private Instant updatedAt;
}
