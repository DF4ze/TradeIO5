package fr.ses10doigts.tradeIO5.repository.market;

import fr.ses10doigts.tradeIO5.model.entity.market.MacroWallEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface MacroWallRepository extends JpaRepository<MacroWallEntity, Long> {

    List<MacroWallEntity> findByDayAfterOrderByDay(LocalDate day);

    // requête directe : la suppression doit précéder la réinsertion des mêmes tranches
    @Modifying
    @Query("delete from MacroWallEntity w where w.day = ?1")
    void deleteDay(LocalDate day);
}
