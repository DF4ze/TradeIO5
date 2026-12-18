package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.service.doctor.check.CarryCheck.Point;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarryCheckTest {

    private final CarryCheck check = new CarryCheck(null, null);

    private static List<Point> series(String base, String... carries) {
        List<Point> out = new ArrayList<>();
        LocalDate day = LocalDate.of(2026, 12, 1);
        for (String c : carries) {
            out.add(new Point(day, new BigDecimal(c), new BigDecimal(base)));
            day = day.plusDays(1);
        }
        return out;
    }

    @Test
    @DisplayName("Carry normal (8 $ sur une base de 8 $, un jour) : rien à signaler")
    void normalCarry() {
        assertTrue(check.evaluate(series("8", "0", "8")).isEmpty());
    }

    @Test
    @DisplayName("Carry nul : rien à signaler, même après une série en hausse")
    void zeroCarry() {
        assertTrue(check.evaluate(series("8", "10", "20", "30", "0")).isEmpty());
    }

    @Test
    @DisplayName("3 $ visés avec 8 $ de carry : > 3 × la base")
    void tooBigVersusBase() {
        List<String> out = check.evaluate(series("3", "0", "10"));
        assertEquals(1, out.size(), out.toString());
        assertTrue(out.getFirst().contains("3 ×"));
    }

    @Test
    @DisplayName("300 $ visés avec 8 $ de carry : normal (la même somme est inquiétante sur une petite base, pas sur une grande)")
    void sameCarryBigBase() {
        assertTrue(check.evaluate(series("300", "0", "8")).isEmpty());
    }

    @Test
    @DisplayName("Carry 30 -> 40 -> 50 : hausse signalée ; 30 -> 40 -> 30 : non")
    void growth() {
        List<String> up = check.evaluate(series("100", "30", "30", "40", "40", "50"));
        assertEquals(1, up.size(), up.toString());
        assertTrue(up.getFirst().contains("en hausse"));
        assertTrue(check.evaluate(series("100", "30", "40", "30")).isEmpty());
    }

    @Test
    @DisplayName("Carry non nul depuis plus de 7 jours : signalé")
    void age() {
        List<String> out = check.evaluate(series("100", "5", "5", "5", "5", "5", "5", "5", "5"));
        assertEquals(1, out.size(), out.toString());
        assertTrue(out.getFirst().contains("8 jours"));
    }
}
