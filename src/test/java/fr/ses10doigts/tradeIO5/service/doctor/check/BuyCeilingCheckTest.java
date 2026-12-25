package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorStatus;
import fr.ses10doigts.tradeIO5.model.entity.execution.ExecutionControl;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@DisplayName("Docteur : plafond d'achat dépassable")
class BuyCeilingCheckTest {

    private static Potential potential(long id, String dca, String rebuy) {
        return new Potential(id, 7L, "clem", 1L, "BTC", new BigDecimal(dca), BigDecimal.valueOf(20), BigDecimal.valueOf(1000),
                new BigDecimal(rebuy));
    }

    @Test
    @DisplayName("sous 80 % : rien ; au-delà : INFO ; au-delà de 100 % (DCA ou rachat) : CRIT avec valeur proposée")
    void severities() {
        BuyPotentialService potentials = Mockito.mock(BuyPotentialService.class);
        ExecutionControlService control = Mockito.mock(ExecutionControlService.class);
        ExecutionControl current = ExecutionControl.failClosed();
        current.setAbsoluteMaxOrderUsd(BigDecimal.valueOf(100));
        when(control.current()).thenReturn(current);
        when(potentials.all()).thenReturn(List.of(potential(1, "10", "200"), potential(2, "90", "0"), potential(3, "80", "0")));

        List<CheckResult> results = new BuyCeilingCheck(potentials, control).run();

        assertEquals(2, results.size());
        assertEquals(DoctorStatus.CRIT, results.get(0).status());
        assertTrue(results.get(0).message().contains("250.00 USD"));
        assertEquals(DoctorStatus.INFO, results.get(1).status());
        assertEquals(0, BigDecimal.valueOf(250).compareTo(BuyPotentialService.proposedCap(BigDecimal.valueOf(200))));
    }
}
