---
statut: gap
vérifié_le: 2026-12-14
modifié_le: 2026-12-18
empreinte: 5cbb62631e
---
# Rainbow DCA ATR — chantiers ouverts

Vérifié le : 2026-12-14 (contrôle ciblé code + décisions de Clem). Objectif n°1 du projet : **automatiser le DCA intelligent** (achats/ventes réels). Cette page liste ce qui sépare l'état actuel de cet objectif. Sauf mention « fait », rien ici n'est implémenté.

## État de la chaîne

| Brique | État |
|---|---|
| Moteur Rainbow ATR (pine v4 = source de vérité, port Java) | fait — découpé en couches L1 bornes / L2 `step` pur + `RainbowAtrState` / L3 `AthReference` / L4 `Sizer` (référence seulement) ; état et ATH persistés par Affectation / actif (`RainbowLiveEngineState`, `RainbowAthReference`) — [`04a`](../architecture/04a-rainbow-dca-atr.md) |
| Paramétrage par actif et par trend (Bull / Bear) | fait pour BTC, ETH, PAXG : presets système de base (« Trend de base », « <ACTIF> Bull », « <ACTIF> Bear », jeux du pine v4 repris en Java), installés par défaut dans l'Affectation de chaque utilisateur (jouée dès qu'un lien la référence). Réglages PAXG ajustés à la main par Clem |
| Trend simple (`TrendAnalyzer`, UP/DOWN/RANGE) | fait — [`09-trend.md`](../architecture/09-trend.md) |
| Client d'ordres Kraken | code et tests faits (`KrakenSpotOrderClient`, testeur d'ordre `validate`) ; 1ᵉʳ achat réel PAXG exécuté (route `USDC → BTC → PAXG`, cf. §5c). PAXG reste `NOT_TRADABLE_WITHOUT_FIAT` en direct (aucune paire stable) |
| Branchement Trend → jeu de paramètres | fait : Trend Mix (`TrendMixCalculator` = méga-pine `rainbow_trend_dca_v1.pine`, vérifié par Clem Java vs pine) choisit Bull/Bear à chaque bougie (`RainbowSetSelector`) ; état de la machine et ATH persistés ; branché au dry-run quotidien (presets `TREND_MIX`, [`08`](../architecture/08-rainbow-live.md)), pas à une exécution réelle |
| Run Rainbow quotidien 23:55 UTC (signal des presets actifs, page web ; sans simulation de wallet ni performance) | fait, tourne chaque jour sur le VPS — [`08`](../architecture/08-rainbow-live.md) |
| Candles du signal par lien (D1 natif 720 j, source = exchange du wallet) | fait et en prod (colonnes `live_candle_source` dans `V1__init.sql`, `ONE_TRADING` ajouté par V25) — [`08`](../architecture/08-rainbow-live.md). Reste : affichage page, ATH Trend Mix sur la source du lien — §8bis, [étude](../archive/etudes/etude-source-candles-provider-du-lien.md) |
| Recréation d'une base (Flyway + initializers) | fait : `V1__init.sql` généré, Flyway actif (baseline V1), défauts créés par les initializers (presets système de base) — [`operations/flyway.md`](../operations/flyway.md). données historiques (`candle`, `etf_flow_snapshot`) sauvegardées chaque semaine et rechargées au démarrage. **Ouvert** : sauvegarde récurrente de la branche décisionnelle (branche en pause) |
| Bande d'exposition, puissance, biais, onboarding | fait : modulation par lien, Réglages stratégiques, « Ajouter un actif », retour dans la bande (éteint par défaut) — [`08d`](../architecture/08d-rainbow-modulation.md), [`08f`](../architecture/08f-rainbow-retour-bande.md), cf. §3 |
| Influence macro | codée, en observation par défaut — §4 |
| Wallet réel (lecture seule) branché au preset live | fait : connecteurs, bindings, moteur sur vrai cash, page ; lecture OKX et Kraken vérifiée en réel (Home affiche PAXG Kraken) ; reste la bascule preset / `bagPercent` et les cas BLOCKED / UNAVAILABLE en conditions réelles, cf. §5 ; `WalletSnapshot` (branche décisionnelle) non branché — [`decision-to-order-gap.md`](decision-to-order-gap.md) |
| Exécution d'ordres réels | partiel : exécuteur, audit, kill switch, plafonds faits ; 1ᵉʳ ordre réel OKX (BTC-USDC) et vente via le testeur d'ordre validés, 1ᵉʳ achat réel PAXG sur Kraken (USDC → BTC → PAXG) exécuté depuis la Console, **en prod : mode `LIVE` déverrouillé, crons plan 23:58 / exécution 23:59 UTC actifs, DCA réel quotidien en cours depuis plus d'un mois** (ordres `FILLED` chaque jour dans le journal VPS) — [`../operations/scheduled-jobs.md`](../operations/scheduled-jobs.md), cf. §5c |

