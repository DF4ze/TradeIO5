package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBinding;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveBindingRun;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveLiveBlock;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnRequest;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.ReturnStatus;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveBindingRunRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.ReturnRequestRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.service.dca.atr.bench.ReturnRequestService;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Notifications du retour dans la bande : terminé, annulé, signal opposé")
class UserEventDetectorReturnTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private final ReturnRequestRepository returnRequests = mock(ReturnRequestRepository.class);
    private final RainbowLiveBindingRunRepository bindingRuns = mock(RainbowLiveBindingRunRepository.class);
    private final DomainClock clock = mock(DomainClock.class);
    private final UserEventDetector detector = new UserEventDetector(null, null, bindingRuns, null, clock, returnRequests, null);
    private final User user = User.builder().id(1L).build();

    private static ReturnRequest ended(long id, ReturnStatus status, String reason) {
        return ReturnRequest.builder().id(id).userId(1L).status(status).endReason(reason).endedAt(NOW.minusSeconds(60)).build();
    }

    @Test
    @DisplayName("Terminé et annulé automatiquement notifient ; l'annulation voulue par l'utilisateur non")
    void ends() {
        when(clock.now()).thenReturn(NOW);
        when(returnRequests.findByUserIdAndEndedAtAfter(any(), any())).thenReturn(List.of(
                ended(1, ReturnStatus.DONE, "IN_BAND"), ended(2, ReturnStatus.CANCELLED, "BAND_CHANGED"),
                ended(3, ReturnStatus.CANCELLED, "CANCELLED_BY_USER")));
        List<NotificationEvent> events = detector.returnEnds(user);
        assertEquals(List.of(NotificationType.RETURN_DONE, NotificationType.RETURN_CANCELLED), events.stream().map(NotificationEvent::type).toList());
        assertEquals("1", events.getFirst().dedupKey().substring(events.getFirst().dedupKey().length() - 1));
        assertTrue(events.get(1).message().contains("la bande a changé"));
    }

    @Test
    @DisplayName("Annulation faute de lien éligible : notification avec le motif (seuil des petits montants)")
    void noEligibleLinkCancelNotifiesWithReason() {
        when(clock.now()).thenReturn(NOW);
        when(returnRequests.findByUserIdAndEndedAtAfter(any(), any())).thenReturn(List.of(
                ended(4, ReturnStatus.CANCELLED, ReturnRequestService.END_NO_ELIGIBLE_LINK)));
        List<NotificationEvent> events = detector.returnEnds(user);
        assertEquals(1, events.size());
        assertEquals(NotificationType.RETURN_CANCELLED, events.getFirst().type());
        assertTrue(events.getFirst().message().contains("aucun lien éligible"));
        assertTrue(events.getFirst().message().contains("seuil des petits montants"));
    }

    @Test
    @DisplayName("Signal opposé : seulement si le retour est appliqué et le signal inverse")
    void signalOpposite() {
        RainbowLiveBinding binding = RainbowLiveBinding.builder().id(5L).assetSymbol("BTC").build();
        RainbowLiveBindingRun opposite = run(binding, "{\"return\":{\"applied\":true,\"signalOpposite\":true}}");
        RainbowLiveBindingRun same = run(RainbowLiveBinding.builder().id(6L).assetSymbol("ETH").build(),
                "{\"return\":{\"applied\":true,\"signalOpposite\":false}}");
        when(bindingRuns.findByBindingUserAndDayBetweenOrderByDayDesc(any(), any(), any())).thenReturn(List.of(opposite, same));
        List<NotificationEvent> events = detector.returnSignalOpposite(user, List.of(binding, same.getBinding()), LocalDate.parse("2026-12-07"));
        assertEquals(1, events.size());
        assertEquals(NotificationType.RETURN_SIGNAL_OPPOSITE, events.getFirst().type());
        assertTrue(events.getFirst().message().contains("BTC"));
    }

    private static RainbowLiveBindingRun run(RainbowLiveBinding binding, String journal) {
        RainbowLiveLiveBlock live = new RainbowLiveLiveBlock();
        live.setModulation(journal);
        return RainbowLiveBindingRun.builder().binding(binding).day(LocalDate.parse("2026-12-07")).live(live).build();
    }
}
