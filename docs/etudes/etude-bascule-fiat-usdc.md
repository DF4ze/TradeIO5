---
statut: journal
sujet: Bascule automatique fiat → USDC (faisabilité)
modifié_le: 2026-12-07
empreinte: 937d343919
---
# Étude — Bascule automatique fiat → USDC

Statut : **faisabilité, aucun code**. Origine : idée de Clem du 2026-12-07 ([`../known-gaps/rainbow-dca-chantiers-ouverts.md`](../known-gaps/rainbow-dca-chantiers-ouverts.md) §12). Règle fiscale à relire : [`../decisions/regles-transverses.md`](../decisions/regles-transverses.md).

## 1. Besoin
Virement SEPA récurrent vers l'exchange ⇒ le fiat (EUR) arrive sur le compte ⇒ TradeIO le convertit en USDC ⇒ le moteur le voit comme cash commun et l'engage au prochain run. Aucune action manuelle de l'utilisateur.

## 2. Verdict
**Faisable, effort moyen (un lot), risque modéré.** Aucun blocage technique : un achat USDC contre EUR est un ordre spot limit IOC à une jambe, que le port d'ordres sait déjà passer. Les vrais sujets sont la règle « aucun nœud fiat », le garde-fou contre les conversions imprévues, la comptabilité du capital et la séquence avec les crons.

## 3. Ce qui existe (vérifié dans le code)
| Brique | État | Impact |
|---|---|---|
| `SpotOrderPort` limit IOC (OKX, Kraken validés en réel ; One Trading, Bitvavo, Revolut X, Gate EU jamais en réel) | prêt | Ordre BUY `USDC` contre `EUR` possible sans nouveau client |
| `ExecutionDefaults.FIAT_CURRENCIES` interdit le fiat comme nœud (`PathFinder`, `OrderPlanner`, `OrderTestService`, `AssetEligibilityService`, `ReplayScheduleBuilder`) | **bloquant par conception** | Ne pas l'assouplir : créer un chemin dédié, hors `PathFinder` |
| Lecture des soldes (`ReadOnlyBalanceReader`, `RealPortfolioSource`) : périmètre = actifs liés + groupe USD, « autres soldes ignorés » ; Home ignore `ZUSD` | à étendre | Lire le solde EUR (Kraken `ZEUR`, OKX `EUR`, …) dans un lecteur à part |
| Cash commun (`CashLedger`), pool USD = USDC | prêt | L'USDC acheté est lu comme cash dès le run suivant (cache 60 s) |
| Crons : passe Rainbow 23:55 UTC, plan 23:58, exécution 23:59 | contrainte | La bascule doit se terminer **avant** 23:55 (voir §6) |
| Plafonds d'ordre (absolus 30 / 100 USD par défaut), kill switch, audit, `FillRecorder` | réutilisable | Plafonds actuels trop bas : plafonds dédiés comme pour `RETURN` |
| `TradeOrigin` = `MANUAL`, `DCA`, `TRADEIO` | à étendre | Nouvelle valeur ou marqueur de bascule (colonne enum : migration Flyway) |

## 4. Conception cible (MVP)
- **Service dédié** `FiatSweepService` (hors `PathFinder`) : 1 jambe, `BUY USDC/EUR`, limit IOC, prix plafond = ask + tolérance (comme `PathFinder.capPrice`). Liste blanche en dur : sens BUY uniquement, base `USDC`, cotation `EUR` uniquement (autres fiat plus tard). **Jamais l'inverse** (USDC → fiat), jamais de fiat comme intermédiaire d'un chemin : `FIAT_CURRENCIES` et les nœuds interdits restent inchangés.
- **Opt-in par wallet** (défaut OFF) : interrupteur, montant minimum à convertir, réserve de fiat à ne pas toucher, plafond par bascule et par jour.
- **Montant** = solde fiat disponible − réserve, ⌊⌋ au `lotSz`, refusé sous `minSz` / `costMin` ; reliquat conservé, repris au passage suivant.
- **Providers MVP** : OKX et Kraken (seuls validés en réel). Binance exclu (aucun catalogue d'ordres). Les autres après leur premier ordre réel (protocole d'ajout de provider, [`../decisions/providers.md`](../decisions/providers.md)).
- **Garde-fous** : mêmes verrous qu'un ordre réel (mode LIVE, déverrouillage, clé maître, kill switch, clé TRADE) ; plafonds dédiés (`ExecutionControl`) ; Fee Test sur la jambe ; audit `ORDER_SEND` ; alarme Docteur en cas d'échec ou d'issue inconnue (jamais de renvoi, comme les autres ordres).
- **Idempotence** : `clOrdId` déterministe `fiatsweep-<wallet>-<jour>-<n>`, relecture avant tout renvoi.
- **Notification** : « X € convertis en USDC » (canaux existants), pour que l'utilisateur voie ce qui s'est passé.

