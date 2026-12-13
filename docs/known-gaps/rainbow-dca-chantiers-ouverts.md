---
statut: gap
vérifié_le: 2026-10-11
modifié_le: 2026-12-13
empreinte: 1286f8bf20
---
# Rainbow DCA ATR — chantiers ouverts

Vérifié le : 2026-10-11 (code + décisions de Clem). Objectif n°1 du projet : **automatiser le DCA intelligent** (achats/ventes réels). Cette page liste ce qui sépare l'état actuel de cet objectif. Sauf mention « fait », rien ici n'est implémenté.

## État de la chaîne

| Brique | État |
|---|---|
| Moteur Rainbow ATR (pine v4 = source de vérité, port Java) | fait — découpé en couches L1 bornes / L2 `step` pur + `RainbowAtrState` / L3 `AthReference` / L4 `Sizer` (référence seulement) ; état et ATH persistés par Affectation / actif (`RainbowLiveEngineState`, `RainbowAthReference`) — [`04-market-data.md`](../architecture/04-market-data.md) |
| Paramétrage par actif et par trend (Bull / Bear) | fait pour BTC, ETH, PAXG : presets système de base (« Trend de base », « <ACTIF> Bull », « <ACTIF> Bear », jeux du pine v4 repris en Java), installés par défaut dans l'Affectation de chaque utilisateur (jouée dès qu'un lien la référence). Réglages PAXG ajustés à la main par Clem |
| Trend simple (`TrendAnalyzer`, UP/DOWN/RANGE) | fait — [`09-trend.md`](../architecture/09-trend.md) |
| Client d'ordres Kraken | code et tests faits (`KrakenSpotOrderClient`, testeur d'ordre `validate`) ; 1ᵉʳ achat réel PAXG exécuté (route `USDC → BTC → PAXG`, cf. §5c). PAXG reste `NOT_TRADABLE_WITHOUT_FIAT` en direct (aucune paire stable) |
| Branchement Trend → jeu de paramètres | fait : Trend Mix (`TrendMixCalculator` = méga-pine `rainbow_trend_dca_v1.pine`, vérifié par Clem Java vs pine) choisit Bull/Bear à chaque bougie (`RainbowSetSelector`) ; état de la machine et ATH persistés ; branché au dry-run quotidien (presets `TREND_MIX`, [`08`](../architecture/08-rainbow-live.md)), pas à une exécution réelle |
| Run Rainbow quotidien 23:55 UTC (signal des presets actifs, page web ; sans simulation de wallet ni performance) | fait, tourne chaque jour sur le VPS — [`08`](../architecture/08-rainbow-live.md) |
| Candles du signal par lien (D1 natif 720 j, source = exchange du wallet) | fait et en prod (colonnes `live_candle_source` dans `V1__init.sql`, `ONE_TRADING` ajouté par V25) — [`08`](../architecture/08-rainbow-live.md). Reste : affichage page, ATH Trend Mix sur la source du lien — §8bis, [étude](../etudes/etude-source-candles-provider-du-lien.md) |
| Recréation d'une base (Flyway + initializers) | fait : `V1__init.sql` généré, Flyway actif (baseline V1), défauts créés par les initializers (presets système de base) — [`operations/flyway.md`](../operations/flyway.md). données historiques (`candle`, `etf_flow_snapshot`) sauvegardées chaque semaine et rechargées au démarrage. **Ouvert** : sauvegarde récurrente de la branche décisionnelle (branche en pause) |
| Bande d'exposition, puissance, biais, onboarding | fait : modulation par lien, Réglages stratégiques, « Ajouter un actif », retour dans la bande (éteint par défaut) — [`08d`](../architecture/08d-rainbow-modulation.md), [`08f`](../architecture/08f-rainbow-retour-bande.md), cf. §3 |
| Risque macro (`riskCursor`) | non fait — spec V1 §3 |
| Wallet réel (lecture seule) branché au preset live | fait : connecteurs, bindings, moteur sur vrai cash, page ; lecture OKX et Kraken vérifiée en réel (Home affiche PAXG Kraken) ; reste la bascule preset / `bagPercent` et les cas BLOCKED / UNAVAILABLE en conditions réelles, cf. §5 ; `WalletSnapshot` (branche décisionnelle) non branché — [`decision-to-order-gap.md`](decision-to-order-gap.md) |
| Exécution d'ordres réels | partiel : exécuteur, audit, kill switch, plafonds faits ; 1ᵉʳ ordre réel OKX (BTC-USDC) et vente via le testeur d'ordre validés, 1ᵉʳ achat réel PAXG sur Kraken (USDC → BTC → PAXG) exécuté depuis la Console, **en prod : mode `LIVE` déverrouillé, crons plan 23:58 / exécution 23:59 UTC actifs, DCA réel quotidien en cours depuis plus d'un mois** (ordres `FILLED` chaque jour dans le journal VPS) — [`../operations/scheduled-jobs.md`](../operations/scheduled-jobs.md), cf. §5c |

