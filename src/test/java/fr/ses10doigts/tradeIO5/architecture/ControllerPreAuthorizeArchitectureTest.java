package fr.ses10doigts.tradeIO5.architecture;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Garde-fou sécurité : {@code WebSecurityConfig} fait {@code permitAll} sur {@code /**}, la protection réelle est
 * {@code @PreAuthorize}. Tout contrôleur doit donc l'avoir (classe ou chaque méthode mappée), sinon figurer sur la
 * liste blanche des contrôleurs volontairement publics.
 */
class ControllerPreAuthorizeArchitectureTest {

    /** Contrôleurs publics assumés (pages légales, authentification, vérifications par lien). */
    private static final Set<String> PUBLIC_ALLOWLIST = Set.of(
	    "AuthController", "PasswordResetController", "VerifyEmailController", "MailUnsubscribeController",
	    "LegalPagesController");

    /** Pages publiques d'un contrôleur par ailleurs protégé (Classe#méthode). */
    private static final Set<String> PUBLIC_METHODS = Set.of(
	    "MainController#home", "MainController#login", "MainController#register", "MainController#unauthorized");

    @Test
    void everyControllerIsProtectedOrExplicitlyPublic() throws Exception {
	ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
	scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
	scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));

	List<String> unprotected = new ArrayList<>();
	for (BeanDefinition bd : scanner.findCandidateComponents("fr.ses10doigts.tradeIO5")) {
	    Class<?> c = Class.forName(bd.getBeanClassName());
	    if (PUBLIC_ALLOWLIST.contains(c.getSimpleName()) || c.getSimpleName().endsWith("Advice")) {
		continue;
	    }
	    Profile profile = c.getAnnotation(Profile.class);
	    if (profile != null && List.of(profile.value()).contains("!prod")) {
		continue; // absent en prod
	    }
	    if (AnnotatedElementUtils.hasAnnotation(c, PreAuthorize.class)) {
		continue;
	    }
	    for (Method m : c.getDeclaredMethods()) {
		boolean mapped = AnnotatedElementUtils.hasAnnotation(m, RequestMapping.class);
		if (mapped && !AnnotatedElementUtils.hasAnnotation(m, PreAuthorize.class)
			&& !PUBLIC_METHODS.contains(c.getSimpleName() + "#" + m.getName())) {
		    unprotected.add(c.getSimpleName() + "#" + m.getName());
		}
	    }
	}
	assertTrue(unprotected.isEmpty(),
		"Endpoints sans @PreAuthorize (ajouter l'annotation ou justifier la liste blanche) : " + unprotected);
    }
}
