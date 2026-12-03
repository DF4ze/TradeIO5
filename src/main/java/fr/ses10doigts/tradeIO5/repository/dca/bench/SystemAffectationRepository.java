package fr.ses10doigts.tradeIO5.repository.dca.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.SystemAffectation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SystemAffectationRepository extends JpaRepository<SystemAffectation, Long> {

    Optional<SystemAffectation> findByAssetSymbol(String assetSymbol);
}
