package fr.ses10doigts.tradeIO5.service.macro;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.GlobalSummary;
import fr.ses10doigts.tradeIO5.model.dto.tree.media.VideoDigest;
import fr.ses10doigts.tradeIO5.model.entity.media.MediaDigestEntity;
import fr.ses10doigts.tradeIO5.model.enumerate.media.ClaimHorizon;
import fr.ses10doigts.tradeIO5.model.enumerate.tree.SignalType;
import fr.ses10doigts.tradeIO5.repository.MediaClaimRepository;
import fr.ses10doigts.tradeIO5.repository.MediaDigestRepository;
import fr.ses10doigts.tradeIO5.repository.VideoContentRepository;
import fr.ses10doigts.tradeIO5.service.market.dataset.MarketDatasetEngine;
import fr.ses10doigts.tradeIO5.service.tree.opinion.impl.MediaMarketOpinion;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Suivi historique des vidéos (lecture seule) : intérêt par thème, avis datés par chaîne, résumés successifs. */
@Service
@RequiredArgsConstructor
@Slf4j
public class MediaHistoryService {

    static final int ROLLING_DAYS = 7;
    /** Un thème naît quand autant de chaînes l'ont abordé sur la période. */
    static final int MIN_CHANNELS = 2;
    /** Sans mention depuis ce délai, un thème sort du graphique. */
    static final int DORMANT_DAYS = 30;
    private static final ZoneId ZONE = ZoneId.of("Europe/Paris");

    public record Point(LocalDate day, int value) {
    }

    /** {@code points} : nombre de chaînes ayant abordé le thème sur les 7 jours finissant ce jour-là. */
    public record ThemeSeries(String name, List<String> tags, List<Point> points) {
    }

    public record Opinion(LocalDate day, String channel, String symbol, ClaimHorizon horizon, SignalType sentiment) {
    }

    public record Entry(Instant createdAt, int videos, String summary, List<String> disagreements) {
    }

    public record Value(LocalDate day, double value) {
    }

    /** Cours BTC (clôtures D1) et score des avis BTC par horizon, de -1 (tous baissiers) à +1 (tous haussiers). */
    public record Btc(List<Value> price, Map<ClaimHorizon, List<Value>> scores) {
    }

    public record History(List<ThemeSeries> themes, List<Opinion> opinions, List<Entry> journal, Btc btc) {
    }

    private final VideoContentRepository videoRepository;
    private final MediaClaimRepository claimRepository;
    private final MediaDigestRepository digestRepository;
    private final MarketDatasetEngine datasetEngine;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public History history(int days) {
        int window = Math.clamp(days, 30, 180);
        Instant cutoff = Instant.now().minus(Duration.ofDays(window));
        List<MediaClaimRepository.OpinionRow> rows = claimRepository.findOpinionRows(cutoff);
        List<Opinion> opinions = rows.stream()
                .map(r -> new Opinion(day(r.getPublishedAt()), r.getChannel(), r.getSymbol().trim().toUpperCase(Locale.ROOT),
                        r.getHorizon(), r.getSentiment()))
                .sorted(Comparator.comparing(Opinion::day))
                .toList();
        return new History(themes(cutoff), opinions, journal(cutoff), new Btc(price(window), scores(rows, day(cutoff))));
    }

    private List<Value> price(int days) {
        try {
            Instant now = Instant.now();
            return datasetEngine.getDailyDatasetForAsset("BTC", days, now, null).dataset().getMarketDatas().stream()
                    .filter(c -> c.getClose() != null && c.getClose().signum() > 0)
                    .map(c -> new Value(LocalDate.ofInstant(c.getTimestamp(), ZoneOffset.UTC), c.getClose().doubleValue()))
                    .filter(v -> !v.day().isBefore(day(now).minusDays(days)))
                    .toList();
        } catch (RuntimeException e) {
            log.warn("MediaHistoryService: cours BTC indisponibles : {}", e.getMessage());
            return List.of();
        }
    }

