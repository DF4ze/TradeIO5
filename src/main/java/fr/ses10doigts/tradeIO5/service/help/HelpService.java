package fr.ses10doigts.tradeIO5.service.help;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Source unique de l'aide utilisateur : seul lecteur de {@code help/*.md} (copie de {@code docs/user/} faite au build). La page
 * Aide ({@code /api/help}) et les tools MCP ({@code list_help}, {@code get_help}) passent tous par ici. Seules les pages
 * {@code public: true} et valides sont servies ; une page invalide est écartée et journalisée.
 */
@Slf4j
@Service
public class HelpService {

    private final List<HelpPage> pages;

    @Autowired
    public HelpService() {
        this(loadClasspath());
    }

    HelpService(List<HelpPage> loaded) {
        this.pages = loaded.stream().filter(HelpPage::isPublic).sorted(Comparator.comparingInt(HelpPage::ordre)).toList();
        log.info("📖 Aide utilisateur : {} page(s) publique(s)", pages.size());
    }

    /** Pages publiques, dans l'ordre du sommaire. */
    public List<HelpPage> list() {
        return pages;
    }

    public Optional<HelpPage> find(String id) {
        return pages.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    private static List<HelpPage> loadClasspath() {
        List<HelpPage> loaded = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        try {
            for (Resource resource : new PathMatchingResourcePatternResolver().getResources("classpath*:help/*.md")) {
                String name = resource.getFilename();
                try {
                    HelpPage page = HelpParser.parse(name, new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
                    if (ids.add(page.id())) {
                        loaded.add(page);
                    } else {
                        log.error("❌ Aide : id '{}' en double ({}), page ignorée", page.id(), name);
                    }
                } catch (IllegalArgumentException e) {
                    log.error("❌ Aide : page ignorée : {}", e.getMessage());
                }
            }
        } catch (IOException e) {
            log.error("❌ Aide : lecture de help/ impossible", e);
        }
        return loaded;
    }
}
