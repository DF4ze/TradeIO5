package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.service.macro.MacroHistoryService;
import fr.ses10doigts.tradeIO5.service.macro.MacroLiquidityService;
import fr.ses10doigts.tradeIO5.service.macro.MacroSnapshotService;
import fr.ses10doigts.tradeIO5.service.macro.MacroVideoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;

import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

/** Rassemble les données (chacune déjà en cache dans son service) et applique les règles. */
@Service
@RequiredArgsConstructor
@Slf4j
public class MarketInsightService {

    private final MacroSnapshotService snapshotService;
    private final MacroHistoryService historyService;
    private final MacroLiquidityService liquidityService;
    private final MacroVideoService videoService;

    public MarketAssessment assess() {
        return MarketInsightRules.assess(new MarketInsightRules.Inputs(Instant.now(),
                read("indicateurs", snapshotService::snapshot),
                read("historique", historyService::history),
                read("carnet", liquidityService::liquidity),
                read("synthèse vidéos", videoService::synthesis),
                read("vidéos", videoService::latest)));
    }

    /** Jauge macro recalculée sur un an (rejouable, sans stockage). */
    public List<DailyPoint> macroHistory() {
        return MarketGauges.macroHistory(read("historique", historyService::history));
    }

    /** Une source en panne retire son bloc de la note sans bloquer les autres. */
    private <T> T read(String name, Supplier<T> source) {
        try {
            return source.get();
        } catch (RuntimeException e) {
            // message non logué : il peut contenir une URL avec clé
            log.warn("Lecture du marché : {} indisponible ({})", name, e.getClass().getSimpleName());
            return null;
        }
    }
}
