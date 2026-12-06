package fr.ses10doigts.tradeIO5.repository.execution;

import fr.ses10doigts.tradeIO5.model.entity.execution.RainbowLiveOrderStep;
import fr.ses10doigts.tradeIO5.model.entity.execution.StepStatus;
import fr.ses10doigts.tradeIO5.security.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface RainbowLiveOrderStepRepository extends JpaRepository<RainbowLiveOrderStep, Long> {

    /**
     * Étapes ordinaires (DCA) d'un utilisateur envoyées depuis {@code since} (consommation du plafond journalier) : les étapes d'un
     * ordre de retour dans la bande ont leur propre compteur ({@link #findSentReturnSince}).
     */
    @Query("select s from RainbowLiveOrderStep s where s.plan.user = :user and s.submittedAt >= :since and s.status in :statuses "
            + "and not exists (select a.id from RainbowLiveOrderPlanAsset a where a.plan = s.plan and a.assetSymbol = s.assetSymbol "
            + "and a.origin is not null and (s.walletId is null or a.walletId = s.walletId))")
    List<RainbowLiveOrderStep> findSentSince(@Param("user") User user, @Param("since") Instant since,
                                             @Param("statuses") Collection<StepStatus> statuses);

    /** Étapes d'ordres de retour dans la bande envoyées depuis {@code since} (compteur journalier dédié). */
    @Query("select s from RainbowLiveOrderStep s where s.plan.user = :user and s.submittedAt >= :since and s.status in :statuses "
            + "and exists (select a.id from RainbowLiveOrderPlanAsset a where a.plan = s.plan and a.assetSymbol = s.assetSymbol "
            + "and a.origin is not null and (s.walletId is null or a.walletId = s.walletId))")
    List<RainbowLiveOrderStep> findSentReturnSince(@Param("user") User user, @Param("since") Instant since,
                                                   @Param("statuses") Collection<StepStatus> statuses);

    /** Étapes d'un utilisateur envoyées dans {@code [from, to)} avec l'un de ces statuts (récap quotidien : ordres réels exécutés). */
    @Query("select s from RainbowLiveOrderStep s where s.plan.user = :user and s.submittedAt >= :from and s.submittedAt < :to and s.status in :statuses "
            + "order by s.submittedAt")
    List<RainbowLiveOrderStep> findSentBetween(@Param("user") User user, @Param("from") Instant from, @Param("to") Instant to,
                                               @Param("statuses") Collection<StepStatus> statuses);

    /** Identifiants client des ordres envoyés par TradeIO pour cet utilisateur (reconnaissance de la provenance d'un trade). */
    @Query("select s.clOrdId from RainbowLiveOrderStep s where s.plan.user = :user")
    List<String> clOrdIdsOf(@Param("user") User user);

    /** Identifiants d'ordre exchange (ordId / txid) des ordres envoyés par TradeIO pour cet utilisateur. */
    @Query("select s.ordId from RainbowLiveOrderStep s where s.plan.user = :user and s.ordId is not null")
    List<String> ordIdsOf(@Param("user") User user);
}
