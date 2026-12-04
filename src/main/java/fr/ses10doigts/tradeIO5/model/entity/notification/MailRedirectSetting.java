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

/** Case à cocher Admin « rediriger les e-mails » (une seule ligne, id {@value #SINGLETON_ID}). */
@Entity
@Table(name = "mail_redirect_setting")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MailRedirectSetting {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id;

    @Column(nullable = false)
    private boolean enabled;

    @Column(length = 64)
    private String updatedBy;

    @Column(nullable = false)
    private Instant updatedAt;
}
