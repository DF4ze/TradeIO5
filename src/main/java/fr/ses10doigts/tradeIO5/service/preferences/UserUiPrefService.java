package fr.ses10doigts.tradeIO5.service.preferences;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.ses10doigts.tradeIO5.model.entity.user.UserUiPref;
import fr.ses10doigts.tradeIO5.repository.UserUiPrefRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Préférences d'affichage synchronisées entre appareils, stockées en base (un JSON normalisé par utilisateur et par clé). Les clés sont en liste
 * blanche ; chaque valeur est validée puis <b>reconstruite</b> (seuls les champs connus sont conservés) avant d'être écrite. Valeur invalide =>
 * {@link IllegalArgumentException} (400), rien n'est écrit.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserUiPrefService {

    /** Clé de la disposition de l'accueil (widgets × taille). */
    public static final String HOME_LAYOUT = "home.layout";
    /** Clé « astuce tactile de l'accueil lue » ({@code {dismissed: true}}). */
    public static final String HOME_TOUCH_HINT = "home.touchHint";
    /** Clé des dates de départ du comptage de la fiche actif ({@code {starts: {"<bindingId>": "AAAA-MM-JJ"}}}). */
    public static final String ASSET_COUNTING_START = "asset.countingStart";
    static final int MAX_COUNTING_STARTS = 200;
    /** Identifiants de widgets de l'accueil : à tenir alignés avec le registre {@code WIDGETS} de {@code page-home.js}. */
    public static final Set<String> HOME_WIDGET_IDS = Set.of("patrimoine", "profits", "holdings", "exposure", "price", "transactions", "decisions", "journal", "cash",
            "freezone", "power", "bias", "carry", "fees", "macro",
            "weather", "watch", "walls", "derivatives", "opinions");
    static final Set<String> HOME_SIZES = Set.of("S", "M", "L");
    static final int HOME_MAX_WIDGETS = 30;
    static final int MAX_PARAMS = 8;
    static final int MAX_PARAM_VALUE = 32;
    static final int MAX_JSON_CHARS = 8192;
    private static final Pattern PARAM_KEY = Pattern.compile("^[a-zA-Z]{1,24}$");

    private final UserUiPrefRepository repository;
    private final ObjectMapper mapper;

    @Transactional(readOnly = true)
    public Optional<JsonNode> get(User user, String key) {
        requireKnown(key);
        return repository.findByUserAndPrefKey(user, key).map(p -> parse(p.getValueJson()));
    }

    /** Valide, normalise puis enregistre (remplace la valeur précédente). Renvoie la valeur normalisée. */
    @Transactional
    public JsonNode put(User user, String key, JsonNode value) {
        requireKnown(key);
        JsonNode normalized = HOME_LAYOUT.equals(key) ? normalizeHomeLayout(value)
                : ASSET_COUNTING_START.equals(key) ? normalizeCountingStart(value) : normalizeTouchHint(value);
        String json = write(normalized);
        if (json.length() > MAX_JSON_CHARS) throw new IllegalArgumentException("Préférence trop volumineuse (" + MAX_JSON_CHARS + " caractères au plus)");
        UserUiPref pref = repository.findByUserAndPrefKey(user, key)
                .orElseGet(() -> UserUiPref.builder().user(user).prefKey(key).build());
        pref.setValueJson(json);
        pref.setUpdatedAt(Instant.now());
        repository.save(pref);
        log.info("Préférence {} enregistrée pour {}", key, user.getUsername());
        return normalized;
    }

    @Transactional
    public void delete(User user, String key) {
        requireKnown(key);
        long n = repository.deleteByUserAndPrefKey(user, key);
        if (n > 0) log.info("Préférence {} supprimée pour {}", key, user.getUsername());
    }

    private static void requireKnown(String key) {
        if (!HOME_LAYOUT.equals(key) && !HOME_TOUCH_HINT.equals(key) && !ASSET_COUNTING_START.equals(key)) throw new IllegalArgumentException("Préférence inconnue : " + key);
    }

    private ObjectNode normalizeTouchHint(JsonNode value) {
        if (value == null || !value.path("dismissed").isBoolean()) throw new IllegalArgumentException("Astuce invalide : {dismissed: booléen} attendu");
        return mapper.createObjectNode().put("dismissed", value.path("dismissed").asBoolean());
    }

    private ObjectNode normalizeCountingStart(JsonNode value) {
        if (value == null || !value.path("starts").isObject() || value.path("starts").size() > MAX_COUNTING_STARTS) {
            throw new IllegalArgumentException("Dates de départ invalides : {starts: {lien: AAAA-MM-JJ}} attendu");
        }
        ObjectNode out = mapper.createObjectNode();
        ObjectNode starts = out.putObject("starts");
        value.path("starts").fields().forEachRemaining(e -> {
            if (!e.getKey().matches("\\d{1,18}") || !e.getValue().isTextual()) {
                throw new IllegalArgumentException("Date de départ invalide pour le lien " + e.getKey());
            }
            try {
                starts.put(e.getKey(), LocalDate.parse(e.getValue().asText()).toString());
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Date de départ invalide : " + e.getValue().asText(), ex);
            }
        });
        return out;
    }

    /** {@code {version:1, widgets:[{id, size, params?}]}} : ids connus, tailles S/M/L, sans doublon, ≤ 30 ; seuls les champs connus sont gardés. */
    ObjectNode normalizeHomeLayout(JsonNode value) {
        if (value == null || !value.isObject()) throw new IllegalArgumentException("Disposition invalide : objet attendu");
        if (!value.path("version").isInt() || value.path("version").asInt() != 1) throw new IllegalArgumentException("Disposition invalide : version 1 attendue");
        JsonNode widgets = value.path("widgets");
        if (!widgets.isArray()) throw new IllegalArgumentException("Disposition invalide : liste de widgets attendue");
        if (widgets.size() > HOME_MAX_WIDGETS) throw new IllegalArgumentException("Trop de widgets (" + HOME_MAX_WIDGETS + " au plus)");
        ObjectNode out = mapper.createObjectNode();
        out.put("version", 1);
        ArrayNode list = out.putArray("widgets");
        Set<String> seen = new HashSet<>();
        for (JsonNode w : widgets) {
            String id = w.path("id").isTextual() ? w.path("id").asText() : "";
            String size = w.path("size").isTextual() ? w.path("size").asText() : "";
            if (!HOME_WIDGET_IDS.contains(id)) throw new IllegalArgumentException("Widget inconnu : " + id);
            if (!HOME_SIZES.contains(size)) throw new IllegalArgumentException("Taille invalide pour " + id + " : " + size);
            if (!seen.add(id)) throw new IllegalArgumentException("Widget en double : " + id);
            ObjectNode entry = list.addObject();
            entry.put("id", id);
            entry.put("size", size);
            JsonNode params = w.get("params");
            if (params != null && !params.isNull()) copyParams(id, params, entry);
        }
        return out;
    }

    private static void copyParams(String id, JsonNode params, ObjectNode entry) {
        if (!params.isObject()) throw new IllegalArgumentException("Paramètres invalides pour " + id);
        if (params.size() > MAX_PARAMS) throw new IllegalArgumentException("Trop de paramètres pour " + id);
        ObjectNode out = entry.putObject("params");
        Iterator<Map.Entry<String, JsonNode>> it = params.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> e = it.next();
            JsonNode v = e.getValue();
            if (!PARAM_KEY.matcher(e.getKey()).matches()) throw new IllegalArgumentException("Nom de paramètre invalide pour " + id + " : " + e.getKey());
            if (v.isTextual() && v.asText().length() <= MAX_PARAM_VALUE) out.put(e.getKey(), v.asText());
            else if (v.isBoolean()) out.put(e.getKey(), v.asBoolean());
            else if (v.isNumber() && Double.isFinite(v.asDouble())) out.set(e.getKey(), v);
            else throw new IllegalArgumentException("Valeur de paramètre invalide pour " + id + "." + e.getKey());
        }
        if (out.isEmpty()) entry.remove("params");
    }

    private JsonNode parse(String json) {
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Préférence illisible en base", e);
        }
    }

    private String write(JsonNode node) {
        try {
            return mapper.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Préférence non sérialisable", e);
        }
    }
}
