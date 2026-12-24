package fr.ses10doigts.tradeIO5.service.execution.run;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.AssetAffectation;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowAtrConfig;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowPreset;
import fr.ses10doigts.tradeIO5.service.market.instrument.ExecutionDefaults;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Plus gros achat DCA que la configuration jouée peut produire : {@code base × multiplicateur de zone max × facteur ATH max ×
 * produit de modulation max + carry}, plus une marge d'arrondi. Un ordre au-dessus signale un bug. Ne voit pas une erreur sur ses
 * entrées (base, preset) : c'est le rôle du plafond fixe admin.
 */
public final class BuyCeiling {

    private BuyCeiling() {
    }

    /** Configurations qui peuvent produire un ordre : celle du run (jeu DOWN) et les presets Bull / Bear du lien. */
    public static List<RainbowAtrConfig> playedConfigs(AssetAffectation affectation, RainbowAtrConfig dayConfig) {
        return Stream.of(dayConfig, configOf(affectation.getRainbowUp()), configOf(affectation.getRainbowDown()))
                .filter(Objects::nonNull).toList();
    }

    private static RainbowAtrConfig configOf(RainbowPreset preset) {
        return preset == null ? null : preset.getConfig();
    }

    /** Maximum sur les configurations jouables ; {@code linkBase} (surcharge du lien) remplace la base du preset si renseignée. */
    public static BigDecimal of(List<RainbowAtrConfig> configs, BigDecimal linkBase, double modulationProductMax, BigDecimal carryIn) {
        return configs.stream()
                .map(c -> of(c, linkBase != null ? linkBase : BigDecimal.valueOf(c.getBaseAmount()), modulationProductMax, carryIn))
                .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
    }

    private static BigDecimal of(RainbowAtrConfig config, BigDecimal base, double modulationProductMax, BigDecimal carryIn) {
        double zone = Math.max(Math.max(config.getMultX2(), config.getMultX1()), Math.max(config.getMultX0_5(), config.getMultTriggered()));
        double ath = config.isAthOn() ? Math.max(config.getAthBuyMin(), config.getAthBuyMax()) : 1.0;
        BigDecimal max = base.multiply(BigDecimal.valueOf(zone)).multiply(BigDecimal.valueOf(ath))
                .multiply(BigDecimal.valueOf(Math.max(1.0, modulationProductMax)));
        return (carryIn == null ? max : max.add(carryIn)).multiply(ExecutionDefaults.BUY_CEILING_TOLERANCE);
    }
}