## 1. Paramétrage automatique d'un actif quelconque (priorité moindre)

Besoin : pouvoir ajouter n'importe quel actif, avec un système de paramétrage intelligent derrière. Constat : le bench d'optimisation automatique (`RainbowAtrRegimeBench`, coordinate ascent) donne des résultats décevants (paysage non monotone, ~30 paramètres couplés, jeux dégénérés « ne vend jamais ») ; les jeux Bull/Bear de BTC, ETH et PAXG (Kraken) ont été trouvés à la main sous TradingView. Le bench n'est donc **pas** la source des paramètres ([`calibration-rainbow-atr-v3-regime.md`](../calibration/calibration-rainbow-atr-v3-regime.md)). Approche testée puis abandonnée (2026-10-09) : bench automatique du Trend Mix (grille + walk-forward) et recherche automatique des jeux Bull/Bear, tous deux sans edge robuste hors échantillon — verdict dans [`etudes/etude-bench-auto-trend-mix-nouvel-actif.md`](../etudes/etude-bench-auto-trend-mix-nouvel-actif.md) §7. Un nouvel actif se règle donc à la main (Trend Mix par défaut puis jeux Bull/Bear sous TradingView) ; le harnais `TrendMixBenchMain` ([`09-trend.md`](../architecture/09-trend.md)) contrôle la qualité de la Trend.

## TODO : remettre le pine totalement à jour (plus tard)

