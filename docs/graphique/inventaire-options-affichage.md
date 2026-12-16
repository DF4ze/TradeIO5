---
statut: courant
vérifié_le: 2026-11-06
modifié_le: 2026-12-16
empreinte: 2498f3fc87
---
# Inventaire GUI — actions utilisateur et informations affichées

Vérifié le : 2026-11-06 (sources : [`../api/rest-endpoints.md`](../api/rest-endpoints.md), [`../architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md), [`../architecture/10-execution-plan.md`](../architecture/10-execution-plan.md), [`../architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md), [`../architecture/09-trend.md`](../architecture/09-trend.md), [`../etudes/etude-architecture-interface.md`](../etudes/etude-architecture-interface.md)).

But : liste unique de **ce sur quoi l'utilisateur peut agir** et de **ce que le back remonte à l'affichage**, pour travailler les maquettes sans rouvrir les autres docs. Les docs sources font foi ; en cas de doute, y retourner. Toute évolution des endpoints, DTO ou réglages doit être répercutée ici (et un élément implémenté passe de « à implémenter » à disponible).

Légende : **[OK]** disponible côté back (API) · **[GUI]** déjà un écran dans `/app` · **[Prévu]** décrit dans l'étude d'interface, écran non construit (back disponible) · **[À implémenter]** absent du back (aucun endpoint ni modèle) : à construire pour que la maquette soit réalisable. Récapitulatif : §6.

Vocabulaire : « actif » (utilisateur) = **lien/binding** (technique : actif × wallet) ; « preset » = jeu de paramètres (Trend ou Rainbow) ; « Affectation » = un preset Trend + un Rainbow UP + un Rainbow DOWN pour un actif, nommée ; plusieurs par actif (Système commune « BTC Système », lecture seule, et les vôtres) ; chaque lien en joue une. Actifs gérés : **BTC, ETH, PAXG**. Jour = jour UTC ; une passe quotidienne à 23:55 UTC (signal), plan à 23:58.

---

## 1. Actions utilisateur

Tout est scopé à l'utilisateur connecté (JWT cookie) ; ressource d'un autre user ou inexistante ⇒ 404 ; erreurs `{error}` (400 validation, 404, 409 conflit). 401/403 ⇒ redirection `/login`.

### 1.1 Compte

| Action | Endpoint | Remarques |
|---|---|---|
| Connexion / déconnexion / inscription | `POST /api/auth/signinForm`, `GET /api/auth/signoutForm`, `POST /api/auth/signupForm` | formulaires uniquement ; rôles USER / MODERATOR / ADMIN ; connexion d'un compte archivé ⇒ restauré |
| Confirmer son adresse e-mail | `GET/POST /verify-email?token=` | public, bouton de confirmation ; adresse et état affichés en lecture seule dans Réglages utilisateur ; « Renvoyer le lien » si non vérifiée (heure du prochain envoi si temporisé) |
| Mot de passe oublié | `GET/POST /forgot-password`, `GET/POST /reset-password?token=` | public, lien sur la connexion ; saisie de l'adresse, réponse neutre |
| Changer son mot de passe | `POST /api/user/password`, `POST /api/user/password/reset-link` | carte « Mot de passe » de Réglages utilisateur : actuel + nouveau + confirmation, ou lien par e-mail |
| Accès agents (MCP) | `GET/POST /api/user/mcp-tokens`, `DELETE /api/user/mcp-tokens/{id}` | carte « Accès agents » de Réglages utilisateur : créer (nom), lister, révoquer (deux clics), copier token et configuration à la création ; absente en démo |
| Curseur de risque (0–10) | `GET/PUT /api/user/risk-cursor` | continu ; **non branché** à la modulation Rainbow |
| Saisir sa clé d'échange de lecture (soldes) | `POST /api/credentials/read` | `{provider OKX\|KRAKEN, apiKey, secretKey, passphrase (OKX), enabled?}` ; chiffrée, réponse sans secret ; crée ou rattache le wallet ; 409 sans clé maître serveur ; droit requis : lecture seule |
| Saisir sa clé d'échange TRADE | `POST /api/credentials/trade` | `{provider OKX\|KRAKEN, apiKey, secretKey, passphrase (OKX), enabled?}` ; réponse sans secret ; 409 sans clé maître serveur ; droits requis : créer/annuler des ordres, jamais retrait, restriction IP |
| Clés de lecture (maquette Réglages « clés lecture seule ») | — | **[À implémenter]** côté utilisateur |
| Plafonds utilisateur, alertes (maquette Réglages) | — | **[À implémenter]** |

