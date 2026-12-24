package fr.ses10doigts.tradeIO5.service.market.instrument;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Constantes métier mutualisées du chemin d'achat (défauts en code, surchargeables par propriété ; plafonds absolus et
 * seuils du Fee Test : en base, cf. {@code ExecutionControl}).
 */
public final class ExecutionDefaults {

    /** Devises fiat : interdites comme nœud de tout chemin (taxation). Surcharge : {@link #FORBIDDEN_NODES_PROPERTY}. */
    public static final Set<String> FIAT_CURRENCIES = Set.of("USD", "EUR", "GBP", "CHF", "JPY", "CAD", "AUD", "NZD",
            "AED", "TRY", "BRL", "MXN", "ARS", "PLN", "SEK", "NOK", "DKK", "CZK", "HUF", "UAH", "SGD", "HKD", "KRW",
            "INR", "ZAR");

    /** Stablecoin exclu partout (jamais un nœud de chemin) : les données de marché {@code *USDT} (Binance, candles) ne sont pas concernées. */
    public static final String EXCLUDED_STABLE = "USDT";

    /** Nœuds interdits par défaut : devises fiat + stablecoin exclu. Surcharge : {@link #FORBIDDEN_NODES_PROPERTY}. */
    public static final Set<String> DEFAULT_FORBIDDEN_NODES = Stream.concat(FIAT_CURRENCIES.stream(), Stream.of(EXCLUDED_STABLE))
            .collect(Collectors.toUnmodifiableSet());

    /** Intermédiaires non stables autorisés dans un chemin (doivent avoir eux-mêmes une paire stable sur l'exchange). */
    public static final Set<String> INTERMEDIARIES = Set.of("BTC", "ETH");

    /** Intermédiaires choisis automatiquement (les autres sont chiffrés et affichés, jamais choisis). */
    public static final Set<String> CHOSEN_INTERMEDIARIES = Set.of("BTC");

    /** Intermédiaires chiffrés et affichés mais jamais choisis automatiquement (ETH) : {@link #INTERMEDIARIES} moins {@link #CHOSEN_INTERMEDIARIES}. */
    public static Set<String> displayOnlyIntermediaries() {
        return INTERMEDIARIES.stream().filter(i -> !CHOSEN_INTERMEDIARIES.contains(i)).collect(Collectors.toUnmodifiableSet());
    }

    /** Nombre maximal de jambes d'un chemin. */
    public static final int MAX_PATH_DEPTH = 2;

    /** Catalogue d'instruments : rafraîchi au plus 1×/jour ; après un échec, pas de nouvelle tentative avant ce délai. */
    public static final Duration CATALOG_REFRESH_AFTER = Duration.ofHours(24);
    public static final Duration CATALOG_RETRY_AFTER_FAILURE = Duration.ofMinutes(5);
    /** Découverte manuelle (page Exchanges) : le catalogue n'est pas relu s'il a moins de ce délai. */
    public static final Duration CATALOG_DISCOVERY_MIN_INTERVAL = Duration.ofMinutes(10);

    /** Durée de vie du cache mémoire des frais du compte. */
    public static final Duration FEE_CACHE_TTL = Duration.ofHours(24);

    /** Profondeur du carnet demandée (OKX {@code sz}). */
    public static final int BOOK_DEPTH = 50;

    /** Plan d'ordres : durée de vie d'une photo de plan (au-delà : EXPIRED, l'exécution re-devise). */
    public static final Duration PLAN_TTL = Duration.ofMinutes(5);

    /** Tolérance appliquée au prix de référence pour le prix plafond d'un ordre limit IOC (en %). */
    public static final BigDecimal SLIPPAGE_TOLERANCE_PCT = new BigDecimal("0.1");

    /** Stable de cotation du cash (seul membre du groupe USD) : une étape cotée en cette devise porte le notionnel USD des plafonds. */
    public static final String CASH_STABLE = "USDC";

    /** Étape d'ordre : nombre maximal d'envois (1 + retries), délai entre deux ; re-devis et nouveau prix plafond à chaque essai. */
    public static final int STEP_MAX_ATTEMPTS = 3;
    public static final Duration STEP_RETRY_DELAY = Duration.ofSeconds(2);

    /** Marge d'arrondi du plafond d'achat calculé. */
    public static final BigDecimal BUY_CEILING_TOLERANCE = new BigDecimal("1.01");

    /** Dérive maximale tolérée (en points de %) entre le coût du plan et le coût re-devisé avant une étape. */
    public static final BigDecimal COST_DRIFT_POINTS = new BigDecimal("0.05");

    /** Après l'envoi d'un ordre IOC : nombre de relectures de l'état et délai entre deux, avant de conclure {@code UNKNOWN}. */
    public static final int ORDER_QUERY_ATTEMPTS = 5;
    public static final Duration ORDER_QUERY_INTERVAL = Duration.ofMillis(300);

    /**
     * Ordre rempli mais remplissages (fills) pas encore publiés par l'exchange : nombre de relectures et délai entre deux
     * avant de conclure {@code UNKNOWN} ({@code FILLS_UNAVAILABLE}, remonté au Docteur). Délai nul si l'intervalle d'interrogation est nul (tests).
     */
    public static final int FILLS_QUERY_ATTEMPTS = 6;
    public static final Duration FILLS_QUERY_INTERVAL = Duration.ofSeconds(5);

