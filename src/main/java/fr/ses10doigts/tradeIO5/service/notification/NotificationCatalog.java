package fr.ses10doigts.tradeIO5.service.notification;

import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationFlow;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationSeverity;
import fr.ses10doigts.tradeIO5.model.entity.notification.NotificationType;
import fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import static fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel.MAIL;
import static fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel.ON_APP;
import static fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel.RECAP;
import static fr.ses10doigts.tradeIO5.model.entity.notification.PreferenceChannel.TELEGRAM;

/**
 * Catalogue des événements notifiables : <b>source unique</b> des libellés, thèmes, sévérités, cases applicables, défauts et cases verrouillées de la
 * matrice événement × canal. Le front ne connaît que ce que l'API en rend. L'ordre de déclaration est l'ordre d'affichage.
 */
public enum NotificationCatalog {

    PLAN_PROBLEM(NotificationFlow.USER, Theme.EXECUTION, Level.CRITICAL, "Plan bloqué ou en échec", "L'achat ou la vente du jour n'a pas eu lieu."),
    ORDER_UNKNOWN(NotificationFlow.USER, Theme.EXECUTION, Level.CRITICAL, "Ordre à l'issue inconnue", "L'exchange n'a pas confirmé le résultat d'un ordre réel."),
    PLAN_INCOMPLETE(NotificationFlow.USER, Theme.EXECUTION, Level.IMPORTANT, "Plan partiel ou expiré", "Une partie des ordres prévus n'a pas été exécutée."),
    TRANSIT_STOCK(NotificationFlow.USER, Theme.EXECUTION, Level.IMPORTANT, "Stock en transit", "La deuxième jambe d'un ordre reste à terminer."),
    ORDER_CLAMPED(NotificationFlow.USER, Theme.EXECUTION, Level.INFO, "Ordre limité au plafond", "Le montant acheté est inférieur au montant voulu."),
    CREDENTIAL_PROBLEM(NotificationFlow.USER, Theme.KEYS, Level.CRITICAL, "Clé rejetée ou soldes illisibles", "Plus rien ne peut s'exécuter sur cet exchange."),
    DATA_UNAVAILABLE(NotificationFlow.USER, Theme.KEYS, Level.INFO, "Données indisponibles", "Aucune action tant que la lecture échoue."),
    LINK_SUSPENDED(NotificationFlow.USER, Theme.LINKS, Level.IMPORTANT, "Lien suspendu", "Paire retirée, exchange déconnecté ou actif en liste noire."),
    BUY_BLOCKED(NotificationFlow.USER, Theme.LINKS, Level.IMPORTANT, "Achat bloqué : cash insuffisant", null),
    NOT_TRADABLE(NotificationFlow.USER, Theme.LINKS, Level.IMPORTANT, "Actif non tradable", "Aucun chemin sans monnaie fiat sur cet exchange."),
    CASH_LOW(NotificationFlow.USER, Theme.LINKS, Level.IMPORTANT, "Cash bas", "Autonomie d'achat en baisse, alerte à chaque palier ; rappel tous les 7 jours."),
    BAND_LIMIT(NotificationFlow.USER, Theme.LINKS, Level.INFO, "Borne d'exposition atteinte", "Un ordre a été ramené à zéro par votre bande d'exposition."),
    REGIME_SWITCH(NotificationFlow.USER, Theme.STRATEGY, Level.IMPORTANT, "Changement de régime Bull / Bear", "La stratégie change de jeu de réglages."),
    CARRY(NotificationFlow.USER, Theme.STRATEGY, Level.INFO, "Achat reporté (carry)", "Un achat sous le minimum du provider est reporté au jour suivant."),
    RETURN_DONE(NotificationFlow.USER, Theme.STRATEGY, Level.INFO, "Retour dans la bande terminé", "L'exposition est revenue dans votre bande."),
    RETURN_CANCELLED(NotificationFlow.USER, Theme.STRATEGY, Level.IMPORTANT, "Retour dans la bande annulé", "Le retour en cours est annulé (bande modifiée, ou aucun lien au-dessus du seuil des petits montants)."),
    RETURN_SIGNAL_OPPOSITE(NotificationFlow.USER, Theme.STRATEGY, Level.INFO, "Retour prioritaire sur le signal", "Le signal du jour allait à l'inverse du retour en cours."),
    /** Source à venir : déclaré, jamais émis ni affiché. */
    MACRO_EVENT(NotificationFlow.USER, Theme.STRATEGY, Level.IMPORTANT, "Évènement macro", "Calendrier macro et fenêtres de risque."),
    ORDERS_EXECUTED(NotificationFlow.USER, Theme.SUMMARY, Level.INFO, "Ordres réels exécutés", "Regroupés dans le récap quotidien."),
    DAILY_RECAP(NotificationFlow.USER, Theme.SUMMARY, Level.INFO, "Récap quotidien", "Aucun envoi s'il n'y a rien à dire."),
    SYSTEM_CRIT(NotificationFlow.ADMIN, Theme.ADMIN, Level.CRITICAL, "Alarme système critique", "Jamais différée par les heures calmes."),
    SYSTEM_WARN(NotificationFlow.ADMIN, Theme.ADMIN, Level.INFO, "Alarme système : avertissement", null),
    ASSET_TO_VALIDATE(NotificationFlow.ADMIN, Theme.ADMIN, Level.IMPORTANT, "Nouvel actif à valider", null);

