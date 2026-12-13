package fr.ses10doigts.tradeIO5.repository.market;

import fr.ses10doigts.tradeIO5.model.entity.market.MarketReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MarketReportRepository extends JpaRepository<MarketReportEntity, Long> {

    Optional<MarketReportEntity> findByDay(LocalDate day);

    Optional<MarketReportEntity> findFirstByDayBeforeOrderByDayDesc(LocalDate day);

    List<MarketReportEntity> findByDayAfterOrderByDay(LocalDate day);
}
