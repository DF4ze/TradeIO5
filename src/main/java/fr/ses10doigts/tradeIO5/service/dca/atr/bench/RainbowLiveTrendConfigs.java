package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveDtos.ConfigDto;
import fr.ses10doigts.tradeIO5.model.dto.dca.bench.RainbowLiveDtos.TrendConfigDto;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrParamSet;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrPresets;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowSetSelector.RangeMapping;
import fr.ses10doigts.tradeIO5.service.tree.trend.TrendMixCalculator;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Réglages Trend + jeux Rainbow : défauts du code, (dé)sérialisation JSON, normalisation (parties
 * absentes ⇒ défauts) et validation. Fonctions pures, sans état.
 */
public final class RainbowLiveTrendConfigs {

    private static final ObjectMapper JSON = new ObjectMapper();

    private RainbowLiveTrendConfigs() {
    }

    /** Réglages résolus, prêts pour le moteur. */
    public record Resolved(TrendMixCalculator.Params trend, RangeMapping range, RainbowAtrParamSet bear,
                           RainbowAtrParamSet bull) {
        public RainbowAtrParamSet[] sets() {
            return new RainbowAtrParamSet[]{bear, bull};
        }
    }

    public static Resolved defaults(String asset) {
        List<RainbowAtrParamSet> bb = RainbowAtrPresets.bearBull(RainbowAtrPresets.hasPresets(asset) ? asset : RainbowLiveDefaultPresets.FALLBACK_ASSET);
        return new Resolved(TrendMixCalculator.Params.defaults(), RangeMapping.KEEP_PREVIOUS,
                bb.get(RainbowAtrPresets.BEAR), bb.get(RainbowAtrPresets.BULL));
    }

