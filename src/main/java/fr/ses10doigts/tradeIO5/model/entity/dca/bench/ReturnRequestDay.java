package fr.ses10doigts.tradeIO5.model.entity.dca.bench;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** Journal d'une demande de retour pour un jour : cliquet {@code fMax} par actif (JSON) et montant du wallet. Insertion unique par (demande, jour), jamais modifiée. */
@Entity
@Table(name = "return_request_day", uniqueConstraints = @UniqueConstraint(name = "ux_return_request_day", columnNames = {"request_id", "run_day"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnRequestDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "run_day", nullable = false)
    private LocalDate day;

    @Column(name = "fmax_json", length = 1000)
    private String fmaxJson;

    @Column(name = "amount_usd")
    private Double amountUsd;
}