### 1.2 Onboarding

| Action | Endpoint | Paramètres / effet |
|---|---|---|
| Choisir le wallet | `GET /api/rainbow-live/wallets` | `[{id, name, exchange}]` |
| Lier ses actifs | `POST /api/rainbow-live/onboarding/link` `{walletId}` | un lien **inactif** par actif sur l'Affectation de l'actif ; résultat par actif : `LINKED \| ALREADY_LINKED \| NOT_LINKED` + statut/raison ; rejouable |
| Étaler le cash sur N jours/mois | `GET /api/rainbow-live/onboarding/proposals?walletId=&days=` | `days` ∈ bornes admin (7–365, défaut `autonomyDays` = 90) ; lecture seule |
| Appliquer les montants proposés | `PUT /bindings/{id}` `{baseAmount}` | déclenchement **manuel** (rien ne se lie tout seul) |

[GUI] page **Ajouter un actif** (`/app/onboarding`) : actif → comparateur de frais de tous les exchanges (`GET /onboarding/path-quotes`) → montant de base par jour ; pas de choix de profil (le profil déjà paramétré s'applique, réglable dans Réglages). Page **Exchanges** (`/app/exchanges`) : clés lecture / écriture par exchange et actifs disponibles avec découverte et recherche (`GET /api/exchanges`, `GET /api/exchanges/{p}/assets`, `POST …/discover`, tests et suppressions : cf. [`../api/rest-endpoints.md`](../api/rest-endpoints.md)). Les actions ci-dessus (lier, proposer des montants) restent des endpoints sans écran dédié.

### 1.3 Liens (bindings) = « mes actifs »

Unique par (user, actif, wallet). `GET /api/rainbow-live/bindings`, `POST` (création), `GET/PUT/DELETE /{id}`. Création [GUI] seulement dans l'onglet Bindings de l'admin ; onboarding et « + Ajouter un actif » côté utilisateur = [Prévu].

| Réglage | Champ | Contraintes / effet |
|---|---|---|
| Wallet | `walletId` | du user ; clé unique (actif, wallet) ⇒ 409 si déjà lié |
| Montant de base du lien | `baseAmount` (> 0, fini) ; `resetBaseAmount=true` | vide = montant du preset Rainbow joué ; ne met à l'échelle que les **achats** ; modifier le montant du lien **ne remet pas** le carry à zéro (le carry n'est remis à zéro que si le `baseAmount` du preset change) ; l'UI le dit quand un carry est en cours |
| Achat minimum | `PUT /{id}` `minBuyUsd` (`resetMinBuy` pour retirer) | sous ce montant l'achat est reporté en carry |
| Part de la position offerte | `bagPercent` 0–100 (défaut 100) | dynamique : % de la position réelle que la stratégie peut vendre |
| Priorité de passage du cash | `priority` | défaut = rang d'actif (BTC 0, ETH 1, PAXG 2) ; ordre de consommation du cash commun |
| Affectation du lien | `PUT /{id}` `affectationId` | menu par lien (Actifs gérés), trié provider correspondant, Système, vôtres ; changer réinitialise le moteur de la nouvelle (rejeu à la passe suivante), rien n'est bloqué ; autre actif / incomplète ⇒ 400, autre utilisateur ⇒ 404 |
| Mode d'exécution | `PUT /{id}/execution` `{mode DISABLED\|SIMULATION\|ACTIVE}` | défaut **Désactivé** ; Simulation = chaîne complète jouée sans ordre (tag « Simulation » Journal / Actifs gérés) ; Actif n'envoie rien en soi ; la 1ʳᵉ activation arme automatiquement le 1ᵉʳ ordre réel. L'écran affiche d'abord exchange, chemin d'achat et Fee Test, puis une seule validation (activation + confirmation) |
| Confirmer le 1ᵉʳ ordre réel | `POST /{id}/confirm-first-live` | possible dès que l'exécution du lien est activée (sinon 409) ; enchaînée par l'écran avec l'activation |
| Vérifier la disponibilité | `GET /{id}/check` | appelle l'exchange (lecture seule), persiste le statut |
| Comparer les routes d'achat | `GET /{id}/path-quote?amount=` | lecture seule, `amount` > 0 USD |
| Supprimer le lien | `DELETE /{id}` | 204, l'Affectation reste |

