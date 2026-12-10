package fr.ses10doigts.tradeIO5.service.notification.mail;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.service.notification.NotificationDigest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("MailMessageBuilder : contenu minimal, liens, jamais le message libre")
class MailMessageBuilderTest {

    private MailMessageBuilder builder;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        builder = new MailMessageBuilder(engine);
    }

    private Notification notif(NotificationFlow flow, NotificationType type, NotificationSeverity severity, String asset) {
        return Notification.builder().flow(flow).type(type).severity(severity).dedupKey("PLAN_PROBLEM:12").assetSymbol(asset)
                .message("Solde 12345.67 USDT sur le plan 9").createdAt(Instant.parse("2026-12-02T10:00:00Z")).build();
    }

    @Test
    @DisplayName("user : sujet, texte et HTML sans montant ni message libre, avec lien et désinscription")
    void userMail() {
        var c = builder.build(notif(NotificationFlow.USER, NotificationType.BUY_BLOCKED, NotificationSeverity.WARNING, "BTC"),
                "https://tradeio.example", "https://tradeio.example/unsub?x=1");
        assertEquals("[TradeIO] achat du jour bloqué (BTC)", c.subject());
        for (String content : new String[]{c.subject(), c.text(), c.html()}) {
            assertFalse(content.contains("12345"), "aucun montant");
            assertFalse(content.contains("USDT"), "aucun message libre");
        }
        assertTrue(c.text().contains("https://tradeio.example/app"));
        assertTrue(c.text().contains("https://tradeio.example/unsub?x=1"));
        assertTrue(c.html().contains("href=\"https://tradeio.example/app\""));
        assertTrue(c.html().contains("Ne plus recevoir ce type d'e-mail"));
        assertTrue(c.html().contains("Avertissement"));
    }

    @Test
    @DisplayName("admin : lien vers l'onglet Diagnostic, mention critique, identifiant du contrôle seulement")
    void adminMail() {
        Notification n = notif(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, NotificationSeverity.ERROR, null);
        n.setDedupKey("ALARM:MAIL_SMTP:relais SMTP");
        var c = builder.build(n, "https://tradeio.example", null);
        assertEquals("[TradeIO] alarme SYSTEM CRIT : MAIL_SMTP", c.subject());
        assertTrue(c.text().contains("https://tradeio.example/admin#doctor"));
        assertTrue(c.html().contains("Critique"));
        assertFalse(c.html().contains("Ne plus recevoir"), "pas de lien de désinscription fourni");
    }

    @Test
    @DisplayName("sans URL d'app : mail valide sans aucun lien")
    void noLinks() {
        var c = builder.build(notif(NotificationFlow.USER, NotificationType.PLAN_PROBLEM, NotificationSeverity.ERROR, null), "", null);
        assertFalse(c.text().contains("http"));
        assertFalse(c.html().contains("href"));
        assertTrue(c.subject().contains("plan d'ordres bloqué ou en échec"));
    }

    @Test
    @DisplayName("récap multi-ligne : titre seul en sujet, sections conservées dans le corps")
    void recapSubject() {
        Notification recap = notif(NotificationFlow.USER, NotificationType.DAILY_RECAP, NotificationSeverity.INFO, null);
        recap.setMessage("Récap du 02/12\n\n✅ Ordres exécutés\n• BTC achat ×1");
        var c = builder.build(recap, "https://tradeio.example", null);
        assertEquals("[TradeIO] Récap du 02/12", c.subject());
        assertTrue(c.text().contains("✅ Ordres exécutés\n• BTC achat ×1"));
    }

    @Test
    @DisplayName("digest : titre, lignes par type, récap repris, section Administration, liens par type, sans montant")
    void digestMail() {
        Notification recap = notif(NotificationFlow.USER, NotificationType.DAILY_RECAP, NotificationSeverity.INFO, null);
        recap.setMessage("Récap du 02/12\n\n✅ Ordres exécutés\n• BTC achat ×1");
        var digest = NotificationDigest.of(List.of(
                notif(NotificationFlow.USER, NotificationType.BUY_BLOCKED, NotificationSeverity.WARNING, "BTC"),
                notif(NotificationFlow.USER, NotificationType.BUY_BLOCKED, NotificationSeverity.WARNING, "ETH"), recap,
                notif(NotificationFlow.ADMIN, NotificationType.ASSET_TO_VALIDATE, NotificationSeverity.ERROR, "SOL")));
        var c = builder.buildDigest(digest, "https://tradeio.example",
                List.of(new MailMessageBuilder.UnsubscribeLink("achat du jour bloqué", "https://tradeio.example/unsub?x=1")));
        assertEquals("[TradeIO] 4 notifications pendant les heures calmes", c.subject());
        for (String content : new String[]{c.text(), c.html()}) {
            assertTrue(content.contains("achat du jour bloqué ×2 (BTC, ETH)"));
            assertTrue(content.contains("nouvel actif à valider ×1 (SOL)"));
            assertTrue(content.contains("BTC achat ×1"));
            assertTrue(content.contains("Administration"));
            assertTrue(content.contains("https://tradeio.example/app?notifications=1"));
            assertTrue(content.contains("https://tradeio.example/admin#assets"));
            assertTrue(content.contains("https://tradeio.example/unsub?x=1"));
            assertFalse(content.contains("12345"), "aucun montant");
        }
    }
}
