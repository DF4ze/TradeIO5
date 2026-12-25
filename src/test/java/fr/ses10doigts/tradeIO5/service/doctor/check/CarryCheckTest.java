package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.service.doctor.check.CarryCheck.Point;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarryCheckTest {

    private static final Instant CREATED = Instant.parse("2026-12-01T00:00:00Z");

    private final CarryCheck check = new CarryCheck(null, null, null);

    /** Série continue : chaque jour reprend le carry sortant de la veille. */
    private static List<Point> series(String base, String... carries) {
        List<Point> out = new ArrayList<>();
        LocalDate day = LocalDate.of(2026, 12, 1);
        BigDecimal in = BigDecimal.ZERO;
        for (String c : carries) {
            out.add(new Point(day, in, new BigDecimal(c), new BigDecimal(base), CREATED, false));
            in = new BigDecimal(c);
            day = day.plusDays(1);
        }
        return out;
    }

    private List<String> evaluate(List<Point> series, String minBuy) {
        return check.evaluate(series, new BigDecimal(minBuy), null);
    }

    @Test
    @DisplayName("Carry sous le minimum qui attend longtemps la zone d'achat : rien à signaler")
    void waitingIsNormal() {
        assertTrue(evaluate(series("1", "9.14", "9.14", "9.14", "9.14", "9.14", "9.14", "9.14", "9.14", "9.14"), "10").isEmpty());
    }

    @Test
    @DisplayName("Accumulation en hausse sous le minimum : normal")
    void growthBelowMinimum() {
        assertTrue(evaluate(series("1", "1", "2", "3", "4", "5"), "10").isEmpty());
    }

    @Test
    @DisplayName("Carry au-delà du minimum + 3 × la base : signalé")
    void tooBig() {
        List<String> out = evaluate(series("1", "0", "13.50"), "10");
        assertEquals(1, out.size(), out.toString());
        assertTrue(out.getFirst().contains("3 ×"));
    }

    @Test
    @DisplayName("Au-dessus du minimum, 30 -> 40 -> 50 : hausse signalée ; 30 -> 40 -> 30 : non")
    void growth() {
        List<String> up = evaluate(series("100", "30", "40", "50"), "10");
        assertEquals(1, up.size(), up.toString());
        assertTrue(up.getFirst().contains("en hausse"));
        assertTrue(evaluate(series("100", "30", "40", "30"), "10").isEmpty());
    }

    @Test
    @DisplayName("Carry non repris à la ligne suivante : signalé, sauf reset")
    void lost() {
        List<Point> series = new ArrayList<>(series("1", "9"));
        series.add(new Point(LocalDate.of(2026, 12, 20), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE, CREATED.plusSeconds(60), false));
        List<String> out = evaluate(series, "10");
        assertEquals(1, out.size(), out.toString());
        assertTrue(out.getFirst().contains("non reporté"));
        assertTrue(check.evaluate(series, BigDecimal.TEN, CREATED.plusSeconds(30)).isEmpty());
    }
}