## 1. Paramétrage automatique d'un actif quelconque (priorité moindre)

Besoin : pouvoir ajouter n'importe quel actif, avec un système de paramétrage intelligent derrière. Constat : le bench d'optimisation automatique (`RainbowAtrRegimeBench`, coordinate ascent) donne des résultats décevants (paysage non monotone, ~30 paramètres couplés, jeux dégénérés « ne vend jamais ») ; les jeux Bull/Bear de BTC, ETH et PAXG (Kraken) ont été trouvés à la main sous TradingView. Le bench n'est donc **pas** la source des paramètres ([`calibration-rainbow-atr-v3-regime.md`](../calibration/calibration-rainbow-atr-v3-regime.md)). Approche testée puis abandonnée (2026-10-09) : bench automatique du Trend Mix (grille + walk-forward) et recherche automatique des jeux Bull/Bear, tous deux sans edge robuste hors échantillon — verdict dans [`etudes/etude-bench-auto-trend-mix-nouvel-actif.md`](../etudes/etude-bench-auto-trend-mix-nouvel-actif.md) §7. Un nouvel actif se règle donc à la main (Trend Mix par défaut puis jeux Bull/Bear sous TradingView) ; le harnais `TrendMixBenchMain` ([`09-trend.md`](../architecture/09-trend.md)) contrôle la qualité de la Trend.

## 2. Trend Mix : constantes à valider par actif

Le branchement Trend → jeux Bull/Bear est fait (cf. tableau). Décisions : Trend double **abandonnée** (2026-10-09) ; `RANGE` n'est pas un switch (la dernière direction décisive de la régression est mémorisée, repli sur le régime de la SMA) ; le jeu actif est réévalué chaque jour, y compris pendant un armement en cours.

Reste : les constantes du Trend Mix ont été réglées à la main sur BTC et servent par défaut à ETH et PAXG ; à valider par actif à l'œil sous le pine (le bench automatique n'apporte pas d'edge, cf. §1).

## 3. Bande d'exposition, puissance et biais