Après création/modification, la réponse porte `{binding, check}` : un check KO n'empêche pas l'enregistrement.

### 1.4 Affectations

`GET /api/rainbow-live/affectations[?asset=]` (crée au passage les Affectations manquantes sur les presets système de base), `GET /affectations/{id}`.

| Action | Détail |
|---|---|
| Activation | pas de bascule : une Affectation est jouée si un lien non archivé la référence (`enabled` du DTO = dérivé, lecture seule) |
| Presets installés | Trend, Rainbow UP, Rainbow DOWN affichés avec leur origine (système / propre) ; leur édition relève de l'Espace Expert |

### 1.5 Modulation (curseurs)

`GET/PUT /api/user/modulation-settings` — corps complet obligatoire `{exposureMin, exposureMax, power, bias}` (+ `regulationMarginPct`) ; réponse `{settings, limits, profile}` : une modification réelle bascule le profil sur `CUSTOM`. `GET /api/user/modulation-settings/history` ⇒ `[{at, source PROFILE|MANUAL, profileBefore, profileAfter, before, after}]` (50 derniers). Neutre = 0 / 100 / 1 / 0. Pris en compte à la **passe suivante** (valeurs clampées aux bornes admin à ce moment-là).

| Curseur | Contrainte (limites admin lues dans `limits`) |
|---|---|
| Bande d'exposition mini / maxi (% de la valeur du wallet) | `0 ≤ min < max ≤ 100`, largeur ≥ `minBandWidthPts` (défaut 10, 5–50) ; trop étroite ⇒ élargie autour du centre (message à afficher) |
| Puissance | dans `[powerMin, powerMax]` (défaut 0,25–2) |
| Biais achat/vente | `\|biais\| ≤ biasMax` (défaut 0,5) |
| « Neutre » | remet 0/100/1/0 |

Effet : le Rainbow reste seul à acheter/vendre ; la modulation ne fait que changer les **quantités** (aucun ordre de rééquilibrage). [GUI] bloc « Modulation » (jauge 0–100 %, marges de régulation, repère d'exposition, curseurs).

### 1.6 Carry (mise sous le minimum du provider)

Aucune action dédiée : l'utilisateur **augmente sa mise** (`baseAmount` du lien) ou laisse le report s'accumuler. Affichage seul [OK] : puce « Carry » (Actifs gérés), « repris / reporté » (Journal), carte Accueil, notification `CARRY` ; pas d'interrupteur. `INSUFFICIENT_FUNDS` : écarté.

### 1.7 Ce que l'utilisateur ne peut PAS faire

Lancer une passe ou un plan, lever le kill switch, armer le 1ᵉʳ ordre réel, envoyer/annuler un ordre, régler `asset_provider`, modifier les bornes de modulation, retirer/transférer des fonds (jamais).

---

## 2. Informations remontées à l'affichage

Principe : l'affichage ne lit que la **base** (aucun appel exchange), sauf `check` et `path-quote` (déclenchés par l'utilisateur). Nombre manquant/NaN ⇒ « — ». Le soir (23:55) le signal est calculé sur la bougie D1 **encore ouverte** (valeurs provisoires), rafraîchi le lendemain sur la bougie clôturée ; l'action décidée reste figée.