    public static String toJson(TrendConfigDto dto) {
        try {
            return JSON.writeValueAsString(dto);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Forme canonique pour l'empreinte de config : un jeu sans option de switch donne le JSON d'avant leur ajout (les
     * états moteur persistés restent valides).
     */
    static String toHashJson(TrendConfigDto dto) {
        // Réglages ajoutés après coup et laissés à leur défaut : retirés pour ne pas changer l'empreinte historique.
        // Bande symétrique : forme d'avant la suppression du type MIX, les états moteur persistés restent valides.
        TrendMixCalculator.Params t = dto.trend();
        String json = toJson(dto);
        if (t.type() == TrendMixCalculator.Type.MIX_ASYMMETRIC && t.bearK() == t.atrMultiplier()
                && t.bullK() == t.atrMultiplier()) {
            json = json.replace("\"type\":\"MIX_ASYMMETRIC\",\"bearMultiplier\":" + t.bearMultiplier()
                    + ",\"bullMultiplier\":" + t.bullMultiplier(), "\"type\":\"MIX\"");
        }
        return json
                .replaceAll(",\"bullSwitchRebuyModulated\":false,\"bullSwitchRebuyVariationPct\":[0-9.E]+", "")
                .replace(",\"confirmSmaBull\":1,\"confirmSmaBear\":1}", "}")
                .replace(",\"type\":\"MIX\",\"confirmBull\":1,\"confirmBear\":1}", "}")
                .replace(",\"sellAllOnBearSwitch\":false,\"bearSwitchCooldownDays\":0,\"bullSwitchRebuyCashPct\":0.0", "");
    }

    public static TrendConfigDto fromJson(String json) {
        try {
            return JSON.readValue(json, TrendConfigDto.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Réglages Trend Mix illisibles : " + e.getMessage(), e);
        }
    }

    public static TrendConfigDto toDto(Resolved r) {
        return new TrendConfigDto(r.trend(), r.range().name(),
                new ConfigDto(r.bear().tuning(), r.bear().globals()),
                new ConfigDto(r.bull().tuning(), r.bull().globals()));
    }

    /** Parties absentes ⇒ défauts de l'actif, puis validation (IllegalArgumentException). */
    public static Resolved normalize(String asset, TrendConfigDto dto) {
        Resolved d = defaults(asset);
        if (dto == null) {
            return d;
        }
        RangeMapping range = dto.rangeMapping() == null ? d.range() : parseRange(dto.rangeMapping());
        Resolved r = new Resolved(dto.trend() == null ? d.trend() : dto.trend(), range,
                set(d.bear().name(), dto.bear(), d.bear()), set(d.bull().name(), dto.bull(), d.bull()));
        validate(r);
        return r;
    }

    public static void validate(Resolved r) {
        Map<String, String> trendErrors = trendErrors(r.trend());
        if (!trendErrors.isEmpty()) {
            throw new IllegalArgumentException("Trend : " + String.join(", ", trendErrors.values()));
        }
        for (RainbowAtrParamSet s : r.sets()) {
            if (s.tuning() == null || !s.tuning().isValid()) {
                throw new IllegalArgumentException("Jeu " + s.name() + " : tuning invalide");
            }
            if (s.globals() == null || s.globals().baseAmount() <= 0) {
                throw new IllegalArgumentException("Jeu " + s.name() + " : baseAmount doit être > 0");
            }
        }
    }

    /** Règles de validité du Trend Mix par paramètre : nom du paramètre -> message ; vide ⇒ valide. */
    public static Map<String, String> trendErrors(TrendMixCalculator.Params p) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (!(p.shortWindow() >= 2)) {
            errors.put("shortWindow", "fenêtre courte ≥ 2");
        }
        if (!(p.mediumWindow() >= 2)) {
            errors.put("mediumWindow", "fenêtre moyenne ≥ 2");
        }
        if (!(p.longWindow() >= 2)) {
            errors.put("longWindow", "fenêtre longue ≥ 2");
        }
        if (!(p.slopeScale() > 0 && Double.isFinite(p.slopeScale()))) {
            errors.put("slopeScale", "slopeScale > 0");
        }
        if (!(p.enter() > 0 && Double.isFinite(p.enter()))) {
            errors.put("enter", "seuil d'entrée > 0");
        }
        if (!(p.exit() >= 0 && p.exit() <= p.enter())) {
            errors.put("exit", "0 ≤ seuil de sortie ≤ seuil d'entrée");
        }
        if (!(p.confirm() >= 1)) {
            errors.put("confirm", "confirmation ≥ 1");
        }
        if (!(p.smaPeriod() >= 2)) {
            errors.put("smaPeriod", "période SMA ≥ 2");
        }
        if (!(p.atrPeriod() >= 1)) {
            errors.put("atrPeriod", "période ATR ≥ 1");
        }
        if (!(p.atrMultiplier() >= 0 && Double.isFinite(p.atrMultiplier()))) {
            errors.put("atrMultiplier", "multiplicateur ATR ≥ 0");
        }
        if (p.type() != TrendMixCalculator.Type.REGRESSION_ONLY) {
            if (p.bearMultiplier() == null || !(p.bearMultiplier() >= 0 && Double.isFinite(p.bearMultiplier()))) {
                errors.put("bearMultiplier", "seuil ATR vers Bear obligatoire, ≥ 0");
            }
            if (p.bullMultiplier() == null || !(p.bullMultiplier() >= 0 && Double.isFinite(p.bullMultiplier()))) {
                errors.put("bullMultiplier", "seuil ATR vers Bull obligatoire, ≥ 0");
            }
        }
        if (!(p.confirmBull() >= 1)) {
            errors.put("confirmBull", "clôtures pour passer Bull ≥ 1");
        }
        if (!(p.confirmBear() >= 1)) {
            errors.put("confirmBear", "clôtures pour passer Bear ≥ 1");
        }
        if (!(p.confirmSmaBull() >= 1)) {
            errors.put("confirmSmaBull", "clôtures SMA pour passer Bull ≥ 1");
        }
        if (!(p.confirmSmaBear() >= 1)) {
            errors.put("confirmSmaBear", "clôtures SMA pour passer Bear ≥ 1");
        }
        TrendMixCalculator.SmaSet b = p.bull();
        if (b != null) {
            if (b.smaPeriod() < 2) {
                errors.put("bull.smaPeriod", "période SMA Bull ≥ 2");
            }
            if (b.atrPeriod() < 1) {
                errors.put("bull.atrPeriod", "période ATR Bull ≥ 1");
            }
            if (!(b.bearMultiplier() >= 0 && Double.isFinite(b.bearMultiplier()))) {
                errors.put("bull.bearMultiplier", "seuil ATR vers Bear (jeu Bull) ≥ 0");
            }
            if (!(b.bullMultiplier() >= 0 && Double.isFinite(b.bullMultiplier()))) {
                errors.put("bull.bullMultiplier", "seuil ATR vers Bull (jeu Bull) ≥ 0");
            }
            if (b.confirmSmaBull() < 1) {
                errors.put("bull.confirmSmaBull", "clôtures SMA pour passer Bull (jeu Bull) ≥ 1");
            }
            if (b.confirmSmaBear() < 1) {
                errors.put("bull.confirmSmaBear", "clôtures SMA pour passer Bear (jeu Bull) ≥ 1");
            }
        }
        return errors;
    }

    private static RangeMapping parseRange(String s) {
        try {
            return RangeMapping.valueOf(s);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("rangeMapping invalide : " + s);
        }
    }

    private static RainbowAtrParamSet set(String name, ConfigDto c, RainbowAtrParamSet fallback) {
        return c == null ? fallback : new RainbowAtrParamSet(name,
                c.tuning() == null ? fallback.tuning() : c.tuning(),
                c.globals() == null ? fallback.globals() : c.globals());
    }
}
