package fr.ses10doigts.tradeIO5.architecture;

import fr.ses10doigts.tradeIO5.service.connector.balance.BalanceCacheManager;
import fr.ses10doigts.tradeIO5.service.connector.balance.ReadOnlyBalanceReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Garde « poussières » : tout lecteur de soldes passe par {@link BalanceCacheManager}, seul point d'application du filtre.
 */
@DisplayName("Lecteurs de soldes : passage obligé par BalanceCacheManager")
class BalanceReaderDustFilterTest {

    @Test
    void everyBalanceReaderUsesTheCacheManager() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(ReadOnlyBalanceReader.class));

        List<String> violations = new ArrayList<>();
        var found = scanner.findCandidateComponents("fr.ses10doigts.tradeIO5.service");
        for (var bean : found) {
            if (!usesCacheManager(Class.forName(bean.getBeanClassName()))) {
                violations.add(bean.getBeanClassName());
            }
        }

        assertTrue(found.size() >= 7, "scan des lecteurs de soldes incomplet : " + found.size());
        assertTrue(violations.isEmpty(), "Lecteurs sans BalanceCacheManager (poussières non filtrées) : " + violations);
    }

    private static boolean usesCacheManager(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (var field : c.getDeclaredFields()) {
                if (field.getType() == BalanceCacheManager.class) {
                    return true;
                }
            }
        }
        return false;
    }
}