Implémenté (back et écrans). Design : l'utilisateur fixe une **bande** `[min, max]` d'exposition (actifs ÷ total), modulation des achats/ventes Rainbow uniquement dans les marges près des bornes (hors bande : achat ramené à 0 ou vente accentuée, **jamais d'ordre de rééquilibrage** : seul le Rainbow déclenche) ; **puissance** (un scalaire sur le montant) et **biais** achat/vente ; journal des modulateurs à chaque action ; paramètres globaux réglables par l'admin. Détail : [spec V1 §2, §4–§7](../etudes/spec-rainbow-v1-trend-global-exposition-risque-macro.md). S'applique dans `LiveSizing`, par lien. **Retour dans la bande** (bornes décalées + retour demandé par l'utilisateur, immédiat ou au prix limite) : codé, moteur éteint par défaut (interrupteur admin), cf. [`08f`](../architecture/08f-rainbow-retour-bande.md) ; sans lui ni signal de vente, l'exposition ne redescend pas. Un achat et une vente simultanés sur la même bougie sont aujourd'hui impossibles (la vente l'emporte).

## 4. Indicateurs macro et risque macro (à traiter prochainement)

Priorité (Clem, 2026-12-12) : à gérer assez prochainement — implémentation et raccordement des indicateurs macro.

- Existant : indicateurs / opinions macro dans la branche décisionnelle (DXY, SP500, NASDAQ, ETF flow…), calendrier macro (MCP + modulation de confidence), non raccordés au Rainbow ([`05-external-providers.md`](../architecture/05-external-providers.md)).
- Jauges Macro et Crypto/BTC (-1 → +1) calculées et archivées, en observation ([`17`](../architecture/17-lecture-marche.md#jauges-continues-marketgauges)).
- À faire : compléter les indicateurs manquants (ETF flow, calendrier), choisir la ou les jauges et le sens de l'effet (frein à l'achat seul ou aussi vente), raccordement au Rainbow via `riskCursor` (0-10, persisté, orphelin) ; émetteur `MACRO_EVENT` ([notifications](notifications.md)). Design : [spec V1 §3](../etudes/spec-rainbow-v1-trend-global-exposition-risque-macro.md).
- Inventaire des sources, historique disponible et périmètre V1 : [étude macro](../etudes/etude-macro-score-risque.md).

## 5. Wallet réel et exécution

Hors Rainbow : branchement `WalletSnapshot`, sizing réel, composant d'exécution (dry-run obligatoire avant activation) — [`decision-to-order-gap.md`](decision-to-order-gap.md).

**Wallet réel du preset live — reste à vérifier** (la lecture OKX et Kraken est vérifiée en réel) :
- **Vérification réelle** : basculer le preset live et `bagPercent` et constater leur prise en compte au run suivant ; cas BLOCKED / UNAVAILABLE en conditions réelles.
- **Page** : le rendu JS n'est pas testé en navigateur (tests Java : API + conteneur + absence d'`innerHTML`) .
- **Clôture du lot** : après le « Point » avec Clem, la roadmap `wallet-reel` reste en `docs/prompts/` (trace de la réflexion) ; les prompts d'implémentation exécutés sont déjà supprimés.
- **Hors lot** (plus tard) : token d'exchange, découverte automatique du wallet, alerte % de liquidité (§7), compte Funding OKX / Earn.

## 5b. Pages, navigation, charte graphique et saisie des credentials (non fait)

Ordre voulu : d'abord boucler le fonctionnel du back, puis :
- **Architecture des pages** : définir les pages, leur organisation, les menus.
- **Charte graphique** à définir. Besoins d'interface déjà collectés (réglage des `asset_provider` depuis la GUI, affichage de la source des candles d'un lien) : [`../graphique/remarques-gui.md`](../graphique/remarques-gui.md).
- **Saisie des credentials d'exchange** : faite pour la clé **TRADE OKX** (page `/admin`, onglet Credentials, `POST /api/credentials/trade`, cf. [`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md)). Saisie des clés **READ** : `POST /api/credentials/read` (chiffrées, wallet créé). Reste à faire : autres exchanges que OKX/Kraken, gestion fine des wallets (renommer, désactiver).

## 5b-bis. Élargissement des exchanges disponibles (à faire)

Aujourd'hui seuls OKX et Kraken (lecture + ordres) et Binance (lecture, données) sont gérés. Besoin (Clem, 2026-11-04) : élargir la liste des exchanges proposés aux utilisateurs.

À couvrir :
- **Connecteurs** : lecture des soldes (`ReadOnlyBalanceReader`), catalogue d'instruments, frais réels, carnet, historique des trades, port d'ordres (`service.execution.exchange`) par exchange ajouté.
- **Candles** : source D1 native par exchange (cf. §8bis), `asset_provider`.
- **Fee Test / chemin d'achat** : `PathFinder` et routes par exchange ; restrictions de compte (ex. EEA : paires USDT refusées).
- **UI** : page de gestion des Exchanges (liste, clés Read/Write) pilotée par la liste des exchanges supportés, comparateur de frais.
- **Étude préalable** : critères de choix des exchanges (API, paires USDC, frais, conformité UE), à cadrer avec Clem.

## 5c. Chemin d'achat via intermédiaire non stable (vérifié le 2026-10-12)