Le Java a beaucoup évolué depuis `tools/pine/` : mise à niveau complète à prévoir. Écart connu : le pine conserve un verrou d'achat hérité quand le jeu actif n'a pas « achat bloqué après vente » (le Java l'abandonne).

## 2. Trend Mix : constantes à valider par actif

Le branchement Trend → jeux Bull/Bear est fait (cf. tableau). Décisions : Trend double **abandonnée** (2026-10-09) ; `RANGE` n'est pas un switch (la dernière direction décisive de la régression est mémorisée, repli sur le régime de la SMA) ; le jeu actif est réévalué chaque jour, y compris pendant un armement en cours.

Reste : les constantes du Trend Mix ont été réglées à la main sur BTC et servent par défaut à ETH et PAXG ; à valider par actif à l'œil sous le pine (le bench automatique n'apporte pas d'edge, cf. §1).

## 3. Bande d'exposition, puissance et biais

Implémenté (back et écrans). Design : l'utilisateur fixe une **bande** `[min, max]` d'exposition (actifs ÷ total), modulation des achats/ventes Rainbow uniquement dans les marges près des bornes (hors bande : achat ramené à 0 ou vente accentuée, **jamais d'ordre de rééquilibrage** : seul le Rainbow déclenche) ; **puissance** (un scalaire sur le montant) et **biais** achat/vente ; journal des modulateurs à chaque action ; paramètres globaux réglables par l'admin. Détail : [spec V1 §2, §4–§7](../etudes/spec-rainbow-v1-trend-global-exposition-risque-macro.md). S'applique dans `LiveSizing`, par lien. **Retour dans la bande** (bornes décalées + retour demandé par l'utilisateur, immédiat ou au prix limite) : codé, moteur éteint par défaut (interrupteur admin), cf. [`08f`](../architecture/08f-rainbow-retour-bande.md) ; sans lui ni signal de vente, l'exposition ne redescend pas. Un achat et une vente simultanés sur la même bougie sont aujourd'hui impossibles (la vente l'emporte).

## 4. Indicateurs macro et risque macro (à traiter prochainement)

- Fait : jauge Macro raccordée au Rainbow et au simulateur ([`08d`](../architecture/08d-rainbow-modulation.md#influence-macro)).
- À faire : mesurer Off / A / B / C à exposition égale avant de passer en `ACTIVE` ; calibrer les bornes de la jauge ; alarme Docteur si le score est indisponible ; juger la lecture sur PAXG (pensée pour le BTC) ; ETF flow et calendrier dans la jauge ; émetteur `MACRO_EVENT` ([notifications](notifications.md)). `riskCursor` reste orphelin.
- **TODO (Clem)** : régler les indicateurs sur les alts pour finir la macro.
- Mesure macro par phases bull/bear, modes plafond d'exposition (E à H) : [bench](../etudes/etude-bench-macro-plafond.md) ; reste à faire : régler le Rainbow à la main sur chaque actif avant de retester l'effet macro sur SOL/XRP/TAO.
- Inventaire des sources, historique disponible et périmètre V1 : [étude macro](../etudes/etude-macro-score-risque.md) ; [impacts du raccordement](../etudes/etude-raccordement-macro-rainbow.md).

## 5. Wallet réel et exécution

Hors Rainbow : branchement `WalletSnapshot`, sizing réel, composant d'exécution (dry-run obligatoire avant activation) — [`decision-to-order-gap.md`](decision-to-order-gap.md).

**Wallet réel du preset live — reste à vérifier** (la lecture OKX et Kraken est vérifiée en réel) :
- **Vérification réelle** : basculer le preset live et `bagPercent` et constater leur prise en compte au run suivant ; cas BLOCKED / UNAVAILABLE en conditions réelles.
- **Page** : le rendu JS n'est pas testé en navigateur (tests Java : API + conteneur + absence d'`innerHTML`) .
- **Hors lot** (plus tard) : token d'exchange, découverte automatique du wallet, alerte % de liquidité (§7), compte Funding OKX / Earn.

## 5b. Pages, navigation, charte graphique et credentials

Ordre voulu : d'abord boucler le fonctionnel du back, puis (pages existantes : [`11a`](../architecture/11a-front-pages.md)) :
- **Architecture des pages** : organisation et menus à consolider.
- **Charte graphique** à définir. Besoins d'interface déjà collectés (réglage des `asset_provider` depuis la GUI, affichage de la source des candles d'un lien) : [`../graphique/remarques-gui.md`](../graphique/remarques-gui.md).
- **Saisie des credentials d'exchange** : faite (clés TRADE et READ, [`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md)). Reste : gestion fine des wallets (renommer, désactiver).

## 5b-bis. Élargissement des exchanges disponibles (à faire)

OKX, Kraken, One Trading, Bitvavo, Revolut X et Gate EU sont gérés (soldes, carnet, frais, port d'ordres), Binance en données. Besoin (Clem, 2026-11-04) : continuer d'élargir.

À couvrir :
- **Connecteurs** : lecture des soldes (`ReadOnlyBalanceReader`), catalogue d'instruments, frais réels, carnet, historique des trades, port d'ordres (`service.execution.exchange`) par exchange ajouté.
- **Candles** : source D1 native par exchange (cf. §8bis), `asset_provider`.
- **Fee Test / chemin d'achat** : `PathFinder` et routes par exchange ; restrictions de compte (ex. EEA : paires USDT refusées).
- **UI** : page de gestion des Exchanges (liste, clés Read/Write) pilotée par la liste des exchanges supportés, comparateur de frais.
- **Étude préalable** : critères de choix des exchanges (API, paires USDC, frais, conformité UE), à cadrer avec Clem.

## 5c. Chemin d'achat via intermédiaire non stable (vérifié le 2026-10-12)

- **Constat** : PAXG n'a aucune paire spot en USDC/USDT sur Kraken (USD, EUR, XBT, ETH) ; la route sans fiat est `USDC → BTC → PAXG` (ETH chiffré, affiché, jamais choisi). Sur OKX, le compte EEA de Clem reçoit `51155` sur les paires USDT, USDT est exclu : seuls BTC et ETH (en USDC) sont achetables.
- **Déjà en place** : groupe USD = USDC, statuts `OK` / `TRADABLE_VIA_INTERMEDIARY` / `NOT_TRADABLE_WITHOUT_FIAT` + `routeKey` persistés sur le binding, clients Kraken lecture seule (TradeVolume, Depth), `PathFinder` multi-jambes, plan dry-run multi-jambes avec stock en transit (`TransitStock`). `ExecutionGuard` accepte `OK` et `TRADABLE_VIA_INTERMEDIARY`. Attendu : Kraken PAXG ⇒ `TRADABLE_VIA_INTERMEDIARY` (`USDC>BTC>PAXG`), BTC/ETH ⇒ `OK`.
- **Exécution multi-jambes codée** (retry borné de la jambe 2, stock en transit, validation par jambe, page) — [`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md). **1ᵉʳ achat réel PAXG minimal exécuté sous contrôle de Clem** (taux taker réel via `TradeVolume`, coût ≈ 0,8 % par jambe ⇒ Fee Test rouge à 0,8 % : le seuil se règle par `tradeio.execution.fee-test.red-pct`). **Reste** : vérifier le comportement de la jambe 2 sans BTC détenu. Hors périmètre : route ETH automatique, bascule automatique de route, ordre compensatoire, retrait/transfert API (jamais).
- **Lot B, étape a faite** (catalogue d'instruments, frais réels `trade-fee`, carnet, `PathFinder`, Fee Test, `GET …/bindings/{id}/path-quote` ; cf. [`../architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md)) : le chemin le moins coûteux est chiffré en lecture seule. 
- **Lot B, étape b faite** : plan d'ordres dry-run enregistré et affiché (job `ExecutionPlanJob` désactivé par défaut, bilan virtuel USDC, achats + ventes, `clOrdId` déterministes, expiration 5 min, mode global `OFF|DRY_RUN`, `LIVE` refusé au démarrage) — [`../architecture/10-execution-plan.md`](../architecture/10-execution-plan.md). 
- **Lots C1 (back-end) et C2 (panneau d'exécution sur la page) faits** : clé TRADE chiffrée, port d'ordres + client OKX (inactif par défaut), exécuteur avec réconciliation, audit append-only, kill switch, plafonds, double validation du 1ᵉʳ ordre — [`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md). **1ᵉʳ ordre réel validé (BTC-USDC, minimal) ; `LIVE` verrouillé par défaut dans `application.properties`, levé en prod.** **Reste** : filtrage du catalogue par instruments du compte ; chiffrement optionnel des clés READ ; plafonds absolus (30 USD par ordre, 100 USD par jour, constantes) et multiplicateurs relatifs (table `execution_control`, SQL seulement) à rendre configurables par utilisateur dans la page, avec avertissement à l'approche des seuils.

## 5d. Carry des mises sous le minimum du provider (fait ; reste `INSUFFICIENT_FUNDS`)

- **Fait** : un achat `BELOW_MIN` est reporté et cumulé jusqu'à ce que l'ordre passe ; remis à zéro si le base amount du preset change ; pas de sur-achat ; seul `BELOW_MIN` côté achat déclenche le report (vente et autres blocages : carry inchangé). Cf. [`../architecture/10-execution-plan.md`](../architecture/10-execution-plan.md) § Carry. Exposé en lecture (`carryInUsd` / `carryOutUsd` par actif du plan).
- **Fait (affichage)** : notification `CARRY` (une par lien tant que le report dure, clôturée à l'achat), puce « Carry » sur le lien (Actifs gérés), « repris / reporté » par exécution (Journal), carte Accueil. Pas d'interrupteur : le carry reste automatique (décision 2026-12-06, option « afficher seulement »).
- **Fait** (2026-12-18) : reliquat d'exécution reporté, reset du carry (lien / global), alarme Docteur `CARRY`, messages du Journal : [`../decisions/carry-reliquat-reset-surveillance.md`](../decisions/carry-reliquat-reset-surveillance.md). **Reste** : un rejet sans aucun remplissage n'est pas reporté (pas de carry sur manque de fonds) ; un reset fait après la création du plan du jour n'agit qu'au plan suivant. Aucun carry sur `INSUFFICIENT_FUNDS` (décision 2026-12-06) ; TODO différé : détecter le retour des fonds, prévenir qu'un carry va être joué, permettre de l'annuler. Écart connu : le carry n'est remis à zéro que si le `baseAmount` du **preset** change, pas celui du lien (`OrderPlanService.carryInOf`) ; l'UI le signale.

## 6. Preset Bull PAXG

Constat du 2026-10-05 : trop de ventes, le bag ne gonfle pas. Réglage manuel par Clem (pas de chantier de code).

## 6b. Presets système et Stratégie Wallet (reste à faire)

Fait : presets système de base et Affectations (cf. [`architecture/08`](../architecture/08-rainbow-live.md)). Reste :
- **Gestion admin des presets système** : aujourd'hui créés une seule fois par l'Initializer ; prévoir leur édition et leur révision côté System, et l'Espace Expert pour les presets des utilisateurs ([`../etudes/etude-espace-expert.md`](../etudes/etude-espace-expert.md)).
- **Stratégie Wallet** : niveau portefeuille avec vue globale des actifs (capital commun, priorités, exposition) — aujourd'hui portés par les bindings (`priority`, `bagPercent`) et le `CashLedger`.
- **Page** : afficher l'historique des changements d'Affectation (`GET /preset-events`) ; l'API existe, pas d'écran.

## 8bis. Source des candles du Rainbow : limites assumées

Signal par lien sur l'exchange du wallet, D1 natif sur 720 j ([`../architecture/04-market-data.md`](../architecture/04-market-data.md#chemin-d1-natif-rainbow-getdailydatasetforasset), [`../architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md)). Limites connues :
- **720 j d'historique** : suffit pour l'ATH de BTC, ETH, PAXG. Un actif sans ATH depuis 720 j est considéré mort. Si un actif exige plus de 720 j, il faudra agir (le complément Binance s'arrête à 720 j). Limite du complément : cotations différentes (`PAXGUSDT` vs `PAXGUSD`), un ATH tombant dans la partie Binance contaminerait le signal de l'autre exchange ; recalage des prix au raccord à étudier.
- **Trend Mix** : machine d'état unique par Affectation, signal partagé entre ses liens (WARN + lien marqué substitué si les sources diffèrent). L'ATH de référence du Trend Mix (`rainbow_ath_reference`, par actif) reste amorcé sur l'historique complet Binance, pas sur la source du lien.
- **Page web** : `candleSource` / `candleSourceSubstituted` sont persistés sur le snapshot du lien mais pas encore affichés.

## 10. Onboarding : limites assumées
- **Carry** : changer le `baseAmount` d'un lien ne remet pas le carry du plan d'ordres à zéro (le reset manuel existe).
- **Déclenchement** : la liaison est un bouton (carte « Démarrage ») ; la sauvegarde d'une clé TRADE ne lie pas automatiquement.
- **Bande** : proposition neutre (pas de profil utilisateur) ; pas de borne par le minimum du catalogue, seulement un avertissement `BELOW_MIN`.

§7-9 et §11-13 (intentions, idées) : [`rainbow-dca-idees.md`](rainbow-dca-idees.md).
