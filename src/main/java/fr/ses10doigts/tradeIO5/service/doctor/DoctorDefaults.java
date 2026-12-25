package fr.ses10doigts.tradeIO5.service.doctor;

/** Constantes du Docteur (journal des jobs, rétention) et noms de jobs partagés entre jobs et contrôles. */
public final class DoctorDefaults {

    private DoctorDefaults() {
    }

    /** Rétention du journal des jobs et des alarmes résolues. */
    public static final int JOB_RUN_RETENTION_DAYS = 90;

    // --- Passes du Docteur
    public static final String INTERVAL_PROPERTY = "tradeio.doctor.interval-ms";
    /** Une passe toutes les 5 minutes. */
    public static final String INTERVAL_MS = "${" + INTERVAL_PROPERTY + ":300000}";
    public static final String INITIAL_DELAY_MS = "${tradeio.doctor.initial-delay-ms:60000}";

    /** Jobs dont le Docteur exige un cron actif et une exécution à l'heure (liste séparée par des virgules, surchargeable par profil). */
    public static final String EXPECTED_JOBS_PROPERTY = "tradeio.doctor.expected-jobs";
    public static final String EXPECTED_JOBS_DEFAULT = DoctorDefaults.JOB_RAINBOW_PASS + "," + DoctorDefaults.JOB_EXECUTION_PLAN + ","
            + DoctorDefaults.JOB_EXECUTION + "," + DoctorDefaults.JOB_DAILY_RECAP;

    public static final String JOB_SCHEDULE_CHECK = "JOB_SCHEDULE";
    /** Profil de la recette (copie de la prod sans cron ni clé maître, cf. {@code docs/operations/recette.md}). */
    public static final String RECETTE_PROFILE = "recette";
    /** Verdicts normaux en recette (crons coupés, clé maître absente, ERROR attendues) : ignorés, sans alarme. Forme {@code checkId} ou {@code checkId:sujet}. */
    public static final java.util.Set<String> RECETTE_IGNORED = java.util.Set.of(JOB_SCHEDULE_CHECK, "LOG_ERRORS", "EXECUTION_STATE:master-key");

    // --- Seuils (globaux)
    /** Tolérance entre l'échéance du cron et le démarrage tracé du job. */
    public static final int JOB_START_SLACK_SECONDS = 60;
    /** Délai de grâce après une échéance avant de déclarer le job en retard. */
    public static final int JOB_GRACE_MINUTES = 10;
    /** Plans examinés : ceux des N derniers jours. */
    public static final int PLAN_WINDOW_DAYS = 3;
    /**
     * Plan resté {@code EXECUTING} / step {@code UNKNOWN} au-delà de ce délai = bloqué (CRIT). Avant : réconciliation automatique en cours
     * (WARN). = somme de {@code ExecutionDefaults.RECONCILE_DELAYS} (30 min) + 5 min de marge.
     */
    public static final int PLAN_STUCK_MINUTES = 35;
    /** Stock intermédiaire en transit au-delà de ce délai = anormal. */
    public static final int TRANSIT_STOCK_MAX_HOURS = 12;
    /** Kill switch laissé levé au-delà de ce délai (heures) = WARN ; {@code 0} (défaut) = jamais : levé est l'état normal en LIVE. */
    public static final String KILL_SWITCH_LIFTED_WARN_HOURS = "${tradeio.doctor.kill-switch-lifted-warn-hours:0}";
    /** Une alarme résolue depuis moins de ce délai (heures) est rouverte (même ligne) plutôt que recréée. */
    public static final int ALARM_REOPEN_WINDOW_HOURS = 24;
    /** Durée (jours) pendant laquelle un défaut de STRATEGY sur lien actif reste INFO avant de passer WARN. */
    public static final String STRATEGY_WARN_AFTER_DAYS_PROPERTY = "tradeio.doctor.strategy-warn-after-days";
    public static final int STRATEGY_WARN_AFTER_DAYS_DEFAULT = 3;
    public static final String STRATEGY_WARN_AFTER_DAYS = "${" + STRATEGY_WARN_AFTER_DAYS_PROPERTY + ":" + STRATEGY_WARN_AFTER_DAYS_DEFAULT + "}";
    /** Surveillance du carry (voir {@code decisions/carry-reliquat-reset-surveillance}) : carry > N × baseAmount du lien. */
    public static final String CARRY_MAX_MULTIPLE = "${tradeio.doctor.carry-max-multiple:3}";
    /** Carry en hausse sur N valeurs successives (ex. 30, 40, 50 = 3). */
    public static final String CARRY_GROWTH_STEPS = "${tradeio.doctor.carry-growth-steps:3}";
    /** Carry non nul depuis plus de N jours consécutifs. */
    public static final String CARRY_MAX_AGE_DAYS = "${tradeio.doctor.carry-max-age-days:7}";
    public static final int CARRY_MAX_AGE_DAYS_DEFAULT = 7;
    public static final long DB_SLOW_MS = 1000;
    /** Espace disque libre (pourcentage) : en dessous, WARN puis CRIT. */
    public static final int DISK_WARN_FREE_PCT = 15;
    public static final int DISK_CRIT_FREE_PCT = 5;
    /** Fenêtre de comptage des logs et seuil de WARN avant alarme (les ERROR alarment dès le premier). */
    public static final int LOG_WINDOW_HOURS = 24;
    /** Durée d'arrêt du long polling Telegram avant alarme. */
    public static final java.time.Duration TELEGRAM_POLLING_DOWN_GRACE = java.time.Duration.ofHours(1);
    /** Fenêtre des remises non distribuées (contrôle {@code DELIVERY_FAILED}). */
    public static final java.time.Duration DELIVERY_FAILED_WINDOW = java.time.Duration.ofHours(24);
    public static final int LOG_WARN_THRESHOLD = 50;
    public static final int LOG_BUFFER_MAX = 2000;
    public static final int LOG_MESSAGE_MAX = 300;
    public static final int SNOOZE_MAX_HOURS = 720;
    /** Intervalle minimal entre deux sondes réelles d'une même clé (les passes du Docteur sont plus fréquentes). */
    public static final int KEY_PROBE_INTERVAL_MINUTES = 60;