    /** Chaque jour : dernier avis de chaque chaîne sur 14 jours, pondéré comme la synthèse de la page Macro. */
    static Map<ClaimHorizon, List<Value>> scores(List<MediaClaimRepository.OpinionRow> rows, LocalDate start) {
        List<MediaClaimRepository.OpinionRow> btc = rows.stream()
                .filter(r -> "BTC".equalsIgnoreCase(r.getSymbol().trim()))
                .sorted(Comparator.comparing(MediaClaimRepository.OpinionRow::getPublishedAt))
                .toList();
        LocalDate today = day(Instant.now());
        Map<ClaimHorizon, List<Value>> scores = new EnumMap<>(ClaimHorizon.class);
        for (ClaimHorizon horizon : ClaimHorizon.values()) {
            List<Value> values = new ArrayList<>();
            for (LocalDate d = start; !d.isAfter(today); d = d.plusDays(1)) {
                LocalDate at = d;
                Map<String, MediaClaimRepository.OpinionRow> latest = new HashMap<>();
                btc.stream()
                        .filter(r -> r.getHorizon() == horizon)
                        .filter(r -> !day(r.getPublishedAt()).isAfter(at)
                                && day(r.getPublishedAt()).isAfter(at.minusDays(MacroVideoService.WINDOW.toDays())))
                        .forEach(r -> latest.put(r.getChannel(), r));
                if (latest.size() < MIN_CHANNELS) {
                    continue;
                }
                double sum = 0;
                double total = 0;
                for (MediaClaimRepository.OpinionRow r : latest.values()) {
                    double weight = r.getConfidence() * r.getCredibility()
                            * Math.pow(0.5, ChronoUnit.DAYS.between(day(r.getPublishedAt()), at) / MediaMarketOpinion.halfLifeDays(horizon));
                    sum += MediaMarketOpinion.directionalSign(r.getSentiment()) * weight;
                    total += weight;
                }
                if (total > 0) {
                    values.add(new Value(at, sum / total));
                }
            }
            scores.put(horizon, values);
        }
        return scores;
    }

    private List<ThemeSeries> themes(Instant cutoff) {
        Map<String, String> themeOfTag = themeOfTag();
        Map<String, TreeMap<LocalDate, Set<String>>> mentions = new HashMap<>();
        Map<String, Set<String>> tags = new HashMap<>();
        LocalDate first = null;
        for (VideoContentRepository.DigestRow row : videoRepository.findDigestRows(cutoff)) {
            VideoDigest digest = read(row.getDigest(), VideoDigest.class);
            if (digest == null || digest.topics() == null || digest.topics().isEmpty()) {
                continue;
            }
            LocalDate day = day(row.getPublishedAt());
            first = first == null || day.isBefore(first) ? day : first;
            for (String tag : digest.topics()) {
                String theme = themeOfTag.getOrDefault(tag.toLowerCase(Locale.ROOT), tag);
                mentions.computeIfAbsent(theme, t -> new TreeMap<>()).computeIfAbsent(day, d -> new HashSet<>()).add(row.getChannel());
                tags.computeIfAbsent(theme, t -> new HashSet<>()).add(tag);
            }
        }
        if (first == null) {
            return List.of();
        }
        LocalDate start = first;
        LocalDate today = day(Instant.now());
        return mentions.entrySet().stream()
                .filter(e -> e.getValue().values().stream().flatMap(Set::stream).distinct().count() >= MIN_CHANNELS)
                .filter(e -> !e.getValue().lastKey().isBefore(today.minusDays(DORMANT_DAYS)))
                .map(e -> new ThemeSeries(e.getKey(), tags.get(e.getKey()).stream().sorted().toList(), points(e.getValue(), start, today)))
                .sorted(Comparator.comparingInt((ThemeSeries s) -> s.points().stream().skip(Math.max(0, s.points().size() - 14))
                        .mapToInt(Point::value).sum()).reversed().thenComparing(ThemeSeries::name))
                .toList();
    }

    private static List<Point> points(TreeMap<LocalDate, Set<String>> byDay, LocalDate start, LocalDate end) {
        List<Point> points = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            points.add(new Point(d, (int) byDay.subMap(d.minusDays(ROLLING_DAYS - 1L), true, d, true).values().stream()
                    .flatMap(Set::stream).distinct().count()));
        }
        return points;
    }

    /** Regroupement du résumé le plus récent, appliqué à tout l'historique. */
    private Map<String, String> themeOfTag() {
        Map<String, String> themes = new HashMap<>();
        digestRepository.findFirstByOrderByCreatedAtDesc()
                .map(d -> read(d.getContent(), GlobalSummary.class))
                .filter(s -> s.themes() != null)
                .ifPresent(s -> s.themes().forEach(t -> t.tags().forEach(tag -> themes.put(tag.toLowerCase(Locale.ROOT), t.name()))));
        return themes;
    }

    /** Un résumé par jour : le dernier rédigé. */
    private List<Entry> journal(Instant cutoff) {
        Map<LocalDate, Entry> byDay = new LinkedHashMap<>();
        for (MediaDigestEntity d : digestRepository.findByCreatedAtAfterOrderByCreatedAtDesc(cutoff)) {
            GlobalSummary content = read(d.getContent(), GlobalSummary.class);
            if (content != null) {
                byDay.putIfAbsent(day(d.getCreatedAt()), new Entry(d.getCreatedAt(), d.getVideos(), content.summary(),
                        content.disagreements() == null ? List.of() : content.disagreements()));
            }
        }
        return List.copyOf(byDay.values());
    }

    private static LocalDate day(Instant instant) {
        return LocalDate.ofInstant(instant, ZONE);
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            log.warn("MediaHistoryService: JSON illisible : {}", e.getMessage());
            return null;
        }
    }
}