    /** Thème d'affichage (groupe de lignes). */
    public enum Theme {
        EXECUTION("Exécution"), KEYS("Clés et exchanges"), LINKS("Liens et actifs"), STRATEGY("Stratégie"), SUMMARY("Synthèse"),
        ADMIN("Administration");

        private final String label;

        Theme(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum Level {
        CRITICAL, IMPORTANT, INFO
    }

    /** Ancien nom (liens de désinscription déjà envoyés) de l'alarme système critique. */
    private static final String LEGACY_SYSTEM_CODE = "DOCTOR_ALARM";

    private final NotificationFlow flow;
    private final Theme theme;
    private final Level level;
    private final String label;
    private final String help;

    NotificationCatalog(NotificationFlow flow, Theme theme, Level level, String label, String help) {
        this.flow = flow;
        this.theme = theme;
        this.level = level;
        this.label = label;
        this.help = help;
    }

    public NotificationFlow flow() {
        return flow;
    }

    public Theme theme() {
        return theme;
    }

    public Level level() {
        return level;
    }

    public String label() {
        return label;
    }

    public String help() {
        return help;
    }

    /** Faux : type prévu sans source ; ni affiché ni réglable. */
    public boolean available() {
        return this != MACRO_EVENT;
    }

    /** Événement ponctuel (pas une condition qui dure) : non clos par l'alignement du flux user. */
    public boolean oneShot() {
        return this == REGIME_SWITCH;
    }

    /** Cases qui existent pour cet événement. */
    public Set<PreferenceChannel> applicable() {
        if (this == ORDERS_EXECUTED) {
            return EnumSet.of(RECAP);
        }
        if (this == DAILY_RECAP || flow == NotificationFlow.ADMIN) {
            return EnumSet.of(ON_APP, TELEGRAM, MAIL);
        }
        return EnumSet.allOf(PreferenceChannel.class);
    }

    /** Cases forcées : un événement de sécurité critique reste toujours visible dans l'app. */
    public Set<PreferenceChannel> locked() {
        return level == Level.CRITICAL ? EnumSet.of(ON_APP) : EnumSet.noneOf(PreferenceChannel.class);
    }

    /** Défauts : critique = tous canaux ; important = app + Telegram ; informatif = app et récap. */
    public Set<PreferenceChannel> defaults() {
        return switch (this) {
            case ORDERS_EXECUTED -> EnumSet.of(RECAP);
            case DAILY_RECAP, SYSTEM_CRIT -> EnumSet.of(ON_APP, TELEGRAM, MAIL);
            case SYSTEM_WARN -> EnumSet.of(ON_APP);
            case ASSET_TO_VALIDATE -> EnumSet.of(ON_APP, TELEGRAM);
            default -> switch (level) {
                case CRITICAL -> EnumSet.of(ON_APP, TELEGRAM, MAIL, RECAP);
                case IMPORTANT -> EnumSet.of(ON_APP, TELEGRAM, RECAP);
                case INFO -> EnumSet.of(ON_APP, RECAP);
            };
        };
    }

    /** Ligne du catalogue d'une notification : l'alarme système se scinde selon sa gravité, les autres types portent le même nom. */
    public static NotificationCatalog of(NotificationType type, NotificationSeverity severity) {
        if (type == NotificationType.DOCTOR_ALARM) {
            return severity == NotificationSeverity.ERROR ? SYSTEM_CRIT : SYSTEM_WARN;
        }
        return valueOf(type.name());
    }

    /** Code reçu de l'extérieur (API, lien de désinscription) ; vide si inconnu. */
    public static Optional<NotificationCatalog> parse(String code) {
        if (LEGACY_SYSTEM_CODE.equals(code)) {
            return Optional.of(SYSTEM_CRIT);
        }
        return Arrays.stream(values()).filter(v -> v.name().equals(code)).findFirst();
    }
}