### 2.1 Mode d'exécution (bandeau) — `GET /api/rainbow-live/execution-state`

`{mode OFF|DRY_RUN|LIVE, liveExecution (LIVE déverrouillé), killSwitch}`. Affichage seul. Bandeau « Simulation / exécution réelle verrouillée » tant que `liveExecution` est faux ; état d'alerte global.

### 2.2 Affectations — `AffectationDto`

`id, assetSymbol, name, enabled, complete, analysisWindowMonths, createdAt, updatedAt, trendPreset{id, name, origin}, rainbowUp{…}, rainbowDown{…}, tuning, globals, trendConfig?, runCount, firstRunDay?, lastRun{day, close, zone, actionType, actionAmountUsdc, actionQuantity, activeSet?, trendRegime?}`.
Badges : LIVE si liée à ≥ 1 lien ; colonne « Jeu · Trend » (preset Rainbow actif + régime UP/DOWN/RANGE du dernier run). Libellés de zones et énums via `GET /defaults` (`zones[{code,name,label}]`, `reentryModes`, `rangeMappings`).

Historique : `GET /preset-events[?asset=]` → `{type ENABLE|DISABLE|LIVE_SWITCH, presetBefore/After (id, nom), occurredAt, reason?}`.

Données du signal calculées en base mais **non exposées** par l'API (bloc `RainbowLivePassBlock`) : SMA, ATR, 5 bornes, distance ATH, facteurs achat/vente, armements/verrous/cooldown, réserve moon. Nécessaires pour tracer les **bandes Rainbow** du graphique : **[À implémenter]** (endpoint d'historique des runs).

### 2.3 Liens — `BindingDto`

`id, assetSymbol, affectationId, affectationName, walletId, walletName, exchange, bagPercent, priority, baseAmount?, tradability?, quoteMember?, routeKey?, minBuyUsd?, executionEnabled, executionMode, firstLiveArmed, firstLiveConfirmed`.
`tradability` = dernier `BindingCheck` : `OK, TRADABLE_VIA_INTERMEDIARY, NOT_TRADABLE_WITHOUT_FIAT, WALLET_DISABLED, CREDENTIAL_INVALID, PROVIDER_UNSUPPORTED, BALANCE_UNAVAILABLE, INSTRUMENT_UNAVAILABLE` (+ `message`, `ok`, `executable`, `blocked`). `TRADABLE_VIA_INTERMEDIARY` = route à deux jambes (ex. USDC → BTC → PAXG) : bandeau d'information.
État du 1ᵉʳ ordre réel : à confirmer (exécution activée) → validé.

### 2.4 Wallet réel et décision du jour — `GET /api/rainbow-live/live-wallet`

