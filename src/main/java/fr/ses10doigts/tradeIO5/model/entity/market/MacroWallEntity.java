package fr.ses10doigts.tradeIO5.model.entity.market;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Tranche du carnet relevée un jour donné ({@code side} : {@code BID} ou {@code ASK}, montant en USDC). */
@Entity
@Table(name = "macro_wall", uniqueConstraints = @UniqueConstraint(name = "uk_macro_wall", columnNames = {"recorded_day", "side", "price"}))
@Getter
@NoArgsConstructor
public class MacroWallEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recorded_day", nullable = false)
    private LocalDate day;

    @Column(nullable = false, length = 3)
    private String side;

    @Column(nullable = false)
    private Double price;

    @Column(nullable = false)
    private Double amount;

    public MacroWallEntity(LocalDate day, String side, double price, double amount) {
        this.day = day;
        this.side = side;
        this.price = price;
        this.amount = amount;
    }
}
