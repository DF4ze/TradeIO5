package fr.ses10doigts.tradeIO5.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Accueil /app : widget « Journal de décisions » (calendrier) et cœur de classement partagé avec le Journal")
class JournalDecisionsWidgetJsTest {

    private static String resource(String path) throws Exception {
        return new String(JournalDecisionsWidgetJsTest.class.getResourceAsStream(path).readAllBytes(), StandardCharsets.UTF_8);
    }

    private static String js(String name) throws Exception {
        return resource("/static/assets/app/js/" + name);
    }

    @Test
    @DisplayName("Widget : ui.widget autonome, au catalogue et dans les templates Simple et Avancé, sélecteur de portefeuille, données du Journal, rendu isolé par format")
    void widgetStructure() throws Exception {
        String home = js("page-home.js");
        for (String needed : new String[] {"'Journal de décisions'", "function journalCard(size)", "onSelect(card)", "sel.wallet", "/api/rainbow-live/decisions",
                "/api/rainbow-live/execution-plans", "/api/rainbow-live/bindings", "JOURNAL_DAYS = 30", "const journalView = (cells, format, size)", "JOURNAL_FORMATS",
                "TIO.journalCore.buildDays", "TIO.journalCore.window", "'/app/journal?day='", "ui.bubble(", "'aria-label'", "class: 'cal'", "class: 'cal-leg note'"}) {
            assertTrue(home.contains(needed), "manquant dans page-home.js : " + needed);
        }
        assertTrue(home.contains("build: journalCard"), "widget inscrit au catalogue de l'accueil");
        String layout = js("home-layout.js");
        int simple = layout.indexOf("simple: [");
        int advanced = layout.indexOf("advanced: [");
        assertTrue(simple > 0 && advanced > simple && layout.substring(simple, advanced).contains("['journal'")
                && layout.substring(advanced).contains("['journal'"), "widget présent dans les templates Simple et Avancé");
        for (String label : new String[] {"'Achat'", "'Renforcé'", "'Vente'", "'Reporté'", "'Bloqué'", "'Sans action'", "'Pas de décision'"}) {
            assertTrue(home.contains(label), "légende : " + label);
        }
    }

    @Test
    @DisplayName("Cœur partagé : classement des lignes et des jours défini une seule fois ; le Journal le réutilise sans le dupliquer")
    void sharedCore() throws Exception {
        String core = js("journal-core.js");
        for (String needed : new String[] {"function buildDays(", "function enrich(", "function classify(", "function classifyDay(", "TIO.journalCore =",
                "'TRIGGERED'", "'BELOW_MIN'", "'BAND_LIMIT'", "carryOutUsd", "PLAN_NOT_PLAYED", "cats: [b, 'sell']"}) {
            assertTrue(core.contains(needed), "manquant dans journal-core.js : " + needed);
        }
        String journal = js("page-journal.js");
        assertTrue(journal.contains("TIO.journalCore"));
        assertFalse(journal.contains("function buildDays(") || journal.contains("function enrich("), "pas de copie de la fusion dans page-journal.js");
        assertEquals(1, resource("/templates/app/fragments.html").split("assets/app/js/journal-core.js", -1).length - 1, "script chargé une fois, avant les pages");
        String fragments = resource("/templates/app/fragments.html");
        assertTrue(fragments.indexOf("journal-core.js") < fragments.indexOf("page-{p}.js"), "cœur chargé avant le script de la page");
    }

    @Test
    @DisplayName("CSS : classes du calendrier dans la feuille de l'app (la landing les réutilise) ; sens porté aussi par une forme (hachuré, ✕)")
    void styles() throws Exception {
        String css = resource("/static/assets/app/css/tradeio.css");
        for (String needed : new String[] {".cal {", ".cal .split", "repeating-linear-gradient(135deg", ".cal-leg"}) {
            assertTrue(css.contains(needed), "manquant dans tradeio.css : " + needed);
        }
        assertFalse(resource("/static/assets/app/css/public.css").contains(".pub-cal"), "plus de doublon dans public.css");
        assertTrue(resource("/templates/home.html").contains("class=\"cal\""), "la maquette de la landing utilise les mêmes classes");
        assertTrue(js("page-home.js").contains("'✕'"), "case bloquée : glyphe en plus de la couleur");
    }

    @Test
    @DisplayName("Aucune API DOM d'injection HTML dans le widget ni dans le cœur partagé")
    void noHtmlInjection() throws Exception {
        for (String file : new String[] {"page-home.js", "journal-core.js", "page-journal.js"}) {
            String js = js(file);
            for (String forbidden : new String[] {"innerHTML", "outerHTML", "insertAdjacentHTML", "document.write", "eval("}) {
                assertFalse(js.contains(forbidden), file + " : " + forbidden);
            }
        }
    }
}
