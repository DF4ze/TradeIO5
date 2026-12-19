package fr.ses10doigts.tradeIO5.service.help;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Lecture et contrôle d'une page {@code docs/user/*.md} : en-tête {@code clé: valeur} puis markdown. Une page publique ne passe
 * que si son contenu est sûr à servir tel quel (page Aide et MCP) : pas de HTML brut, liens limités aux ancres de l'aide et à
 * https, aucun terme interne (formules, seuils, calibrage).
 */
public final class HelpParser {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,40}");
    private static final Pattern RAW_HTML = Pattern.compile("<[a-zA-Z/!]");
    private static final Pattern LINK = Pattern.compile("\\]\\(([^)\\s]*)");
    /** Termes qui trahiraient du contenu interne : la page Aide et le MCP sont publics. */
    static final List<String> FORBIDDEN = List.of("formule", "seuil", "calibr", "multiplicateur", "hardcap", "docs/", "preset");

    private HelpParser() {
    }

    /**
     * @throws IllegalArgumentException en-tête incomplet ou invalide, ou (page publique) contenu interdit
     */
    public static HelpPage parse(String fileName, String content) {
        String text = content.replace("\r\n", "\n");
        if (!text.startsWith("---\n")) {
            throw new IllegalArgumentException(fileName + " : en-tête absent");
        }
        int end = text.indexOf("\n---\n", 3);
        if (end < 0) {
            throw new IllegalArgumentException(fileName + " : en-tête non fermé");
        }
        Map<String, String> head = new LinkedHashMap<>();
        for (String line : text.substring(4, end).split("\n")) {
            int colon = line.indexOf(':');
            if (colon > 0) {
                head.put(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
            }
        }
        String id = required(fileName, head, "id");
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException(fileName + " : id invalide '" + id + "'");
        }
        int ordre;
        try {
            ordre = Integer.parseInt(required(fileName, head, "ordre"));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(fileName + " : ordre non numérique");
        }
        String isPublic = required(fileName, head, "public");
        if (!"true".equals(isPublic) && !"false".equals(isPublic)) {
            throw new IllegalArgumentException(fileName + " : public doit valoir true ou false");
        }
        HelpPage page = new HelpPage(id, required(fileName, head, "titre"), required(fileName, head, "groupe"), ordre,
                required(fileName, head, "résumé"), "true".equals(isPublic), text.substring(end + 5).strip());
        if (page.isPublic()) {
            checkContent(fileName, page);
        }
        return page;
    }

    private static String required(String fileName, Map<String, String> head, String key) {
        String value = head.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fileName + " : clé '" + key + "' absente");
        }
        return value;
    }

    private static void checkContent(String fileName, HelpPage page) {
        String md = page.markdown();
        if (RAW_HTML.matcher(md).find()) {
            throw new IllegalArgumentException(fileName + " : HTML brut interdit");
        }
        var links = LINK.matcher(md);
        while (links.find()) {
            String target = links.group(1);
            if (!target.startsWith("#") && !target.startsWith("https://")) {
                throw new IllegalArgumentException(fileName + " : lien interdit '" + target + "' (ancre #id ou https seulement)");
            }
        }
        String lower = (page.titre() + " " + page.resume() + " " + md).toLowerCase();
        for (String word : FORBIDDEN) {
            if (lower.contains(word)) {
                throw new IllegalArgumentException(fileName + " : terme interdit '" + word + "'");
            }
        }
    }
}
