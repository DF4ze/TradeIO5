package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.admin.AdminAction;
import fr.ses10doigts.tradeIO5.model.entity.admin.AdminActionOutcome;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.AssetAffectation;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BasePresetRole;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PresetOrigin;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLivePresetEventType;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PresetRegime;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowPreset;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.SystemAffectation;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.TrendPreset;
import fr.ses10doigts.tradeIO5.repository.dca.bench.AssetAffectationRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveEngineStateRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowPresetRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.SystemAffectationRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.TrendPresetRepository;
import fr.ses10doigts.tradeIO5.service.admin.AdminActionLogService;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Affectation Système globale (ADMIN) : un nom + un Trend + un Rainbow Up + un Rainbow Down par actif, tous presets SYSTEM. L'écriture est
 * propagée <b>en place</b> à l'instance Système de chaque utilisateur (ids, liens et runs conservés) ; si le trio change, l'état moteur de chacun
 * est purgé (rejeu à la prochaine passe) et un événement LIVE_SWITCH est enregistré ; un renommage seul ne touche pas au moteur. Sans définition,
 * l'Affectation Système d'un actif reste celle des presets de base ({@link AssetAffectationService#ensureAffectations}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SystemAffectationService {

    /** Cible du journal admin ({@link AdminAction#PRESET}) : {@code system-affectation:<actif>}. */
    public static final String TARGET_PREFIX = "system-affectation:";

    private final SystemAffectationRepository definitions;
    private final AssetAffectationRepository affectations;
    private final TrendPresetRepository trendRepository;
    private final RainbowPresetRepository rainbowRepository;
    private final RainbowLiveEngineStateRepository stateRepository;
    private final RainbowLiveBindingRepository bindingRepository;
    private final RainbowLivePresetEventService eventService;
    private final AdminActionLogService journal;
    private final DomainClock clock;

    /** Affectation Système effective d'un actif (trio éventuellement nul si ni définition ni presets de base) et son impact. */
    public record Entry(String asset, String name, TrendPreset trend, RainbowPreset up, RainbowPreset down, boolean defined, int users,
                        int activeLinks, String updatedBy, java.time.Instant updatedAt) {
    }

    /** Presets SYSTEM de l'actif proposés pour composer le trio. */
    public record Candidates(List<TrendPreset> trends, List<RainbowPreset> rainbows) {
    }

    @Transactional(readOnly = true)
    public List<Entry> list() {
        TreeSet<String> assets = new TreeSet<>(trendRepository.findBaseAssets());
        assets.addAll(affectations.findSystemAssets());
        definitions.findAll().forEach(d -> assets.add(d.getAssetSymbol()));
        return assets.stream().map(this::entry).toList();
    }

    @Transactional(readOnly = true)
    public Entry entry(String asset) {
        List<AssetAffectation> rows = affectations.findByAssetSymbolAndSystemTrue(asset);
        int users = rows.size();
        int links = (int) rows.stream().filter(bindingRepository::existsByAffectationAndArchivedAtIsNull).count();
        SystemAffectation def = definitions.findByAssetSymbol(asset).orElse(null);
        if (def != null) {
            return new Entry(asset, def.getName(), def.getTrendPreset(), def.getRainbowUp(), def.getRainbowDown(), true, users, links,
                    def.getUpdatedBy(), def.getUpdatedAt());
        }
        return new Entry(asset, AssetAffectationService.systemName(asset), trendRepository.findByAssetSymbolAndBaseRole(asset, BasePresetRole.TREND).orElse(null),
                rainbowRepository.findByAssetSymbolAndBaseRole(asset, BasePresetRole.RAINBOW_BULL).orElse(null),
                rainbowRepository.findByAssetSymbolAndBaseRole(asset, BasePresetRole.RAINBOW_BEAR).orElse(null), false, users, links, null, null);
    }

    @Transactional(readOnly = true)
    public Candidates candidates(String asset) {
        return new Candidates(trendRepository.findByAssetSymbolAndOrigin(asset, PresetOrigin.SYSTEM).stream()
                .sorted(java.util.Comparator.comparing(TrendPreset::getName)).toList(),
                rainbowRepository.findByAssetSymbolAndOrigin(asset, PresetOrigin.SYSTEM).stream()
                        .sorted(java.util.Comparator.comparing(RainbowPreset::getName)).toList());
    }

    /**
     * Définit (ou remplace) l'Affectation Système de l'actif et la propage à tous les utilisateurs. Refus (400) : nom vide ou > 64, preset
     * inconnu / d'un autre actif / non SYSTEM ; (409) : nom déjà porté par une Affectation utilisateur de l'actif.
     */
    @Transactional
    public Entry update(String asset, String name, Long trendId, Long upId, Long downId, String actor) {
        Entry before = entry(asset);
        try {
            Entry after = apply(asset, name, trendId, upId, downId, actor);
            journal.record(actor, AdminAction.PRESET, TARGET_PREFIX + asset, AdminActionLogService.payload("action", "update", "asset", asset,
                    "before", view(before), "after", view(after), "users", after.users(), "activeLinks", after.activeLinks()), AdminActionOutcome.OK);
            return after;
        } catch (RuntimeException e) {
            journal.record(actor, AdminAction.PRESET, TARGET_PREFIX + asset, AdminActionLogService.payload("action", "update", "asset", asset,
                    "error", e.getClass().getSimpleName()), e instanceof IllegalArgumentException || e instanceof AffectationRuleException
                    ? AdminActionOutcome.REFUSED : AdminActionOutcome.ERROR);
            throw e;
        }
    }

    private Entry apply(String asset, String name, Long trendId, Long upId, Long downId, String actor) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty() || clean.length() > 64) {
            throw new IllegalArgumentException("Nom d'Affectation obligatoire (1 à 64 caractères)");
        }
        TrendPreset trend = trendRepository.findById(required("Trend", trendId))
                .orElseThrow(() -> new IllegalArgumentException("Preset Trend introuvable : " + trendId));
        RainbowPreset up = rainbowRepository.findById(required("Rainbow Up", upId))
                .orElseThrow(() -> new IllegalArgumentException("Preset Rainbow introuvable : " + upId));
        RainbowPreset down = rainbowRepository.findById(required("Rainbow Down", downId))
                .orElseThrow(() -> new IllegalArgumentException("Preset Rainbow introuvable : " + downId));
        requireSystem(asset, trend.getAssetSymbol(), trend.getOrigin(), "Trend " + trend.getName());
        requireSystem(asset, up.getAssetSymbol(), up.getOrigin(), "Rainbow " + up.getName());
        requireSystem(asset, down.getAssetSymbol(), down.getOrigin(), "Rainbow " + down.getName());
        PresetRegime.requireSlot(up, PresetRegime.UP, "Rainbow UP");
        PresetRegime.requireSlot(down, PresetRegime.DOWN, "Rainbow DOWN");
        if (affectations.existsByAssetSymbolAndSystemFalseAndNameIgnoreCase(asset, clean)) {
            throw new AffectationRuleException(AffectationRuleException.Reason.NAME_TAKEN,
                    "Le nom « " + clean + " » est déjà porté par une Affectation utilisateur sur " + asset);
        }
        SystemAffectation def = definitions.findByAssetSymbol(asset).orElseGet(() -> SystemAffectation.builder().assetSymbol(asset).build());
        def.setName(clean);
        def.setTrendPreset(trend);
        def.setRainbowUp(up);
        def.setRainbowDown(down);
        def.setUpdatedBy(actor);
        def.setUpdatedAt(clock.now());
        definitions.save(def);

        int reset = 0;
        for (AssetAffectation row : affectations.findByAssetSymbolAndSystemTrue(asset)) {
            String beforeLabel = row.displayName();
            boolean same = row.isComplete() && row.getTrendPreset().getId().equals(trend.getId()) && row.getRainbowUp().getId().equals(up.getId())
                    && row.getRainbowDown().getId().equals(down.getId());
            row.setName(clean);
            row.setTrendPreset(trend);
            row.setRainbowUp(up);
            row.setRainbowDown(down);
            row.setUpdatedAt(clock.now());
            affectations.save(row);
            if (!same) {
                stateRepository.deleteByAffectation(row);
                eventService.record(row.getUser(), asset, RainbowLivePresetEventType.LIVE_SWITCH, beforeLabel, row,
                        "Affectation Système modifiée par l'administrateur : moteur réinitialisé");
                reset++;
            }
        }
        log.info("Affectation Système {} modifiée par {} : nom={} trend={} up={} down={}, {} moteur(s) réinitialisé(s)", asset, actor, clean,
                trend.getId(), up.getId(), down.getId(), reset);
        return entry(asset);
    }

    private static Long required(String label, Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Preset " + label + " obligatoire");
        }
        return id;
    }

    private static void requireSystem(String asset, String presetAsset, PresetOrigin origin, String label) {
        if (!asset.equals(presetAsset)) {
            throw new IllegalArgumentException("Le preset " + label + " est sur " + presetAsset + ", pas sur " + asset);
        }
        if (origin != PresetOrigin.SYSTEM) {
            throw new IllegalArgumentException("Le preset " + label + " n'est pas un preset système : une Affectation Système ne peut pas en dépendre");
        }
    }

    private static Map<String, Object> view(Entry e) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("name", e.name());
        view.put("trend", e.trend() == null ? null : e.trend().getName());
        view.put("up", e.up() == null ? null : e.up().getName());
        view.put("down", e.down() == null ? null : e.down().getName());
        return view;
    }
}
