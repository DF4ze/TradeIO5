package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import org.springframework.stereotype.Component;

/**
 * Plans d'ordres récents dont le résultat diffère de ce que voulait la stratégie (STRATEGY) : plan {@code PARTIAL} ou {@code EXPIRED}, ordre limité au
 * plafond par ordre ({@code *_CLAMPED}), échec dont le motif est de nature stratégie (plafond, solde...). INFO quand seuls des actifs en simulation sont
 * concernés (rien de réel n'est empêché), WARN sinon. Évaluateur et règle de classement : {@link AbstractPlanCheck}.
 */
@Component
public class PlanStrategyCheck extends AbstractPlanCheck {

    public PlanStrategyCheck(RainbowLiveOrderPlanRepository plans, DomainClock clock) {
        super(plans, clock);
    }

    @Override
    public String id() {
        return "PLAN_STRATEGY";
    }

    @Override
    public String label() {
        return "Plans d'ordres : partiel, expiré, ordre limité au plafond";
    }

    @Override
    public DoctorImpact impact() {
        return DoctorImpact.QUALITY;
    }

    @Override
    public AlarmCategory category() {
        return AlarmCategory.STRATEGY;
    }
}
