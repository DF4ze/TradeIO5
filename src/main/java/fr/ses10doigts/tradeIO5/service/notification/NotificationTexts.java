package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.Notification;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;

/**
 * Textes <b>minimaux</b> des canaux hors application (Telegram, Mail), construits à partir du type, de la gravité et de l'actif seulement. Jamais le
 * {@code message} de la notification (il peut citer des montants, soldes ou identifiants) : le détail se lit dans l'app, via le lien.
 */
public final class NotificationTexts {

    private NotificationTexts() {
    }

    /** Libellé court d'un type (« achat du jour bloqué »). */
    public static String label(NotificationType type) {
        return switch (type) {
            case CASH_LOW -> "cash bas";
            case BUY_BLOCKED -> "achat du jour bloqué";
            case DATA_UNAVAILABLE -> "données indisponibles";
            case NOT_TRADABLE -> "actif non tradable";
            case CREDENTIAL_PROBLEM -> "problème de clé d'exchange";
            case PLAN_PROBLEM -> "plan d'ordres bloqué ou en échec";
            case PLAN_INCOMPLETE -> "plan d'ordres partiel ou expiré";
            case ORDER_UNKNOWN -> "ordre à l'issue inconnue";
            case REGIME_SWITCH -> "changement de régime Bull / Bear";
            case BAND_LIMIT -> "borne d'exposition atteinte";
            case ORDER_CLAMPED -> "ordre limité au plafond";
            case CARRY -> "achat reporté (carry)";
            case RETURN_DONE -> "retour dans la bande terminé";
            case RETURN_CANCELLED -> "retour dans la bande annulé";
            case RETURN_SIGNAL_OPPOSITE -> "retour prioritaire sur le signal";
            case TRANSIT_STOCK -> "stock en transit";
            case LINK_SUSPENDED -> "lien suspendu";
            case DAILY_RECAP -> "récap quotidien";
            case DOCTOR_ALARM -> "alarme système";
            case ASSET_TO_VALIDATE -> "nouvel actif à valider";
        };
    }

    /** Phrase courte de la notification (« achat du jour bloqué (BTC) »). */
    public static String body(Notification n) {
        String asset = subject(n.getAssetSymbol(), n.getProvider()).map(x -> " (" + x + ")").orElse("");
        if (n.getFlow() == NotificationFlow.ADMIN) {
            return switch (n.getType()) {
                case ASSET_TO_VALIDATE -> "nouvel actif à valider" + asset;
                default -> "alarme SYSTEM " + (n.getSeverity() == NotificationSeverity.ERROR ? "CRIT" : "WARN") + " : " + checkId(n.getDedupKey());
            };
        }
        if (n.getType() == NotificationType.DAILY_RECAP) {
            // Sans montant ni solde par construction (DailyRecapService : comptes et actifs seulement) : seul cas où le message libre sort de l'app.
            return n.getMessage() == null || n.getMessage().isBlank() ? label(n.getType()) : n.getMessage();
        }
        if (n.getType() == NotificationType.CASH_LOW && n.getMessage() != null) {
            // 1re ligne sans montant par construction (CashAlertService) : wallets et jours ; le détail reste dans l'app.
            return n.getMessage().lines().findFirst().orElse(label(n.getType()));
        }
        return label(n.getType()) + asset;
    }

    /** « BTC · KRAKEN », « BTC » ou « KRAKEN » selon ce qui est connu ; vide si rien. */
    public static java.util.Optional<String> subject(String asset, String provider) {
        String a = asset == null || asset.isBlank() ? "" : safe(asset);
        String p = provider == null || provider.isBlank() ? "" : safe(provider);
        String both = a.isEmpty() ? p : p.isEmpty() ? a : a + " · " + p;
        return both.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(both);
    }

    /** Chemin de l'app où lire le détail. */
    public static String path(Notification n) {
        if (n.getFlow() != NotificationFlow.ADMIN) {
            return "/app";
        }
        return n.getType() == NotificationType.ASSET_TO_VALIDATE ? "/admin#assets" : "/admin#doctor";
    }

    /** Identifiant du contrôle d'une clé {@code ALARM:<checkId>:<sujet>} (le sujet peut citer des lien / user : il reste dans l'app). */
    public static String checkId(String dedupKey) {
        String key = dedupKey == null ? "" : dedupKey.startsWith("ALARM:") ? dedupKey.substring(6) : dedupKey;
        int colon = key.indexOf(':');
        return safe(colon < 0 ? key : key.substring(0, colon));
    }

    static String safe(String value) {
        return value.replaceAll("[^A-Za-z0-9_\\-]", "");
    }
}
