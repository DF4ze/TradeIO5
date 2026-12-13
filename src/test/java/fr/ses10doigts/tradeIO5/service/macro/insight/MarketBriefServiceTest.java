package fr.ses10doigts.tradeIO5.service.macro.insight;

import fr.ses10doigts.tradeIO5.model.entity.market.MarketBriefEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.LlmTier;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.repository.market.MarketBriefRepository;
import fr.ses10doigts.tradeIO5.service.connector.LlmService;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class MarketBriefServiceTest {

    private final MarketBriefRepository repository = mock(MarketBriefRepository.class);
    private final LlmService llm = mock(LlmService.class);
    private final MarketBriefService service = new MarketBriefService(repository, llm, Duration.ofHours(4), Runnable::run);
    private final MarketAssessment assessment = new MarketAssessment(Instant.now(), 0d, SignalType.NEUTRAL, List.of(), List.of(), List.of());

    private void stored(int hoursAgo, String hash) {
        when(repository.findFirstByOrderByCreatedAtDesc()).thenReturn(Optional.of(MarketBriefEntity.builder()
                .createdAt(Instant.now().minus(hoursAgo, ChronoUnit.HOURS)).factsHash(hash).content("{}").build()));
    }

    @Test
    void generatesWhenNothingExistsThenWaitsBeforeRetrying() {
        when(repository.findFirstByOrderByCreatedAtDesc()).thenReturn(Optional.empty());
        when(llm.ask(anyString(), eq(LlmTier.MEDIUM), anyString(), eq(MarketBriefService.Content.class)))
                .thenReturn(new MarketBriefService.Content("h", "t", List.of()));

        service.current(assessment);
        service.current(assessment);

        verify(repository).save(any());
    }

    @Test
    void keepsTextWhileFreshOrFactsUnchanged() {
        stored(1, "autre");
        assertFalse(service.current(assessment).pending());
        stored(10, MarketBriefService.hash(assessment));
        assertFalse(service.current(assessment).pending());

        verifyNoInteractions(llm);
    }
}
