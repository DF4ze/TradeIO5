package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.calibration.ConsolidationZoneService;
import fr.ses10doigts.tradeIO5.service.calibration.dto.CalibrationZonesResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint de diagnostic/visualisation pour {@code tools/calibration/zone_view_v2.html} :
 * recalcule les zones "consolidation" + régime ADX à la demande (bougies D1 fraîches + détection
 * live), au lieu du snapshot statique généré une fois par {@code export_zones_v2.py}.
 * <p>
 * Outil de calibration local, sans authentification : actif hors profil {@code prod} uniquement
 * ({@code @Profile("!prod")}), pour ne pas offrir de calcul public à la demande. CORS ouvert aux
 * seules origines locales (la page est ouverte en {@code file://} ou depuis un autre port).
 */
@Profile("!prod")
@RestController
@RequestMapping("/api/calibration")
@CrossOrigin(origins = "null", originPatterns = { "http://localhost:*", "http://127.0.0.1:*" })
public class CalibrationController {

    private final ConsolidationZoneService consolidationZoneService;

    public CalibrationController(ConsolidationZoneService consolidationZoneService) {
        this.consolidationZoneService = consolidationZoneService;
    }

    @GetMapping("/zones")
    public CalibrationZonesResponse getConsolidationZones(
            @RequestParam(defaultValue = "BTCUSDT") String symbol) {
        return consolidationZoneService.getZones(symbol);
    }
}
