package fr.ses10doigts.tradeIO5.service.dca.atr.bench;

import fr.ses10doigts.tradeIO5.model.entity.dca.bench.AssetAffectation;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.PresetOrigin;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowAtrConfig;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLiveEngineState;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowLivePresetEventType;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.RainbowPreset;
import fr.ses10doigts.tradeIO5.model.entity.dca.bench.TrendPreset;
import fr.ses10doigts.tradeIO5.repository.dca.bench.AssetAffectationRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowLiveEngineStateRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.RainbowPresetRepository;
import fr.ses10doigts.tradeIO5.repository.dca.bench.TrendPresetRepository;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.service.admin.AdminActionLogService;
import fr.ses10doigts.tradeIO5.service.dca.atr.RainbowAtrState;
import fr.ses10doigts.tradeIO5.service.market.DomainClock;
import fr.ses10doigts.tradeIO5.service.market.FixedDomainClock;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({SystemAffectationService.class, AssetAffectationService.class, AssetRegistry.class, ExpertFixtures.class, ExpertBasePresetService.class,
        RainbowLivePresetEventService.class, AdminActionLogService.class, SystemAffectationServiceTest.ClockConfig.class})
@DisplayName("Affectation Système globale : modification admin propagée à tous les utilisateurs")
class SystemAffectationServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 3);

    @TestConfiguration
    static class ClockConfig {
        @Bean
        DomainClock domainClock() {
            return new FixedDomainClock(Instant.parse("2026-12-03T10:00:00Z"));
        }
    }

    @Autowired private SystemAffectationService service;
    @Autowired private AssetAffectationService affectationService;
    @Autowired private ExpertBasePresetService basePresetService;
    @Autowired private ExpertFixtures fixtures;
    @Autowired private TrendPresetRepository trendRepository;
    @Autowired private RainbowPresetRepository rainbowRepository;
    @Autowired private AssetAffectationRepository affectationRepository;
    @Autowired private RainbowLiveEngineStateRepository stateRepository;
    @Autowired private RainbowLivePresetEventService eventService;
    @Autowired private UserRepository userRepository;
    @Autowired private EntityManager em;

    private User alice;
    private User bob;
    private TrendPreset trend2;
    private RainbowPreset up2;
    private RainbowPreset down2;

    @BeforeEach
    void setUp() {
        basePresetService.ensureBasePresets();
        alice = userRepository.save(User.builder().username("alice").email("alice@example.com").password("x").build());
        bob = userRepository.save(User.builder().username("bob").email("bob@example.com").password("x").build());
        Instant now = Instant.parse("2026-12-01T00:00:00Z");
        TrendPreset base = trendRepository.findAll().stream().filter(t -> t.getAssetSymbol().equals("BTC")).findFirst().orElseThrow();
        trend2 = trendRepository.save(TrendPreset.builder().assetSymbol("BTC").name("Trend alt").origin(PresetOrigin.SYSTEM).revision(1)
                .rangeMapping(base.getRangeMapping()).createdAt(now).updatedAt(now).build());
        trend2.applyParams(base.toParams());
        trendRepository.save(trend2);
        up2 = systemRainbow("Up alt", now);
        down2 = systemRainbow("Down alt", now);
    }

    private RainbowPreset systemRainbow(String name, Instant now) {
        return rainbowRepository.save(RainbowPreset.builder().assetSymbol("BTC").name(name).origin(PresetOrigin.SYSTEM).revision(1).analysisWindowMonths(6)
                .config(RainbowAtrConfig.of(RainbowLiveDefaultPresets.configFor("BTC").toTuning(), RainbowLiveDefaultPresets.configFor("BTC").toGlobals()))
                .createdAt(now).updatedAt(now).build());
    }

    private AssetAffectation systemRow(User u) {
        return affectationRepository.findByUserAndAssetSymbolAndSystemTrue(u, "BTC").orElseThrow();
    }

    @Test
    @DisplayName("Trio changé : lignes Système de tous les users modifiées en place, moteurs purgés, événement LIVE_SWITCH ; nouveau user = définition")
    void propagatesToAllUsers() {
        affectationService.ensureAffectations(alice);
        affectationService.ensureAffectations(bob);
        Long aliceId = systemRow(alice).getId(), bobId = systemRow(bob).getId();
        stateRepository.save(RainbowLiveEngineState.of(systemRow(alice), DAY, RainbowAtrState.initial()));
        stateRepository.save(RainbowLiveEngineState.of(systemRow(bob), DAY, RainbowAtrState.initial()));
        em.flush();
        assertEquals(2, service.entry("BTC").users());
        assertFalse(service.entry("BTC").defined());

        SystemAffectationService.Entry after = service.update("BTC", " BTC Maison ", trend2.getId(), up2.getId(), down2.getId(), "clem");
        em.flush();
        em.clear();

        assertTrue(after.defined());
        assertEquals("BTC Maison", after.name());
        for (User u : new User[]{alice, bob}) {
            AssetAffectation row = systemRow(u);
            assertTrue(row.isSystem());
            assertEquals("BTC Maison", row.getName());
            assertEquals(trend2.getId(), row.getTrendPreset().getId());
            assertEquals(up2.getId(), row.getRainbowUp().getId());
            assertEquals(down2.getId(), row.getRainbowDown().getId());
            assertTrue(eventService.list(u, "BTC").stream().anyMatch(e -> e.getType() == RainbowLivePresetEventType.LIVE_SWITCH));
        }
        assertEquals(aliceId, systemRow(alice).getId(), "ids conservés (liens et runs rattachés)");
        assertEquals(bobId, systemRow(bob).getId());
        assertEquals(0, stateRepository.count(), "moteurs purgés");

        User carol = userRepository.save(User.builder().username("carol").email("carol@example.com").password("x").build());
        affectationService.ensureAffectations(carol);
        AssetAffectation fresh = systemRow(carol);
        assertEquals("BTC Maison", fresh.getName());
        assertEquals(trend2.getId(), fresh.getTrendPreset().getId());
        assertEquals(up2.getId(), fresh.getRainbowUp().getId());
    }

    @Test
    @DisplayName("Renommage seul : état moteur conservé, pas d'événement")
    void renameOnlyKeepsEngine() {
        affectationService.ensureAffectations(alice);
        AssetAffectation row = systemRow(alice);
        stateRepository.save(RainbowLiveEngineState.of(row, DAY, RainbowAtrState.initial()));
        em.flush();

        service.update("BTC", "BTC Renommé", row.getTrendPreset().getId(), row.getRainbowUp().getId(), row.getRainbowDown().getId(), "clem");
        em.flush();
        em.clear();

        assertEquals("BTC Renommé", systemRow(alice).getName());
        assertEquals(1, stateRepository.count());
        assertTrue(eventService.list(alice, "BTC").isEmpty());
    }

    @Test
    @DisplayName("Refus : preset utilisateur, autre actif, nom vide, nom déjà pris par une Affectation utilisateur")
    void refusals() {
        affectationService.ensureAffectations(alice);
        AssetAffectation row = systemRow(alice);
        AssetAffectation mine = fixtures.affectation(alice, "BTC", "Perso", RainbowLiveDefaultPresets.configFor("BTC").toTuning(),
                RainbowLiveDefaultPresets.configFor("BTC").toGlobals());
        Long t = row.getTrendPreset().getId(), u = row.getRainbowUp().getId(), d = row.getRainbowDown().getId();

        assertThrows(IllegalArgumentException.class, () -> service.update("BTC", "X", mine.getTrendPreset().getId(), u, d, "clem"), "preset USER");
        RainbowPreset eth = rainbowRepository.findAll().stream().filter(r -> r.getAssetSymbol().equals("ETH")).findFirst().orElseThrow();
        assertThrows(IllegalArgumentException.class, () -> service.update("BTC", "X", t, eth.getId(), d, "clem"), "autre actif");
        assertThrows(IllegalArgumentException.class, () -> service.update("BTC", "  ", t, u, d, "clem"), "nom vide");
        assertThrows(IllegalArgumentException.class, () -> service.update("BTC", "X", null, u, d, "clem"), "Trend manquant");
        AffectationRuleException e = assertThrows(AffectationRuleException.class, () -> service.update("BTC", mine.getName(), t, u, d, "clem"));
        assertEquals(AffectationRuleException.Reason.NAME_TAKEN, e.getReason());
        assertFalse(service.entry("BTC").defined(), "aucun refus n'écrit la définition");
    }

    @Test
    @DisplayName("Liste : actifs de base + candidats SYSTEM de l'actif")
    void listAndCandidates() {
        assertTrue(service.list().stream().anyMatch(e -> e.asset().equals("BTC")));
        SystemAffectationService.Candidates c = service.candidates("BTC");
        assertTrue(c.trends().stream().anyMatch(p -> p.getId().equals(trend2.getId())));
        assertTrue(c.rainbows().stream().anyMatch(p -> p.getId().equals(up2.getId())));
    }
}
