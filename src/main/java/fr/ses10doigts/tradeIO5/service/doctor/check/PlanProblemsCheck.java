package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.repository.execution.RainbowLiveOrderPlanRepository;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import org.springframework.stereotype.Component;

/**
 * Plans d'ordres récents en difficulté TECHNIQUE (SYSTEM) : {@code FAILED} (CRIT), plan resté {@code EXECUTING} trop longtemps (CRIT), steps
 * {@code UNKNOWN} (CRIT, ou WARN pendant la réconciliation auto) ou {@code REJECTED} (WARN). Le déroulement de la stratégie (plan partiel / expiré,
 * ordre limité au plafond) relève de {@link PlanStrategyCheck}. Évaluateur et règle de classement : {@link AbstractPlanCheck}.
 */
@Component
public class PlanProblemsCheck extends AbstractPlanCheck {

    public PlanProblemsCheck(RainbowLiveOrderPlanRepository plans, DomainClock clock) {
        super(plans, clock);
    }

    @Override
    public String id() {
        return "PLAN_PROBLEMS";
    }

    @Override
    public String label() {
        return "Plans d'ordres récents : échec, bloqué en exécution, step inconnu ou rejeté";
    }

    @Override
    public DoctorImpact impact() {
        return DoctorImpact.EXECUTION;
    }

    @Override
    public AlarmCategory category() {
        return AlarmCategory.SYSTEM;
    }
}
