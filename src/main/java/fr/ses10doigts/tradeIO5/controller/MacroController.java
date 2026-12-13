package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.macro.MacroSnapshotService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Indicateurs macro et prochains évènements, pour le widget d'accueil. */
@RestController
@RequestMapping("/api/macro")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class MacroController {

    private final MacroSnapshotService snapshotService;

    @GetMapping
    public MacroSnapshotService.Snapshot snapshot() {
        return snapshotService.snapshot();
    }
}
