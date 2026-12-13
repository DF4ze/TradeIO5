package fr.ses10doigts.tradeIO5.repository.market;

import fr.ses10doigts.tradeIO5.model.entity.market.MacroDailyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MacroDailyRepository extends JpaRepository<MacroDailyEntity, Long> {

    Optional<MacroDailyEntity> findByMetricAndDay(String metric, LocalDate day);

    List<MacroDailyEntity> findByMetricAndDayAfterOrderByDay(String metric, LocalDate day);
}