Une entrée par lien (`LiveAssetDto`) : champs du lien + `tradabilityMessage?`, `transit[{currency, quantity, finishSide BUY|SELL, createdAt}]` (stock intermédiaire en attente de la jambe 2) et `snapshot` (nul tant qu'aucune passe live) :

| Champ | Sens |
|---|---|
| `day`, `fetchedAt` | jour et heure de lecture des soldes |
| `status` | `OK \| UNAVAILABLE \| NOT_TRADABLE` |
| `cashUsd`, `cashByMember{USDC, USDT}` | cash du groupe USD (USDC) et détail |
| `positionQty`, `tradableQty` | position réelle ; part offerte (`bagPercent`) |
| `cashReserved` | cash déjà consommé par les actifs prioritaires |
| `blockReason` | `NONE, INSUFFICIENT_CASH, UNAVAILABLE, NOT_TRADABLE_WITHOUT_FIAT` (+ `BAND_LIMIT` quand la modulation ramène l'action à 0) |
| `liveActionType` | `BUY \| SELL \| NONE \| BLOCKED` |
| `liveActionAmountUsdc`, `liveActionQuantity` | action recommandée, **non exécutée** par la passe |
| `modulation` | journal JSON (cf. §2.5) |

Rendu : encart « Achat bloqué » (BLOCKED), avertissement « non tradable sans monnaie fiat », « Données indisponibles, aucune action » (UNAVAILABLE).

### 2.5 « Pourquoi ce montant ? » — `snapshot.modulation`

Montants du signal, puissance, biais, facteurs de côté (achat/vente), bande, exposition avant/après (`exposureStatus = UNKNOWN` si prix manquant ⇒ pas de modulation de bande), `l` haute/basse, facteurs de bande et produit, plafonds atteints, paramètres admin utilisés, montant final. Chaîne : montant du signal × puissance × (1 ± biais) × facteur de bande → plafond de produit → plafond dur d'exposition → cash/position.
Exposition : propre au wallet du lien (une bande appliquée par wallet) ; l'exchange est nommé dans le détail et dans le texte `BAND_LIMIT`.

### 2.6 Plan d'ordres — `GET /api/rainbow-live/execution-plans[?from=&to=]` et `/latest`

`PlanDto` : `id, day, revision, status, mode, totalCostPct, feeTestLevel, blockReason?, createdAt, expiresAt (5 min)`, + par actif `assets[{assetSymbol, action, outcome OK|BLOCKED|DISABLED|NO_ACTION, blockReason?, costPct, feeTestLevel, warning?, walletId, carryInUsd, carryOutUsd, steps[{rank, instId, side, ordType, sz, px, quoteAmount, clOrdId, feePct, spreadPct, slippagePct, estimation BOOK|TICKER}]}]`.
`/latest` ajoute après exécution : `executionBlockReason?` (`ACTIF:RAISON;…`), `executionStartedAt?`, `executionFinishedAt?`, et par étape `status, filledSz?, avgFillPx?, feeAmount?, feeCurrency?, receivedAmount?, receivedCurrency?, realSlippagePct?, lastError?`.
Chaque actif d'un plan porte `simulated` (lien en simulation : planifié, jamais exécuté). Statuts de plan : `PLANNED, BLOCKED, EXPIRED, DISABLED, EXECUTING, EXECUTED, PARTIAL, FAILED, CANCELLED` ; d'étape : `PLANNED, SUBMITTED, FILLED, PARTIAL, REJECTED, CANCELED, UNKNOWN`. Raisons de blocage de plan : `NO_PATH, BELOW_MIN, INSUFFICIENT_FUNDS_AFTER_FEES, NOT_TRADABLE_WITHOUT_FIAT, READING_UNAVAILABLE`. Raisons d'exécution : `COST_RED, COST_DRIFT, BELOW_MIN, REQUOTE_UNAVAILABLE, NO_BASE_AMOUNT, MODE_NOT_LIVE, KILL_SWITCH, PORT_UNAVAILABLE`…
Fee Test (coût total, somme brute des jambes) : `GREEN` < 0,2 % ≤ `WARNING` ≤ 0,8 % < `RED` (en %, jamais en bps). Mention « non envoyé » en DRY_RUN. Carry : `carryInUsd` / `carryOutUsd` par actif (badge « Reporté » + somme).

Audit : `GET /execution-plans/{id}/events?page=&size=` (≤ 100) → `{page, size, totalElements, items[{id, stepId?, clOrdId?, type, payload, createdAt}]}` ; types `PLAN_STARTED, STEP_REQUOTED, STEP_SUBMITTING, STEP_ACK, STEP_RESULT, STEP_UNKNOWN, STEP_RECONCILED, STEP_SKIPPED, PARTIAL_REMAINDER, BLOCKED, ALERT, PLAN_RESULT` (alerte `TRANSIT_STOCK`).

### 2.7 Devis de route — `GET /bindings/{id}/path-quote?amount=`

`{status OK|NO_PATH|BELOW_MIN, source, target, amount, legs[{instId, side, sz, refPrice, feePct, spreadPct, slippagePct, costPct, belowMin}], totalCostPct, feeTestLevel, estimation BOOK|TICKER, underfunded, routeKey, routes[{routeKey, source, legs, totalCostPct, feeTestLevel, status, estimation, chosen, warnings[]}], warning?}`. Route liée au lien marquée ; route ETH affichée mais jamais choisie (`chosen=false`). Erreurs : clé rejetée 409 ; données indisponibles 503.

### 2.8 Positions détenues — `GET /api/overview?quoteCurrency=&exchangeCode=`

Positions du user (membres du groupe USD agrégés en une ligne « USD », prix 1 ; wallet illisible ignoré). Champs exacts : voir `AssetOverviewService`.

### 2.9 États limites et leur source

| Situation | Source |
|---|---|
| Soldes illisibles / clé rejetée | `snapshot.status=UNAVAILABLE`, `tradability=CREDENTIAL_INVALID \| BALANCE_UNAVAILABLE` |
| Non tradable sans fiat | `NOT_TRADABLE_WITHOUT_FIAT` (aucune action) |
| Cash insuffisant (tout-ou-rien) | `blockReason=INSUFFICIENT_CASH`, action `BLOCKED` |
| Bande atteinte | `blockReason=BAND_LIMIT` |
| Mise sous le minimum | plan `BELOW_MIN` + `carryOutUsd` > 0 |
| Plan expiré | statut dérivé `EXPIRED` après `expiresAt` |
| Étape inconnue | `UNKNOWN` ⇒ réconciliation admin, jamais de renvoi |
| Stock en transit | `transit[]` + plan `PARTIAL` + alerte `TRANSIT_STOCK` |
| Exécution coupée | `mode ≠ LIVE`, `liveExecution=false` ou `killSwitch=true` |

---

## 3. Verrous visibles de l'utilisateur

Tous requis pour qu'un ordre réel parte : mode `LIVE` déverrouillé (serveur) · kill switch levé (admin) · `executionEnabled` du lien (utilisateur) · 1ᵉʳ ordre armé (automatiquement à la 1ʳᵉ activation, ou par l'admin pour forcer une revalidation) puis confirmé (utilisateur) · statut lien `OK`/`TRADABLE_VIA_INTERMEDIARY` · clé TRADE valide · plafonds (par ordre et par jour, constantes absolues basses en phase de test : 30 USD / ordre, 100 USD / jour, à rendre configurables avant usage réel). L'utilisateur ne voit/commande que les deux verrous qui lui appartiennent.

---

## 4. Admin (page séparée, `/admin`) — pour mémoire

Actions : kill switch (lever/engager), passe live manuelle, plan (génération, réinitialisation), armement du 1ᵉʳ ordre, exécution/réconciliation (kill switch réengagé automatiquement), saisie/activation des clés TRADE d'un user, testeur d'ordre (validation sans envoi, envoi réel derrière switch rouge + saisie `ENVOYER`, route à deux jambes), édition des stratégies Actif (`PUT /api/admin/rainbow-live/strategies/{id}`), paramètres globaux de modulation (`GET/PUT /api/admin/rainbow-modulation` : `regulationMarginPct, sellBoostMax, biasMax, powerMin, powerMax, minBandWidthPts, modulationProductMax, autonomyDays`, bornes absolues affichées), backfill ETF flow, veille média, cycle décisionnel/snapshot/archivage.
Utilisateurs : e-mail obligatoire à la création, colonne e-mail + état (placeholder / non vérifié / vérifié le), modifier l'e-mail, renvoyer le lien, case « rediriger les e-mails vers la boîte de test ».
Infos : bandeau permanent (`/api/admin/execution/state` : mode, LIVE déverrouillé, clé maître, kill switch + qui/quand, plafonds, ports d'ordres), plans et audit de tous les users, credentials (sans secret, `apiKeyHint`), bindings de tous les users, catalogue d'instruments (200 max), journal `admin_action_log` (acteur, action, cible, charge, résultat, date ; ≤ 100 par page).
Écran **Données** (`asset_provider`) : **[À implémenter]** (aucun endpoint aujourd'hui ; `candleSource` / `candleSourceSubstituted` du snapshot sont stockés mais non exposés).

---
