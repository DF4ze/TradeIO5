package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.model.entity.doctor.JobTrigger;
import fr.ses10doigts.tradeIO5.service.macro.insight.MarketAssessment;
import fr.ses10doigts.tradeIO5.service.macro.insight.MarketBriefService;
import fr.ses10doigts.tradeIO5.service.macro.insight.MarketInsightService;
import fr.ses10doigts.tradeIO5.service.macro.insight.MarketReportService;
import fr.ses10doigts.tradeIO5.service.scheduler.MarketReportJob;
import fr.ses10doigts.tradeIO5.service.tree.indicator.external.DailyPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Lecture du marché (BTC + macro) : information seule, aucun effet sur les ordres. */
@RestController
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class MarketInsightController {

    /** {@code admin} : l'utilisateur peut déclencher le rapport. */
    public record Insight(MarketAssessment assessment, MarketBriefService.Brief brief, boolean admin) {
    }

    private final MarketInsightService insightService;
    private final MarketBriefService briefService;
    private final MarketReportService reportService;
    private final MarketReportJob reportJob;

    @GetMapping("/api/macro/insight")
    public Insight insight(Authentication authentication) {
        MarketAssessment assessment = insightService.assess();
        boolean admin = authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return new Insight(assessment, briefService.current(assessment), admin);
    }

    @GetMapping("/api/macro/reports")
    public List<MarketReportService.Report> reports() {
        return reportService.history();
    }

    @GetMapping("/api/macro/scores/macro")
    public List<DailyPoint> macroScores() {
        return insightService.macroHistory();
    }

    /** Rédige (ou refait) le rapport du jour sans attendre le cron. */
    @PostMapping("/api/admin/macro/report")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> writeReport() {
        reportJob.run(JobTrigger.MANUAL);
        return Map.of("status", "done");
    }
}
