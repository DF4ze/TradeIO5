package fr.ses10doigts.tradeIO5.service.macro.insight;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.entity.market.MarketReportEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.LlmTier;
import fr.ses10doigts.tradeIO5.repository.market.MacroDailyRepository;
import fr.ses10doigts.tradeIO5.repository.market.MarketReportRepository;
import fr.ses10doigts.tradeIO5.service.connector.LlmService;
import fr.ses10doigts.tradeIO5.service.doctor.JobOutcome;
import fr.ses10doigts.tradeIO5.service.macro.MacroOwnHistoryService;
import fr.ses10doigts.tradeIO5.service.macro.MacroVideoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Rapport journalier archivé : la note vient des règles, le texte du LLM. Sert d'historique à la page Macro. */
@Service
@RequiredArgsConstructor
@Slf4j
public class MarketReportService {

    private static final String CALL_SITE = "macro:rapport";
    private static final Duration VIDEO_WINDOW = Duration.ofHours(24);

    /** Réponse attendue du LLM. */
    public record Content(String headline, String report, List<String> changes) {
    }

    public record Report(LocalDate day, Double score, String sentiment, Double price, String headline, String report,
                         List<String> changes, Double macroScore, Double cryptoScore) {
    }

    private final MarketInsightService insightService;
    private final MacroVideoService videoService;
    private final MarketReportRepository repository;
    private final MacroDailyRepository dailyRepository;
    private final LlmService llmService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** Une ligne par jour (UTC), écrasée en cas de relance. Sans LLM, la note est quand même archivée. */
    public JobOutcome record() {
        LocalDate day = LocalDate.now(ZoneOffset.UTC);
        MarketAssessment assessment = insightService.assess();
        MarketReportEntity row = repository.findByDay(day).orElseGet(() -> new MarketReportEntity(day));
        row.setCreatedAt(Instant.now());
        row.setScore(assessment.score());
        row.setMacroScore(assessment.gauge(MarketGauges.MACRO));
        row.setCryptoScore(assessment.gauge(MarketGauges.CRYPTO));
        row.setSentiment(assessment.sentiment().name());
        row.setFacts(MarketPrompts.facts(assessment));
        int errors = 0;
        try {
            String previous = repository.findFirstByDayBeforeOrderByDayDesc(day)
                    .map(r -> r.getDay() + " : " + (r.getContent() == null ? r.getFacts() : r.getContent()))
                    .orElse("aucun");
            Content content = llmService.ask(MarketPrompts.report(day, row.getFacts(), videos(), previous),
                    LlmTier.MEDIUM, CALL_SITE, Content.class);
            row.setContent(objectMapper.writeValueAsString(content));
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("Rapport de marché sans texte : {}", e.getMessage());
            errors = 1;
        }
        repository.save(row);
        return new JobOutcome(errors, "rapport du " + day + (errors == 0 ? " rédigé" : " archivé sans texte (LLM indisponible)"));
    }

    /** Un an de rapports, du plus ancien au plus récent. */
    public List<Report> history() {
        LocalDate from = LocalDate.now(ZoneOffset.UTC).minusDays(366);
        Map<LocalDate, Double> prices = dailyRepository.findByMetricAndDayAfterOrderByDay(MacroOwnHistoryService.BTC_PRICE, from)
                .stream().collect(Collectors.toMap(r -> r.getDay(), r -> r.getValue()));
        return repository.findByDayAfterOrderByDay(from).stream().map(r -> report(r, prices.get(r.getDay()))).toList();
    }

    private Report report(MarketReportEntity row, Double price) {
        Content content = new Content(null, null, List.of());
        if (row.getContent() != null) {
            try {
                content = objectMapper.readValue(row.getContent(), Content.class);
            } catch (JsonProcessingException e) {
                log.warn("Rapport de marché illisible ({}) : {}", row.getDay(), e.getMessage());
            }
        }
        return new Report(row.getDay(), row.getScore(), row.getSentiment(), price, content.headline(), content.report(),
                content.changes() == null ? List.of() : content.changes(), row.getMacroScore(), row.getCryptoScore());
    }

    private String videos() {
        Instant cutoff = Instant.now().minus(VIDEO_WINDOW);
        String videos = videoService.latest().stream()
                .filter(v -> v.publishedAt().isAfter(cutoff) && v.summary() != null)
                .map(v -> v.channel() + " | " + v.title() + "\n" + v.summary() + "\nNiveaux : " + v.keyLevels()
                        + "\nScénarios : " + v.scenarios())
                .collect(Collectors.joining("\n\n"));
        return videos.isEmpty() ? "aucune" : videos;
    }
}
