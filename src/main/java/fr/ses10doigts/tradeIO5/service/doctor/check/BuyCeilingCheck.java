package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService;
import fr.ses10doigts.tradeIO5.service.execution.BuyPotentialService.Potential;
import fr.ses10doigts.tradeIO5.service.execution.ExecutionControlService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * La configuration d'un lien réel peut-elle dépasser le plafond d'achat admin ? INFO (visible, jamais comptée) au-delà de 80 %, CRIT
 * (+ notification des admins) au-delà de 100 %. Ne relève jamais le plafond : propose une valeur (Administration > Plafonds).
 */
@Component
@RequiredArgsConstructor
public class BuyCeilingCheck implements DoctorCheck {

    public static final String ID = "BUY_CEILING";

    private final BuyPotentialService potentials;
    private final ExecutionControlService control;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "Plafond d'achat : configuration pouvant l'approcher ou le dépasser";
    }

    @Override
    public DoctorFamily family() {
        return DoctorFamily.EXECUTION;
    }

    @Override
    public DoctorImpact impact() {
        return DoctorImpact.EXECUTION;
    }

    @Override
    public AlarmCategory category() {
        return AlarmCategory.STRATEGY;
    }

    @Override
    public List<CheckResult> run() {
        BigDecimal cap = ExecutionControlService.absoluteMaxOrderUsd(control.current());
        BigDecimal warnFrom = cap.multiply(BuyPotentialService.WARN_RATIO);
        List<CheckResult> results = new ArrayList<>();
        for (Potential p : potentials.all()) {
            if (p.maxUsd().compareTo(warnFrom) <= 0) {
                continue;
            }
            String subject = "lien#" + p.bindingId() + " " + p.asset() + " (user " + p.userId() + ")";
            String message = p.username() + " " + p.asset() + "@" + p.walletId() + " : achat DCA max " + usd(p.dcaUsd())
                    + ", rachat au switch max " + usd(p.rebuyUsd()) + " (" + p.rebuyPct().stripTrailingZeros().toPlainString() + " % de "
                    + usd(p.walletTotalUsd()) + ") pour un plafond de " + usd(cap) + ". Valeur proposée : "
                    + usd(BuyPotentialService.proposedCap(p.maxUsd())) + " (Administration > Plafonds)";
            CheckResult result = p.maxUsd().compareTo(cap) > 0 ? CheckResult.crit(subject, message) : CheckResult.info(subject, message);
            results.add(result.forUser(p.userId()));
        }
        return results;
    }

    private static String usd(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString() + " USD";
    }
}