## 5. Questions et risques
1. **Fiscalité FR (à trancher par Clem)** : la règle actuelle est « aucun nœud fiat ». Acheter de l'USDC avec des euros est une acquisition (non une cession de crypto contre fiat) ; la bascule respecte l'esprit de la règle tant qu'elle reste **à sens unique**. Mais elle sort du cadre écrit : à valider, puis enregistrer dans `decisions/`. À faire confirmer au besoin par l'étude légale (la bascule automatique pour le compte d'autrui rejoint la question réception-transmission d'ordres déjà ouverte : [`../decisions/providers.md`](../decisions/providers.md), monétisation).
2. **Conversion non voulue** : de l'EUR laissé sur l'exchange pour un autre usage serait aspiré. D'où opt-in, réserve, plafonds, notification.
3. **Capital et PnL** : un virement EUR est un apport de capital. Décider si la bascule alimente le « capital commun » ([`../decisions/wallet-reel-capital-commun.md`](../decisions/wallet-reel-capital-commun.md)) et comment le PnL ([`../decisions/definition-pnl.md`](../decisions/definition-pnl.md)) traite le coût de conversion (spread + frais) et le taux EUR/USDC. À trancher avant code.
4. **Engagement automatique du capital** : plus de cash ⇒ le moteur s'en sert-il tout de suite (taille des achats, `bagPercent`, bande d'exposition) ? Vérifier que l'arrivée brutale de cash ne déforme pas l'exposition cible (liens : [`etude-retour-dans-la-bande.md`](etude-retour-dans-la-bande.md)).
5. **Paire et coût** : existence et liquidité de `USDC/EUR` à confirmer au catalogue de chaque provider (non vérifié ici) ; coût = frais taker + spread, lu par `TradingFeeService` (jamais supposé). Comparer à la conversion native de l'exchange (« Convert », achat récurrent).
6. **Échec d'IOC** : ordre non rempli ⇒ le fiat reste, nouvelle tentative au passage suivant ; au-delà de N échecs, alarme.
7. **Multi-devises** : MVP EUR seul (compte EEA de Clem). USD/GBP etc. ajoutés par liste blanche explicite.

## 6. Séquence avec les crons
La bascule doit précéder la passe 23:55 UTC pour que l'USDC soit lu comme cash le jour même, et laisser le plan (TTL 5 min) intact. Option simple : cron dédié (ex. 23:40 UTC). Option propre : l'enchaîner en tête de la chaîne quotidienne, ce qui rejoint l'étude de chaînage (§11 des chantiers ouverts) : à traiter ensemble.

## 7. Alternative sans code
Configurer côté exchange un achat récurrent / une conversion automatique EUR → USDC calé juste avant 23:55 UTC (Kraken, Bitvavo en proposent). Le suivi des trades l'affiche déjà en origine `DCA`. Coût : zéro développement ; limites : réglage manuel par l'utilisateur, hors contrôle de TradeIO (pas de plafonds ni d'alarmes), pas disponible partout. Peut servir de palliatif et de documentation d'onboarding.

## 8. Plan par lots (si go)
1. Décisions de Clem : fiscalité (§5.1), capital/PnL (§5.3), providers MVP.
2. Lecture du solde fiat + modèle de réglages (opt-in, réserve, plafonds) + migration Flyway.
3. `FiatSweepService` + exécution (verrous, plafonds dédiés, audit, `TradeOrigin`).
4. Cron / chaînage, notification, alarme Docteur, écran de réglage (Réglages utilisateur).
5. Test réel guidé (ordre minimal, comme le protocole d'ajout de provider), puis activation par wallet.
Tests : `FakeSpotExchange` pour la logique, serveurs HTTP locaux pour les clients ; aucun appel réel en test.
