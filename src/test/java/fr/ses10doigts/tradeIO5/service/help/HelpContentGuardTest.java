package fr.ses10doigts.tradeIO5.service.help;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Garde de la source unique {@code docs/user/} : toute page a un en-tête valide, les id sont uniques, chaque page publique passe
 * les contrôles de contenu (page Aide et MCP sont publics) et ses ancres {@code #id} existent. Un brouillon ne casse rien.
 */
class HelpContentGuardTest {

    private static final Path DIR = Path.of("docs", "user");
    private static final Pattern ANCHOR = Pattern.compile("\\]\\(#([^)\\s]*)");

    private static List<Path> files() throws IOException {
        try (Stream<Path> s = Files.list(DIR)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".md") && !p.getFileName().toString().equals("README.md")).sorted().toList();
        }
    }

    @Test
    void toutesLesPagesSontValidesEtLesIdUniques() throws IOException {
        Set<String> ids = new HashSet<>();
        for (Path file : files()) {
            HelpPage page = HelpParser.parse(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8));
            assertTrue(ids.add(page.id()), "id en double : " + page.id());
        }
        assertTrue(ids.contains("demarrer"), "la page « Comment démarrer ? » (id demarrer) est obligatoire");
    }

    @Test
    void aQuoiCaSertEstLaPremierePage() throws IOException {
        for (Path file : files()) {
            HelpPage page = HelpParser.parse(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8));
            if (page.id().equals("a-quoi-ca-sert")) {
                assertEquals(1, page.ordre());
            }
            if (!page.id().equals("a-quoi-ca-sert")) {
                assertTrue(page.ordre() > 1, "seule « À quoi ça sert ? » peut avoir l'ordre 1 : " + page.id());
            }
        }
    }

    @Test
    void ancresInternesResolues() throws IOException {
        Set<String> ids = new HashSet<>();
        for (Path file : files()) {
            ids.add(HelpParser.parse(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8)).id());
        }
        for (Path file : files()) {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            var m = ANCHOR.matcher(content);
            while (m.find()) {
                assertTrue(ids.contains(m.group(1)), file.getFileName() + " : ancre inconnue #" + m.group(1));
            }
        }
    }
}
