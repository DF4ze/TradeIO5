package fr.ses10doigts.tradeIO5.controller;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Properties;

import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;

import fr.ses10doigts.tradeIO5.model.entity.user.DisplayMode;
import fr.ses10doigts.tradeIO5.service.preferences.UserPreferencesService.Preferences;

/**
 * Attributs communs de la coquille de la charte (thème, mode d'affichage, identité, navigation) posés sur toute page qui l'utilise :
 * pages {@code /app/**} et {@code /admin}. Thème toujours sombre ; préférences absentes ⇒ mode simple.
 */
final class AppShell {

    /** Date du build (heure de Paris), vide si le jar n'a pas été produit par Maven (run depuis l'IDE). */
    private static final String BUILD_LABEL = readBuildLabel();

    private AppShell() {
    }

    private static String readBuildLabel() {
        try (InputStream in = AppShell.class.getResourceAsStream("/META-INF/build-info.properties")) {
            if (in == null) {
                return "";
            }
            Properties props = new Properties();
            props.load(in);
            String time = props.getProperty("build.time");
            return time == null ? "" : DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                    .withZone(ZoneId.of("Europe/Paris")).format(Instant.parse(time));
        } catch (IOException | DateTimeParseException e) {
            return "";
        }
    }

    static void populate(Model model, Authentication auth, Preferences prefs, String page, String title) {
        String name = auth.getName();
        model.addAttribute("page", page);
        model.addAttribute("title", title);
        model.addAttribute("username", name);
        model.addAttribute("initial", name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase());
        model.addAttribute("admin", auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())));
        model.addAttribute("buildLabel", BUILD_LABEL);
        model.addAttribute("theme", "dark"); // thème sombre seul : le clair n'est plus proposé (une préférence « clair » déjà enregistrée est ignorée)
        DisplayMode mode = prefs == null || prefs.displayMode() == null ? DisplayMode.SIMPLE : prefs.displayMode();
        model.addAttribute("displayMode", mode.name().toLowerCase());
    }
}
