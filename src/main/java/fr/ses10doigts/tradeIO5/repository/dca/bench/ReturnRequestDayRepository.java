package fr.ses10doigts.tradeIO5.repository.dca.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequestDay;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReturnRequestDayRepository extends JpaRepository<ReturnRequestDay, Long> {

    Optional<ReturnRequestDay> findByRequestIdAndDay(Long requestId, LocalDate day);

    List<ReturnRequestDay> findByRequestIdAndDayBefore(Long requestId, LocalDate day);

    List<ReturnRequestDay> findByRequestIdOrderByDayAsc(Long requestId);
}
