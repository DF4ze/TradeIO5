package fr.ses10doigts.tradeIO5.configuration.initializer;

import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ExpertBasePresetService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Seed des presets système de base (1 Trend + 2 Rainbow par actif BTC / ETH / PAXG). Idempotent, ne modifie jamais
 * un preset existant.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(61)
public class ExpertBasePresetInitializer implements CommandLineRunner {

    private final ExpertBasePresetService service;

    @Override
    public void run(String... args) {
        log.debug("Presets de base Expert initialisés ({} créé(s)).", service.ensureBasePresets());
    }
}
