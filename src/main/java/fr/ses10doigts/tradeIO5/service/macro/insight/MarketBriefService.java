package fr.ses10doigts.tradeIO5.service.macro.insight;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.entity.market.MarketBriefEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.LlmTier;
import fr.ses10doigts.tradeIO5.repository.market.MarketBriefRepository;
import fr.ses10doigts.tradeIO5.service.connector.LlmService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Version vulgarisée, générée à la demande : le texte en base est servi tel quel ; s'il a plus de {@code ttl} ET que les verdicts
 * ou les points à surveiller ont changé, une seule régénération part en arrière-plan. Personne ne consulte => aucun appel LLM.
 */
@Service
@Slf4j
public class MarketBriefService {

    private static final String CALL_SITE = "macro:vulgarisation";
    /** Délai minimal entre deux tentatives, pour ne pas marteler un LLM en panne. */
    static final Duration RETRY = Duration.ofMinutes(15);

    /** Réponse attendue du LLM. */
    public record Content(String headline, String text, List<String> watch) {
    }

    /** {@code pending} : une nouvelle version est en cours de rédaction ; champs nuls tant qu'aucune n'existe. */
    public record Brief(Instant createdAt, String headline, String text, List<String> watch, boolean pending) {
    }

    private final MarketBriefRepository repository;
    private final LlmService llmService;
    private final Duration ttl;
    private final Executor executor;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Instant lastAttempt = Instant.EPOCH;

    @Autowired
    public MarketBriefService(MarketBriefRepository repository, LlmService llmService,
                              @Value("${tradeio.macro.brief-ttl:4h}") Duration ttl) {
        this(repository, llmService, ttl, task -> Thread.ofVirtual().name("market-brief").start(task));
    }

    MarketBriefService(MarketBriefRepository repository, LlmService llmService, Duration ttl, Executor executor) {
        this.repository = repository;
        this.llmService = llmService;
        this.ttl = ttl;
        this.executor = executor;
    }

    public Brief current(MarketAssessment assessment) {
        MarketBriefEntity latest = repository.findFirstByOrderByCreatedAtDesc().orElse(null);
        String hash = hash(assessment);
        Instant now = Instant.now();
        boolean stale = latest == null
                || (latest.getCreatedAt().plus(ttl).isBefore(now) && !latest.getFactsHash().equals(hash));
        if (stale && lastAttempt.plus(RETRY).isBefore(now) && running.compareAndSet(false, true)) {
            lastAttempt = now;
            executor.execute(() -> generate(assessment, hash));
        }
        return view(latest, stale && running.get());
    }

    private void generate(MarketAssessment assessment, String hash) {
        try {
            Content content = llmService.ask(MarketPrompts.brief(MarketPrompts.facts(assessment)),
                    LlmTier.MEDIUM, CALL_SITE, Content.class);
            repository.save(MarketBriefEntity.builder().createdAt(Instant.now()).factsHash(hash)
                    .content(objectMapper.writeValueAsString(content)).build());
            log.info("Lecture du marché : nouvelle version vulgarisée");
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("Version vulgarisée non générée : {}", e.getMessage());
        } finally {
            running.set(false);
        }
    }

    private Brief view(MarketBriefEntity row, boolean pending) {
        if (row != null) {
            try {
                Content c = objectMapper.readValue(row.getContent(), Content.class);
                return new Brief(row.getCreatedAt(), c.headline(), c.text(), c.watch() == null ? List.of() : c.watch(), pending);
            } catch (JsonProcessingException e) {
                log.warn("Version vulgarisée illisible ({}) : {}", row.getId(), e.getMessage());
            }
        }
        return new Brief(null, null, null, List.of(), pending);
    }

    /** Empreinte des verdicts et des points à surveiller : les simples variations de chiffres ne régénèrent rien. */
    static String hash(MarketAssessment a) {
        String facts = a.sentiment() + "|"
                + a.blocks().stream().map(b -> b.code() + "=" + b.verdict()).collect(Collectors.joining(",")) + "|"
                + a.watch().stream().map(MarketAssessment.WatchPoint::key).sorted().collect(Collectors.joining(","));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(facts.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
