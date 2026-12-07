package fr.ses10doigts.tradeIO5.repository.dca.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {

    /** Demandes de l'utilisateur terminées ou annulées depuis {@code since} (notifications). */
    java.util.List<ReturnRequest> findByUserIdAndEndedAtAfter(Long userId, java.time.Instant since);

    Optional<ReturnRequest> findFirstByUserIdAndWalletIdAndStatus(Long userId, Long walletId, ReturnStatus status);

    List<ReturnRequest> findByUserIdAndStatus(Long userId, ReturnStatus status);

    List<ReturnRequest> findByUserIdAndWalletIdOrderByCreatedAtDesc(Long userId, Long walletId);
}
