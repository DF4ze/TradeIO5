package fr.ses10doigts.tradeIO5.service.notification.telegram;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.service.notification.NotificationTexts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("TelegramMessageFormatter : contenu minimal, jamais le message libre")
class TelegramMessageFormatterTest {

    private static Notification n(NotificationFlow flow, NotificationType type, NotificationSeverity sev, String key, String msg) {
        return Notification.builder().flow(flow).type(type).severity(sev).dedupKey(key).message(msg).assetSymbol("BTC")
                .createdAt(Instant.EPOCH).build();
    }

    @Test
    @DisplayName("user : libellé du type + actif + lien, sans le message (montants)")
    void userNoAmounts() {
        String text = TelegramMessageFormatter.text(
                n(NotificationFlow.USER, NotificationType.CREDENTIAL_PROBLEM, NotificationSeverity.ERROR, "K", "Solde 1234,56 USDC refusé"), "https://t.io");
        assertTrue(text.contains("problème de clé d'exchange (BTC)"));
        assertTrue(text.endsWith("https://t.io/app"));
        assertFalse(text.contains("1234"));
        assertFalse(text.contains("USDC"));
    }

    @Test
    @DisplayName("admin : alarme SYSTEM CRIT = identifiant du contrôle seulement")
    void adminAlarm() {
        String text = TelegramMessageFormatter.text(
                n(NotificationFlow.ADMIN, NotificationType.DOCTOR_ALARM, NotificationSeverity.ERROR, "ALARM:KEY_REJECTED:REVOLUT_X/TRADE user#7", "secret détail"), "https://t.io");
        assertTrue(text.contains("alarme SYSTEM CRIT : KEY_REJECTED"));
        assertFalse(text.contains("user#7"));
        assertFalse(text.contains("secret"));
        assertTrue(text.endsWith("https://t.io/admin#doctor"));
    }

    @Test
    @DisplayName("sans URL d'app configurée : pas de lien")
    void noLink() {
        String text = TelegramMessageFormatter.text(
                n(NotificationFlow.ADMIN, NotificationType.ASSET_TO_VALIDATE, NotificationSeverity.ERROR, "A", null), "");
        assertEquals("🔴 TradeIO — nouvel actif à valider (BTC)", text);
    }

    @Test
    @DisplayName("récap quotidien : sections multi-lignes conservées, lien détaché en pied")
    void dailyRecap() {
        String text = TelegramMessageFormatter.text(n(NotificationFlow.USER, NotificationType.DAILY_RECAP, NotificationSeverity.INFO, "R",
                "Récap du 03/12\n\n✅ Ordres exécutés\n• BTC achat ×2"), "https://t.io");
        assertEquals("📊 TradeIO — Récap du 03/12\n\n✅ Ordres exécutés\n• BTC achat ×2\n\n👉 https://t.io/app", text);
    }

    @Test
    @DisplayName("checkId : retire le préfixe ALARM: et le sujet, filtre les caractères")
    void checkId() {
        assertEquals("KEY_REJECTED", NotificationTexts.checkId("ALARM:KEY_REJECTED:x y"));
        assertEquals("ABC", NotificationTexts.checkId("ALARM:A<B>C"));
    }
}
