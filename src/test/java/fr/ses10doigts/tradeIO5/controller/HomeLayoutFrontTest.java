package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.preferences.UserUiPrefService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Accueil personnalisable : contrôles statiques du front (même approche que {@code AdminAssetsProposalsJsTest}). */
@DisplayName("Accueil personnalisable : front")
class HomeLayoutFrontTest {

    private static String res(String path) throws Exception {
        return new String(HomeLayoutFrontTest.class.getResourceAsStream(path).readAllBytes(), StandardCharsets.UTF_8);
    }

    private static final String JS = "/static/assets/app/js/";

    @Test
    @DisplayName("Les ids du registre front sont exactement ceux acceptés par le serveur")
    void registryIdsMatchServerWhitelist() throws Exception {
        String home = res(JS + "page-home.js");
        Matcher m = Pattern.compile("\\{ id: '([a-z]+)', title:").matcher(home);
        List<String> front = new java.util.ArrayList<>();
        while (m.find()) front.add(m.group(1));
        assertEquals(20, front.size(), "20 widgets au registre");
        for (String id : front) {
            assertTrue(UserUiPrefService.HOME_WIDGET_IDS.contains(id), "id connu du serveur : " + id);
        }
        assertEquals(front.size(), UserUiPrefService.HOME_WIDGET_IDS.size(), "aucun id serveur sans widget");
    }

    @Test
    @DisplayName("Les templates par mode ne citent que des widgets du registre, avec une taille supportée")
    void templatesUseRegisteredWidgets() throws Exception {
        String layout = res(JS + "home-layout.js"), home = res(JS + "page-home.js");
        Matcher t = Pattern.compile("\\['([a-z]+)', '([SML])'\\]").matcher(layout);
        int n = 0;
        while (t.find()) {
            n++;
            Matcher d = Pattern.compile("\\{ id: '" + t.group(1) + "', title: .*?sizes: \\[([^\\]]*)\\]").matcher(home);
            assertTrue(d.find(), "widget au registre : " + t.group(1));
            assertTrue(d.group(1).contains("'" + t.group(2) + "'"), t.group(1) + " supporte la taille " + t.group(2));
        }
        assertEquals(25, n, "10 widgets en Simple + 15 en Avancé");
    }

    @Test
    @DisplayName("Chaque widget du registre expose ses tailles et une fonction de rendu ; transactions reste en pleine largeur")
    void sizesDeclared() throws Exception {
        String home = res(JS + "page-home.js");
        assertTrue(home.contains("{ id: 'transactions', title: 'Transactions', desc: 'Achats et ventes par exchange, manuels et TradeIO.', sizes: ['L']"));
        assertTrue(home.contains("{ id: 'exposure'") && home.contains("sizes: ['S', 'M', 'L'], defaultSize: 'S', build: donutCard"));
    }

    @Test
    @DisplayName("Persistance : endpoint unique, 404 = pas de layout, cache local, aucun cookie")
    void persistence() throws Exception {
        String layout = res(JS + "home-layout.js");
        assertTrue(layout.contains("'/api/user/ui-prefs/' + KEY") && layout.contains("e.status === 404") && layout.contains("localStorage"));
        assertFalse(layout.contains("document.cookie"));
        assertTrue(layout.contains("TIO.api('DELETE', URL)"));
    }

    @Test
    @DisplayName("Éditeur : glisser (Pointer Events), FLIP, clavier, aria-live, mouvement réduit, enregistrement au « Terminé »")
    void editor() throws Exception {
        String ed = res(JS + "home-editor.js");
        for (String needed : new String[] {"pointermove", "pointerup", "animate(", "prefers-reduced-motion", "aria-live", "ArrowUp", "home.persist()", "L.same(snapshot, state.widgets)",
                "'Terminé'", "'Annuler'", "'+ Ajouter un widget'", "Réinitialiser l\\'accueil", "LONG_PRESS_MS", "/api/user/ui-prefs/home.touchHint", "(pointer: coarse)"}) {
            assertTrue(ed.contains(needed), "home-editor.js : " + needed);
        }
    }

    @Test
    @DisplayName("Aucun HTML injecté dans les nouveaux fichiers ; scripts chargés sur l'accueil seulement")
    void safeAndWired() throws Exception {
        for (String f : new String[] {"home-layout.js", "home-editor.js", "page-home.js"}) {
            String js = res(JS + f);
            for (String banned : new String[] {"innerHTML", "outerHTML", "insertAdjacentHTML", "document.write", "eval("}) assertFalse(js.contains(banned), f + " : " + banned);
        }
        String frag = res("/templates/app/fragments.html");
        int guard = frag.indexOf("${page == 'home'}");
        assertTrue(guard > 0 && frag.indexOf("home-layout.js") > guard && frag.indexOf("home-editor.js") > guard);
        assertTrue(frag.indexOf("home-editor.js") < frag.indexOf("page-{p}.js"), "l'éditeur est chargé avant le script de page");
    }
}
