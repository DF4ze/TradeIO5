package fr.ses10doigts.tradeIO5.repository.dca.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.BasePresetRole;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.TrendPreset;

import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface TrendPresetRepository extends ExpertPresetRepository<TrendPreset> {

    Optional<TrendPreset> findByAssetSymbolAndBaseRole(String assetSymbol, BasePresetRole baseRole);

    /** Actifs ayant un preset de base (donc une Affectation Système possible). */
    @Query("select distinct t.assetSymbol from TrendPreset t where t.baseRole is not null")
    List<String> findBaseAssets();
}
