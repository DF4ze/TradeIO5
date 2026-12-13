package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.macro.MacroOwnHistoryService;
import fr.ses10doigts.tradeIO5.service.macro.MacroLiquidityService;
import fr.ses10doigts.tradeIO5.service.macro.MacroHistoryService;
import fr.ses10doigts.tradeIO5.service.macro.MacroSnapshotService;
import fr.ses10doigts.tradeIO5.service.macro.MacroVideoService;
import fr.ses10doigts.tradeIO5.service.macro.MediaHistoryService;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Indicateurs macro, évènements et historique, pour le widget d'accueil et la page Macro. */
@RestController
@RequestMapping("/api/macro")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class MacroController {

    private final MacroSnapshotService snapshotService;

    private final MacroHistoryService historyService;

    private final MacroVideoService videoService;

    private final MediaHistoryService mediaHistoryService;

    private final MacroLiquidityService liquidityService;

    private final MacroOwnHistoryService ownHistoryService;

    @GetMapping("/liquidity/history")
    public MacroOwnHistoryService.Walls liquidityHistory() {
        return ownHistoryService.walls();
    }

    @GetMapping("/liquidity")
    public MacroLiquidityService.Liquidity liquidity() {
        return liquidityService.liquidity();
    }

    @GetMapping("/videos")
    public List<MacroVideoService.Video> videos() {
        return videoService.latest();
    }

    @GetMapping("/views")
    public List<MacroVideoService.SymbolViews> views() {
        return videoService.synthesis();
    }

    @GetMapping("/summary")
    public MacroVideoService.Digest summary() {
        return videoService.globalSummary();
    }

    @GetMapping("/video-history")
    public MediaHistoryService.History videoHistory(@RequestParam(defaultValue = "90") int days) {
        return mediaHistoryService.history(days);
    }

    @GetMapping("/history")
    public MacroHistoryService.History history() {
        return historyService.history();
    }

    @GetMapping
    public MacroSnapshotService.Snapshot snapshot() {
        return snapshotService.snapshot();
    }
}