    /**
     * Réconciliation automatique d'un plan resté {@code EXECUTING} (step {@code UNKNOWN} / {@code SUBMITTED}) : passes successives
     * après ces délais (5 puis +10 puis +15 min, soit 30 min au plus). Toujours en vol après la dernière passe => alerte CRIT (Docteur).
     */
    public static final List<Duration> RECONCILE_DELAYS = List.of(Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(15));

    /** Délai minimal entre deux appels réseau du client d'ordres (limites OKX : 60 requêtes / 2 s par endpoint). */
    public static final Duration ORDER_CLIENT_MIN_INTERVAL = Duration.ofMillis(100);

    /** Utilisateur technique inscrit sur le kill switch quand le back le rengage seul après un {@code run}. */
    public static final String AUTO_REENGAGE_ACTOR = "auto-reengage";

    /** Réponse brute d'exchange gardée pour l'affichage et l'audit (testeur d'ordre) : liste blanche de champs, tronquée à 4 Ko. */
    public static final int RAW_RESPONSE_MAX_CHARS = 4096;

    /** Pagination des lectures (audit, journal admin) : taille par défaut et borne haute. */
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    /** Reliquat d'exécution (USD) en dessous duquel il n'est pas reporté en carry (arrondi au lot : quelques centimes). */
    public static final java.math.BigDecimal CARRY_DUST_USD = new java.math.BigDecimal("0.50");

    /** Nombre maximal de paires renvoyées par la liste admin du catalogue (le filtre {@code q} s'applique avant la borne). */
    public static final int ADMIN_CATALOG_MAX_RESULTS = 200;

    /** Fenêtre par défaut (jours) de la liste admin des plans. */
    public static final int ADMIN_PLAN_WINDOW_DAYS = 7;

    /** Console admin : taille maximale d'un lot synchrone d'actions groupées (surcharge : {@link #BULK_MAX_PLANS_PROPERTY}). */
    public static final int BULK_MAX_PLANS = 10;
    public static final String BULK_MAX_PLANS_PROPERTY = "tradeio.execution.bulk.max-plans";

    /** Saisie obligatoire (sans accent, identique côté UI) pour confirmer une exécution groupée. */
    public static final String BULK_RUN_CONFIRM = "EXECUTER";

    public static final String FEE_TEST_WARN_PROPERTY = "tradeio.execution.fee-test.warn-pct";
    public static final String FEE_TEST_RED_PROPERTY = "tradeio.execution.fee-test.red-pct";
    public static final String MODE_PROPERTY = "tradeio.execution.mode";
    /** Verrou LIVE : le mode {@code LIVE} échoue au démarrage tant qu'il n'est pas vrai (déverrouillage = étape d, avec Clem). */
    public static final String LIVE_UNLOCKED_PROPERTY = "tradeio.execution.live-unlocked";
    /** Variable d'environnement du VPS portant la clé maître (base64 de 32 octets) : jamais en base, jamais dans le binaire. */
    public static final String MASTER_KEY_ENV = "TRADEIO_MASTER_KEY";
    public static final String ORDER_QUERY_INTERVAL_PROPERTY = "tradeio.execution.order-query-interval";
    public static final String PLAN_TTL_PROPERTY = "tradeio.execution.plan-ttl";
    public static final String SLIPPAGE_TOLERANCE_PROPERTY = "tradeio.execution.slippage-tolerance-pct";
    /** Placeholder {@code @Scheduled} du job de plan : défaut {@code -} (désactivé), cron cible {@code 0 58 23 * * *}. */
    public static final String PLAN_CRON_PROPERTY = "tradeio.execution.plan-cron";
    public static final String PLAN_CRON = "${" + PLAN_CRON_PROPERTY + ":-}";
    /** Placeholder {@code @Scheduled} du job d'exécution : défaut {@code -} (désactivé), aucun déclenchement implicite. */
    public static final String RUN_CRON_PROPERTY = "tradeio.execution.run-cron";
    public static final String RUN_CRON = "${" + RUN_CRON_PROPERTY + ":-}";
    public static final String SCHEDULER_ZONE = "UTC";
    /** Escalier de tolérance de prix (%) d'une sortie au switch : un palier par essai, prix relu à chaque fois. */
    public static final List<BigDecimal> EXIT_LADDER_PCT = Stream.of("0.1", "0.5", "1", "2", "5").map(BigDecimal::new).toList();
    /** Part de l'étape sous laquelle un reliquat de switch est ignoré (arrondis, frais de jambe). */
    public static final BigDecimal REMAINDER_IGNORED_RATIO = new BigDecimal("0.005");
    /** Période de relance des reliquats de sortie au switch. */
    public static final String EXIT_RETRY_DELAY = "${tradeio.execution.exit-retry-delay:PT10M}";
    /** Ancienneté maximale (jours) d'un plan dont le reliquat de switch est encore suivi. */
    public static final int REMAINDER_LOOKBACK_DAYS = 7;
    public static final String FORBIDDEN_NODES_PROPERTY = "tradeio.execution.forbidden-nodes";
    public static final String CATALOG_REFRESH_AFTER_PROPERTY = "tradeio.execution.instrument-catalog.refresh-after";

    /** Nœuds interdits depuis la propriété (liste séparée par des virgules) ; vide => fiat + USDT. */
    public static Set<String> forbiddenNodes(String property) {
        if (property == null || property.isBlank()) {
            return DEFAULT_FORBIDDEN_NODES;
        }
        return Arrays.stream(property.split(",")).map(String::trim).filter(v -> !v.isEmpty()).map(String::toUpperCase)
                .collect(Collectors.toSet());
    }

    private ExecutionDefaults() {
    }
}