- **Constat** : PAXG n'a aucune paire spot en USDC/USDT sur Kraken (USD, EUR, XBT, ETH) ; la route sans fiat est `USDC → BTC → PAXG` (ETH chiffré, affiché, jamais choisi). Sur OKX, le compte EEA de Clem reçoit `51155` sur les paires USDT, USDT est exclu : seuls BTC et ETH (en USDC) sont achetables.
- **Déjà en place** : groupe USD = USDC, statuts `OK` / `TRADABLE_VIA_INTERMEDIARY` / `NOT_TRADABLE_WITHOUT_FIAT` + `routeKey` persistés sur le binding, clients Kraken lecture seule (TradeVolume, Depth), `PathFinder` multi-jambes, plan dry-run multi-jambes avec stock en transit (`TransitStock`). `ExecutionGuard` refuse tout sauf `OK`. Attendu : Kraken PAXG ⇒ `TRADABLE_VIA_INTERMEDIARY` (`USDC>BTC>PAXG`), BTC/ETH ⇒ `OK`.
- **Exécution multi-jambes codée** (retry borné de la jambe 2, stock en transit, validation par jambe, page) — [`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md). **1ᵉʳ achat réel PAXG minimal exécuté sous contrôle de Clem** (taux taker réel via `TradeVolume`, coût ≈ 0,8 % par jambe ⇒ Fee Test rouge à 0,8 % : le seuil se règle par `tradeio.execution.fee-test.red-pct`). **Reste** : vérifier le comportement de la jambe 2 sans BTC détenu. Hors périmètre : route ETH automatique, bascule automatique de route, ordre compensatoire, retrait/transfert API (jamais).
- **Lot B, étape a faite** (catalogue d'instruments, frais réels `trade-fee`, carnet, `PathFinder`, Fee Test, `GET …/bindings/{id}/path-quote` ; cf. [`../architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md)) : le chemin le moins coûteux est chiffré en lecture seule. 
- **Lot B, étape b faite** : plan d'ordres dry-run enregistré et affiché (job `ExecutionPlanJob` désactivé par défaut, bilan virtuel USDC, achats + ventes, `clOrdId` déterministes, expiration 5 min, mode global `OFF|DRY_RUN`, `LIVE` refusé au démarrage) — [`../architecture/10-execution-plan.md`](../architecture/10-execution-plan.md). 
- **Lots C1 (back-end) et C2 (panneau d'exécution sur la page) faits** : clé TRADE chiffrée, port d'ordres + client OKX (inactif par défaut), exécuteur avec réconciliation, audit append-only, kill switch, plafonds, double validation du 1ᵉʳ ordre — [`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md). **1ᵉʳ ordre réel validé (BTC-USDC, minimal) ; `LIVE` verrouillé par défaut dans `application.properties`, levé en prod.** **Reste** : filtrage du catalogue par instruments du compte ; chiffrement optionnel des clés READ ; plafonds absolus (30 USD par ordre, 100 USD par jour, constantes) et multiplicateurs relatifs (table `execution_control`, SQL seulement) à rendre configurables par utilisateur dans la page, avec avertissement à l'approche des seuils.

## 5d. Carry des mises sous le minimum du provider (fait ; reste `INSUFFICIENT_FUNDS`)

- **Fait** : un achat `BELOW_MIN` est reporté et cumulé jusqu'à ce que l'ordre passe ; remis à zéro si le base amount du preset change ; pas de sur-achat ; seul `BELOW_MIN` côté achat déclenche le report (vente et autres blocages : carry inchangé). Cf. [`../architecture/10-execution-plan.md`](../architecture/10-execution-plan.md) § Carry. Exposé en lecture (`carryInUsd` / `carryOutUsd` par actif du plan).
- **Fait (affichage)** : notification `CARRY` (une par lien tant que le report dure, clôturée à l'achat), puce « Carry » sur le lien (Actifs gérés), « repris / reporté » par exécution (Journal), carte Accueil. Pas d'interrupteur : le carry reste automatique (décision 2026-12-06, option « afficher seulement »).
- **Reste** : pas de report des échecs d'exécution réelle (`PARTIAL` / `FAILED`) : l'échec reste visible. Aucun carry sur `INSUFFICIENT_FUNDS` (décision 2026-12-06) ; TODO différé : détecter le retour des fonds, prévenir qu'un carry va être joué, permettre de l'annuler. Écart connu : le carry n'est remis à zéro que si le `baseAmount` du **preset** change, pas celui du lien (`OrderPlanService.carryInOf`) ; l'UI le signale.

## 6. Preset Bull PAXG

Constat du 2026-10-05 : trop de ventes, le bag ne gonfle pas. Réglage manuel par Clem (pas de chantier de code).

## 6b. Presets système et Stratégie Wallet (reste à faire)

Fait : presets système de base et Affectations (cf. [`architecture/08`](../architecture/08-rainbow-live.md)). Reste :
- **Gestion admin des presets système** : aujourd'hui créés une seule fois par l'Initializer ; prévoir leur édition et leur révision côté System, et l'Espace Expert pour les presets des utilisateurs ([`../etudes/etude-espace-expert.md`](../etudes/etude-espace-expert.md)).
- **Stratégie Wallet** : niveau portefeuille avec vue globale des actifs (capital commun, priorités, exposition) — aujourd'hui portés par les bindings (`priority`, `bagPercent`) et le `CashLedger`.
- **Page** : afficher l'historique des changements d'Affectation (`GET /preset-events`) ; l'API existe, pas d'écran.

## 7. Interface utilisateur : modes et alertes (intentions, pas de code)

- **Modes de réglage** par utilisateur (choix stocké en base, sélecteur déjà présent sur la page) : *Expert* (tous les paramètres, Trend Mix et jeux Bear/Bull éditables) est livré ; restent *Auto*, *Simple* (curseurs seulement) et *Avancé* (paramètres les plus influents). Un bench en ligne (comparable au pinescript sous TradingView) est envisagé pour chacun des modes.
- **Alerte utilisateur** quand le portefeuille devient pleinement exposé (plus de stablecoin disponible) : inviter à ajouter des fonds. Dépend du vrai wallet et du curseur d'exposition.

## 8. Fee Test et jugement des benchs utilisateur (intentions, pas de code)

- **Fee Test** : fait pour le chemin d'achat (étape a du lot B, `FeeTest` + `path-quote`) : coût total (frais réels + demi-spread + slippage) < 0,2 % GREEN, jusqu'à 0,8 % WARNING, au-delà RED. Reste à brancher : test à la sélection d'une paire dans le formulaire, extension aux autres connexions.
- Extensible aux « Bench online » ; à terme, un système qui juge les benchs des utilisateurs, surtout ceux à PnL négatif.
- Contexte chiffré : [`etudes/etude-trading-stablecoin-frais-btc-eth-paxg.md`](../etudes/etude-trading-stablecoin-frais-btc-eth-paxg.md).
- **Token de l'exchange** (OKB chez OKX, KRAKEN chez Kraken…) : détenir ce token donne souvent une remise sur les frais. Le Fee Test le signale à l'utilisateur (palier actuel, économie potentielle). Option plus tard : achat automatique d'une petite quantité du token pour couvrir/réduire les frais — nécessite l'exécution réelle, donc hors lecture seule. Les remises et seuils sont à vérifier par exchange.
- **Liens stratégie / provider / actif : points ouverts.** Nom définitif remplaçant « binding » ; clé du lien (provider, actif) vs (wallet, actif) ; `Strategy` comme entité distincte ; état moteur indépendant par lien (aujourd'hui partagé par Affectation). Cf. [`../etudes/etude-liens-strategie-provider-actif.md`](../etudes/etude-liens-strategie-provider-actif.md) §6.

## 8bis. Source des candles du Rainbow : limites assumées

Signal par lien sur l'exchange du wallet, D1 natif sur 720 j ([`../architecture/04-market-data.md`](../architecture/04-market-data.md#chemin-d1-natif-rainbow-getdailydatasetforasset), [`../architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md)). Limites connues :
- **720 j d'historique** : suffit pour l'ATH de BTC, ETH, PAXG. Un actif sans ATH depuis 720 j est considéré mort. Si un actif exige plus de 720 j, il faudra agir (le complément Binance s'arrête à 720 j). Limite du complément : cotations différentes (`PAXGUSDT` vs `PAXGUSD`), un ATH tombant dans la partie Binance contaminerait le signal de l'autre exchange ; recalage des prix au raccord à étudier.
- **Trend Mix** : machine d'état unique par Affectation, signal partagé entre ses liens (WARN + lien marqué substitué si les sources diffèrent). L'ATH de référence du Trend Mix (`rainbow_ath_reference`, par actif) reste amorcé sur l'historique complet Binance, pas sur la source du lien.
- **Page web** : `candleSource` / `candleSourceSubstituted` sont persistés sur le snapshot du lien mais pas encore affichés.

## 9. Jonglage entre actifs (idée future, non faite)

Au lieu de repasser par USDC, utiliser un actif comme monnaie de cotation d'un autre : acheter BTC avec le Rainbow BTC/USDC, puis PAXG avec le Rainbow **PAXG/BTC** (pas PAXG/USDC). Complexe (capital commun multi-cotations, presets sur ratios) : après la passerelle non stable ([`../etudes/etude-passerelle-actif-non-stable.md`](../etudes/etude-passerelle-actif-non-stable.md)).

Point PAXG (2026-10-12) : pour l'instant le signal et l'exécution PAXG restent sur PAXG/USDC (route `USDC -> BTC -> PAXG` déjà complète). Lire le signal sur PAXG/BTC (cotation de la jambe 2) est un dilemme à traiter dans une étude à part entière ; le Rainbow PAXG se comportant très différemment selon le provider (constat TradingView), cette étude suppose d'abord la source de candles propre au lien ([`../etudes/etude-source-candles-provider-du-lien.md`](../etudes/etude-source-candles-provider-du-lien.md)).

## 10. Onboarding : limites assumées
- **Carry** : changer le `baseAmount` d'un lien ne remet pas le carry du plan d'ordres à zéro.
- **Déclenchement** : la liaison est un bouton (carte « Démarrage ») ; la sauvegarde d'une clé TRADE ne lie pas automatiquement.
- **Bande** : proposition neutre (pas de profil utilisateur) ; pas de borne par le minimum du catalogue, seulement un avertissement `BELOW_MIN`.

## 11. Chaîner les traitements quotidiens plutôt que des crons indépendants (étude à faire)

Idée de Clem (2026-10-19). Aujourd'hui la chaîne quotidienne repose sur des crons séparés : passe Rainbow `tradeio.rainbow-live.pass-2355-cron` (23:55 UTC), plan d'ordres `tradeio.execution.plan-cron` (23:58), exécution `tradeio.execution.run-cron` (désactivé). Chaque étape est calée sur une heure fixe, sans savoir si la précédente est terminée.

Question : vaut-il mieux enchaîner les étapes (la fin de l'une déclenche la suivante) ?

Risque à étudier : si une étape devient plus longue (plus d'actifs, de liens, de providers, candles lentes ; la passe prend déjà ~8 s pour 3 presets), l'étape suivante peut démarrer alors que la précédente n'est pas finie et lire des runs incomplets. Les plans d'ordres expirent 5 min après leur création (`plan-ttl=PT5M`) : un enchaînement par cron doit donc rester dans cette fenêtre, ce que le chaînage garantirait mieux.

À couvrir par l'étude : orchestrateur unique ou événements, comportement en cas d'échec d'une étape (arrêt de la chaîne ou poursuite), reprise, idempotence, observabilité, lien avec le kill switch et le `DecisionOrchestrator` (cron 06:00).

## 12. Bascule automatique fiat → USDC (idée)

Idée de Clem (2026-12-07) : convertir automatiquement le fiat arrivé sur l'exchange en USDC pour engager les virements automatiques dans le moteur. Faisabilité, conception et points à trancher : [`etude-bascule-fiat-usdc`](../etudes/etude-bascule-fiat-usdc.md).

## 13. Retour dans la bande : bornes Rainbow décalées (idée écartée pour l'instant)

Idée de Clem (2026-12-08), non faite, à ne pas oublier : décaler les bornes de prix du Rainbow selon le dépassement de la bande d'exposition, pour que le Rainbow déclenche plus tôt de lui-même (mécanisme « A » de la [décision](../decisions/modulation-exposition-puissance.md)). Le retour actif (mécanisme C) est codé, éteint par défaut : [`08f`](../architecture/08f-rainbow-retour-bande.md).

À cadrer avant tout code : sens exact (bornes de prix du Rainbow, pas marge d'exposition), effet sur le signal (pine `tools/pine/rainbow_dca_v3_atr_moon.pine`, preset), parité live/rejeu, extinction par défaut. Reprise conseillée après le premier retour réel.
