package fr.ses10doigts.tradeIO5.repository.market;

import fr.ses10doigts.tradeIO5.model.entity.market.MarketBriefEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MarketBriefRepository extends JpaRepository<MarketBriefEntity, Long> {

    Optional<MarketBriefEntity> findFirstByOrderByCreatedAtDesc();
}