    /** Intervalle minimal entre deux sondes du compte LLM. */
    public static final int LLM_PROBE_INTERVAL_MINUTES = 60;
    /** Crédit LLM (USD) sous lequel le Docteur alerte. */
    public static final java.math.BigDecimal LLM_CREDIT_WARN_USD = new java.math.BigDecimal("0.5");

    // --- Accès internet (INTERNET_ACCESS)
    public static final String INTERNET_ACCESS_CHECK = "INTERNET_ACCESS";
    /** Hôtes d'exchanges dont la résolution DNS est sondée (liste séparée par des virgules, surchargeable). */
    public static final String INTERNET_PROBE_HOSTS_PROPERTY = "tradeio.doctor.internet-probe-hosts";
    public static final String INTERNET_PROBE_HOSTS = "${" + INTERNET_PROBE_HOSTS_PROPERTY + ":api.kraken.com,www.okx.com,api.binance.com}";
    /** IP publiques jointes en TCP/443 sans DNS : prouvent l'accès internet indépendamment de la résolution de noms. */
    public static final java.util.List<String> INTERNET_PROBE_IPS = java.util.List.of("1.1.1.1", "9.9.9.9");
    public static final int INTERNET_PROBE_PORT = 443;
    /** Délai max d'une sonde (connexion TCP ou résolution DNS). */
    public static final int INTERNET_PROBE_TIMEOUT_MS = 3000;
    /** Passes consécutives en échec avant de rendre un verdict DNS en défaut (une perte de paquet isolée n'alarme pas). */
    public static final int DNS_CONFIRM_PASSES = 2;
    /** Période max (minutes) d'un job dont un tir tombé pendant un redémarrage est toléré (le tir suivant rattrape). */
    public static final int JOB_RESTART_TOLERANCE_MAX_PERIOD_MINUTES = 60;

    public static final String PURGE_CRON_PROPERTY = "tradeio.doctor.purge-cron";
    /** 03:30 heure JVM, tous les jours (actif par défaut). */
    public static final String PURGE_CRON = "${" + PURGE_CRON_PROPERTY + ":0 30 3 * * *}";

    // Noms de jobs tels qu'écrits dans job_run (DecisionOrchestratorJob volontairement absent : hors périmètre du Docteur).
    public static final String JOB_RAINBOW_PASS = "RainbowLivePass2355Job";
    public static final String JOB_EXECUTION_PLAN = "ExecutionPlanJob";
    public static final String JOB_EXECUTION = "ExecutionJob";
    public static final String JOB_DAILY_RECAP = "DailyRecapJob";
    public static final String JOB_HISTORICAL_BACKUP = "HistoricalDataBackupJob";
    public static final String JOB_MEDIA_INGESTION = "MediaWatchIngestionJob";
    public static final String JOB_MEDIA_EXTRACTION = "MediaWatchExtractionJob";
    public static final String JOB_ETF_FLOW = "EtfFlowHistorizationJob";
    public static final String JOB_MACRO = "MacroHistorizationJob";
    public static final String JOB_MARKET_REPORT = "MarketReportJob";
    public static final String JOB_SNAPSHOT = "DecisionScenarioSnapshotJob";
    public static final String JOB_ARCHIVAL = "UserArchivalJob";
}
