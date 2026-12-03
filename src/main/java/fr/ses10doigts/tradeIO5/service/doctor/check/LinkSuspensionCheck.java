package fr.ses10doigts.tradeIO5.service.doctor.check;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorFamily;
import fr.ses10doigts.tradeIO5.model.entity.doctor.DoctorImpact;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BindingExecutionMode;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.service.dca.atr.binding.LinkStateService;
import fr.ses10doigts.tradeIO5.service.doctor.CheckResult;
import fr.ses10doigts.tradeIO5.service.doctor.DoctorCheck;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Liens suspendus ({@link LinkStateService} : paire ou route retirée du catalogue, provider déconnecté ou clé supprimée, actif en liste noire) :
 * une alarme par lien (WARN effectif après le seuil de persistance si le lien est actif, INFO s'il est en simulation ou désactivé). Réconciliée à chaque passe du Docteur : clôturée quand la cause disparaît (le lien n'est plus rendu), pas de doublon
 * (clé = contrôle + lien), acquittable. Lecture seule, catalogue en base, aucun appel réseau. Lien actif : WARN retenu en INFO jusqu'au seuil de persistance ({@code AlarmService}), puis notification du user ({@code UserNotificationService}).
 */
@Component
@RequiredArgsConstructor
public class LinkSuspensionCheck implements DoctorCheck {

    private final RainbowLiveBindingRepository bindings;
    private final LinkStateService linkStates;

    @Override
    public String id() {
        return "LINK_SUSPENDED";
    }

    @Override
    public String label() {
        return "Liens suspendus (paire retirée, provider déconnecté, liste noire)";
    }

    @Override
    public DoctorFamily family() {
        return DoctorFamily.DATA;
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
    @Transactional(readOnly = true)
    public List<CheckResult> run() {
        List<CheckResult> results = new ArrayList<>();
        for (RainbowLiveBinding binding : bindings.findAllByOrderByUserIdAscPriorityAscAssetSymbolAsc()) {
            linkStates.suspensionOf(binding).ifPresent(state -> {
                String subject = "lien#" + binding.getId() + " " + binding.getAssetSymbol() + " (user " + binding.getUser().getId() + ")";
                String message = state.suspensionMessage() + " : aucun ordre réel tant que la cause persiste";
                // Lien en simulation ou désactivé : rien de réel n'est bloqué => INFO (visible, jamais comptée).
                // Lien actif : WARN retenu en INFO jusqu'au seuil de persistance (AlarmService), puis notification du user.
                results.add((binding.executionMode() == BindingExecutionMode.ACTIVE ? CheckResult.warn(subject, message).gated(null)
                        : CheckResult.info(subject, message + " (lien " + (binding.executionMode() == BindingExecutionMode.SIMULATION ? "en simulation" : "désactivé") + ")"))
                        .forUser(binding.getUser().getId()));
            });
        }
        return results;
    }
}
