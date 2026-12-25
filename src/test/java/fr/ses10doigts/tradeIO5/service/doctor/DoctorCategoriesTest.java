package fr.ses10doigts.tradeIO5.service.doctor;

import fr.ses10doigts.tradeIO5.model.entity.doctor.AlarmCategory;
import fr.ses10doigts.tradeIO5.service.execution.run.ExecutionBlockReason;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.mockito.Mockito;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Catégories d'alarmes : un contrôle = une catégorie, table de référence figée, motifs de blocage")
class DoctorCategoriesTest {

    /** Table de référence (docs/architecture/12-doctor.md) : un nouveau contrôle oblige à choisir ici, donc à décider SYSTEM / STRATEGY. */
    private static final Map<String, AlarmCategory> EXPECTED = Map.ofEntries(
            Map.entry("DATABASE", AlarmCategory.SYSTEM),
            Map.entry("DISK", AlarmCategory.SYSTEM),
            Map.entry("DELIVERY_FAILED", AlarmCategory.SYSTEM),
            Map.entry("EXECUTION_STATE", AlarmCategory.SYSTEM),
            Map.entry("INTERNET_ACCESS", AlarmCategory.SYSTEM),
            Map.entry("JOB_SCHEDULE", AlarmCategory.SYSTEM),
            Map.entry("KEY_REJECTED", AlarmCategory.SYSTEM),
            Map.entry("LOG_ERRORS", AlarmCategory.SYSTEM),
            Map.entry("LLM_API", AlarmCategory.SYSTEM),
            Map.entry("MAIL_SMTP", AlarmCategory.SYSTEM),
            Map.entry("MAIL_REDIRECT", AlarmCategory.SYSTEM),
            Map.entry("PLAN_PROBLEMS", AlarmCategory.SYSTEM),
            Map.entry("TELEGRAM_BOT", AlarmCategory.SYSTEM),
            Map.entry("TRANSIT_STOCK", AlarmCategory.SYSTEM),
            Map.entry("LINK_SUSPENDED", AlarmCategory.STRATEGY),
            Map.entry("PLAN_STRATEGY", AlarmCategory.STRATEGY),
            Map.entry("CARRY", AlarmCategory.STRATEGY),
            Map.entry("BUY_CEILING", AlarmCategory.STRATEGY));

    @Test
    @DisplayName("tous les contrôles du Docteur sont dans la table de référence, avec la bonne catégorie")
    void everyCheckHasItsReferenceCategory() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(DoctorCheck.class));
        Map<String, AlarmCategory> found = new TreeMap<>();
        for (BeanDefinition def : scanner.findCandidateComponents("fr.ses10doigts.tradeIO5.service.doctor")) {
            Class<?> type = Class.forName(def.getBeanClassName());
            if (java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
                continue;
            }
            DoctorCheck check = (DoctorCheck) Mockito.mock(type, Mockito.CALLS_REAL_METHODS);
            found.put(check.id(), check.category());
        }
        assertEquals(new TreeMap<>(EXPECTED), found);
    }

    @Test
    @DisplayName("motifs de blocage : SYSTEM = l'appli ne fait pas ce qu'elle doit, STRATEGY = plafond / simulation / lien ; texte mixte ou inconnu => SYSTEM")
    void blockReasonCategories() {
        assertEquals(AlarmCategory.STRATEGY, ExecutionBlockReason.CAP_DAY.category());
        assertEquals(AlarmCategory.STRATEGY, ExecutionBlockReason.PENDING_VALIDATION.category());
        assertEquals(AlarmCategory.SYSTEM, ExecutionBlockReason.KILL_SWITCH.category());
        assertEquals(AlarmCategory.SYSTEM, ExecutionBlockReason.CREDENTIAL_INVALID.category());

        assertEquals(AlarmCategory.STRATEGY, ExecutionBlockReason.categoryOf("ETH@1:CAP_ORDER_CLAMPED"));
        assertEquals(AlarmCategory.STRATEGY, ExecutionBlockReason.categoryOf("CAP_ABSOLUTE_DAY"));
        assertEquals(AlarmCategory.SYSTEM, ExecutionBlockReason.categoryOf("KILL_SWITCH"));
        assertEquals(AlarmCategory.SYSTEM, ExecutionBlockReason.categoryOf("CAP_DAY ; KILL_SWITCH"), "mixte : dans le doute SYSTEM");
        assertEquals(AlarmCategory.SYSTEM, ExecutionBlockReason.categoryOf("motif inconnu"));
        assertEquals(AlarmCategory.SYSTEM, ExecutionBlockReason.categoryOf(null));
    }
}
