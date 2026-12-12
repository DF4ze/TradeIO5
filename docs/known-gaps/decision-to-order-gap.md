---
statut: gap
vérifié_le: 2026-12-02
modifié_le: 2026-12-12
empreinte: d1d29215aa
---
# Le trou décision → ordre réel

Vérifié le : 2026-12-02, en croisant le code (`service/tree/decision/**`, `model/dto/tree/opinion/{UserProfile,WalletSnapshot}`, `service/tree/opinion/WalletSnapshotService`, `service/tree/api/mcp/TreeAnalysisFacade`) avec `docs/archive/suivi/point-avancement-2026-08-10.md` (archivé, § 6). **C'est le malentendu le plus probable pour un agent qui lit ce projet superficiellement — à lire avant toute affirmation sur la capacité de l'app à trader réellement.**

## Constat

Chaîne cible du DCA Rainbow automatisé et état de chaque brique : [`rainbow-dca-chantiers-ouverts.md`](rainbow-dca-chantiers-ouverts.md).

TradeIO5 calcule des signaux et produit des `Decision`/`ActionStep` en base. Les décisions ne sont pas branchées sur l'exécution. Le chemin d'achat du bench Rainbow (plan d'ordres → exécuteur → port OKX) existe côté back-end et **tourne en prod** (`LIVE` verrouillé par défaut dans `application.properties`, déverrouillé en prod ; DCA réel quotidien) : [`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md). Le moteur `Decision`/`ActionStep` n'y est pas relié.

## Ce qui existe déjà (squelette, pas de bug de conception)

- `RiskProfile` (enum `LOW`/`MEDIUM`/`HIGH`) — `model/enumerate/tree/RiskProfile.java`.
- `UserProfile` (DTO : `riskProfile`, `exitingMarket`, `reinforcementActive`, `maxAllocationPerAsset`, `minCashReserve`).
- `WalletSnapshot` (DTO : `balances`, `openPositions`, `totalValue`, `investedValue`).
- `OpinionContext` transporte déjà ces deux DTO jusqu'à `AbstractAdvisor`.
- Lecture **seule** et fiable des soldes réels : entité `Wallet`, interface `ReadOnlyBalanceReader` (`KrakenApiClient`, `BinanceApiClient`, `OkxBalanceReader` ; soldes disponibles, Earn automatique inclus (Kraken `.F`, Binance `LD*`), symboles standard ; toute panne lève `BalanceUnavailableException`, jamais une map vide ; cache 60 s via `BalanceCacheManager`, échecs non mis en cache). `ProviderApiService#getUserBalance`/`getAllBalances` s'appuient sur ces clients (une panne Kraken se propage désormais comme celle de Binance). Un plan d'ordres dry-run est enregistré ([`../architecture/10-execution-plan.md`](../architecture/10-execution-plan.md)) et un exécuteur (`LIVE` en prod) l'envoie ([`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md)). Aucun composant de `service.connector` ne déclare de méthode d'ordre (test `ConnectorNoOrderMethodTest` ; les ordres n'existent que dans `service.execution.exchange`).
- `Decision`/`ActionStep`/`ActionStepExecutedCause` modélisent un cycle de vie `CREATED → EXECUTED/ABORTED` piloté par événements.

## Ce qui manque (vérifié, pas supposé)

1. **`WalletSnapshot`/`UserProfile` ne sont jamais peuplés** : `TreeAnalysisFacade` construit `WalletSnapshot.builder().build()` et `UserProfile.builder().build()` — tous les champs à leur valeur par défaut (`null`/`false`/`0`), pour tout utilisateur, systématiquement. `WalletSnapshotService` (`service/tree/opinion`, agrège les wallets de l'utilisateur) sait construire un vrai `WalletSnapshot`, mais n'est appelé par aucun code de production (tests seulement) : le pont n'est pas branché.
2. **`AbstractAdvisor#userProfileBlock`/`#walletBlock` sont stubbés à `return ""`** — même si les DTO étaient peuplés, ce contexte ne serait pas encore transmis au prompt de l'advisor LLM.
3. **`User` n'a aucun champ de profil de risque persistant.** (Un curseur de risque continu 0-10, distinct, existe et est persisté via `UserTradingSettingsController`/`Service` ; aucun appel à `getRiskCursor` hors de ce contrôleur et de ce service : il n'alimente aucun sizing.)
4. **La quantité d'un `ActionStep` est un placeholder constant** (`BigDecimal.ONE`, `PLACEHOLDER_QUANTITY` dans `DefaultMarketScenario`) — pas de règle de sizing réelle (proportionnelle au solde disponible, plafonnée par `maxAllocationPerAsset`, respectant `minCashReserve`). La formule de traduction `RiskProfile` → fraction de portefeuille reste une question ouverte, non tranchée avec Clem au 2026-08-10.
5. **Aucun composant n'émet `ACTION_STEP_EXECUTED`/`ACTION_STEP_FAILED`.** Personne ne transforme un `ActionStep` validé en ordre : l'exécuteur ne traite que les plans du bench Rainbow. Le cycle de vie de `Decision` reste un stub d'état.
6. **Le scheduler de génération continue de décisions (`DecisionOrchestratorJob`) reste désactivé par défaut**, volontairement, pour ne pas brancher un déclenchement automatique sur une mécanique de sizing/exécution encore incomplète (voir [`operations/scheduled-jobs.md`](../operations/scheduled-jobs.md)).
7. **Le cycle `DecisionOrchestrator` plante sur données incomplètes, et le D1 Tree est trop court.** `MacroMarketOpinion` n'émet aucun `OpinionEvent` quand DXY/SP500/NASDAQ manquent (ex. Twelve Data 429) => `TreeAnalysisException` qui avorte `runCycle`. `TrendConfirmationStrategy` (LINEAR_REGRESSION période 30) échoue en D1 : `getDatasetForAsset` resample le Bucket H1 (~500 bougies ≈ 20 D1). Pistes : event neutre/low-confidence côté Macro (ou catch par opinion dans `runCycle`) ; D1 Tree via `getDailyDatasetForAsset` (chemin natif, 720 j). Le cron est désactivé (`orchestrator-cron=-`, repo ; fichier VPS à aligner). Le Rainbow n'est pas concerné.

## Ordre de priorité proposé (tel qu'arrêté avec Clem au 2026-08-10, statut à reconfirmer)

1. ~~Corriger les 3 TODO critiques bloquant la cohérence interne (DecisionType figé à EXIT, quantité toujours 0, doublons d'intents)~~ — **fait, 2026-08-11**.
2. Brancher `WalletSnapshot` sur les vraies données (`ProviderApiService#getUserBalance` déjà existant) — **pas fait**.
3. Ajouter un profil de risque persistant côté `User` + endpoint — **pas fait** (curseur 0-10 existant à part, cf. ci-dessus).
4. Écrire la règle de sizing réelle — **pas fait**, formule à spécifier.
5. Écrire le composant d'exécution réelle d'ordres — **fait pour le Rainbow live** (plans, plafonds, kill switch, réconciliation, audit), validé par un 1ᵉʳ ordre réel minimal, **verrouillé par défaut (déverrouillé en prod)** et non relié au moteur de décision.
6. Calendrier macro comme garde-fou avant exécution — partiellement fait différemment : `MacroRiskWindowModulator` module déjà la confidence en amont (2026-08-14), mais ne bloque/ne suspend aucune exécution puisque l'exécution elle-même (point 5) n'existe pas.
7. Réactivation du scheduler de génération de décision — explicitement postposée, à reprendre une fois 2-5 solides.

**Ce plan date du 2026-08-10/2026-08-14 — à reconfirmer avec Clem avant de le présenter comme la feuille de route actuelle si une session ultérieure a fait évoluer ces priorités.**

## TODO — kill switch armé par défaut, levé le temps des passes planifiées

Idée de Clem (2026-12-06), à implémenter plus tard. Aujourd'hui le kill switch reste levé en pratique. Cible : **engagé en permanence**, sauf pendant les passes planifiées (achats / ventes, réconciliations).
- Avant la passe du soir (`ExecutionPlanJob` / `ExecutionJob`) : levée automatique ; fin de passe (exécution et réconciliation terminées) : rengagement automatique, y compris en cas d'erreur (`finally`).
- Hors fenêtre : toute action non planifiée (testeur d'ordre, exécution manuelle) reste bloquée tant que l'admin ne lève pas le kill switch ; le rengagement auto du testeur (`AUTO_REENGAGE`) existe déjà.
- Points à trancher : fenêtre exacte (une ou plusieurs passes), ordre de la réconciliation au démarrage (`ExecutionStartupReconciler`), alarme Docteur si le kill switch reste levé hors passe. Voir [`architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md).

Retour dans la bande (Clem, 2026-12-12), à traiter avec ce chantier :
- L'ordre de retour est calculé et exécuté dans les passes planifiées (23:55 => plan => exécution) : la levée automatique le couvre.
- La création d'une demande est refusée kill switch engagé (409 `KILL_SWITCH`, [`08f`](../architecture/08f-rainbow-retour-bande.md)) : engagé en permanence, aucun utilisateur ne pourrait en créer une hors fenêtre => contrôle à revoir.
- Hors fenêtre : le kill switch est global, le lever pour un seul utilisateur l'ouvre à tous. À trancher : retour uniquement à la passe planifiée, ou levée limitée à un utilisateur.
