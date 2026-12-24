---
statut: courant
vérifié_le: 2026-12-05
modifié_le: 2026-12-18
empreinte: e8fc97b0fb
---
# Rainbow — Options de switch Bull / Bear

Suite de [`08-rainbow-live.md`](08-rainbow-live.md). Décisions : [`../decisions/espace-expert.md`](../decisions/espace-expert.md).

## Réglages (`RainbowAtrTuning`, portés par le preset Rainbow, désactivés par défaut)

| Champ | Lu dans le preset joué en | Effet |
|---|---|---|
| `sellAllOnBearSwitch` | Down | au switch Bull -> Bear : vente de 100 % de la position (réserve moon comprise) |
| `bearSwitchCooldownDays` (≥ 0) | Down | aucun achat pendant N jours après la bougie du switch (bougie du switch bloquée aussi si N > 0 ou vente totale) |
| `bullSwitchRebuyCashPct` (0..100) | Up | au switch Bear -> Bull : achat de X % du cash restant (part de référence) |
| `bullSwitchRebuyModulated` | Up | part modulée par le score Trend (défaut : fixe) |
| `bullSwitchRebuyVariationPct` (0..100) | Up | variation max, en % de la part de référence (0 = fixe) |

Absents du pine : le Java ne s'en écarte que si une option est activée. Empreintes (`RainbowAtrConfig#hash` via `RainbowAtrTuning#hashForm`, config effective via `RainbowLiveTrendConfigs#toHashJson`) inchangées options désactivées ; en activer une ré-amorce l'état moteur (aucun ordre rétroactif).

Avec un preset unique (même preset en UP et en DOWN), les cinq champs sont lus dans ce preset. Options désactivées, le rejeu équivaut à un Rainbow sans Trend (hors barres de chauffe de la Trend).

## Mécanique

- Détection : `RainbowSwitch.at(setOfBar, i)` (jeu de la veille ≠ jeu du jour), passée à `RainbowAtrStrategy#step`.
- Un switch inverse (Bear -> Bull) met fin au délai sans achat.
- Rachat : remplace l'achat du jour, ignore cooldown, verrou et armements ; une vente (moon) sur la même bougie l'emporte.
- État (`RainbowAtrState`, `rainbow_live_engine_state`) : `switchCooldown`, `virtualCash` (produit des ventes virtuelles non réinvesti), `walletPeak` (plus haute valeur de cash virtuel + actif au cours du jour).
- Cash restant : avec wallet (live, simulateur complet) = cash du wallet ; sans wallet (simulation Rainbow / Affectation, position virtuelle du moteur) = `walletPeak − actif du jour` (`RainbowAtrState#remainingCash`). Il peut dépasser le cash dégagé par la simulation : l'excédent augmente alors le capital affiché, comme un achat DCA.

## Rachat modulé par le score Trend (`RebuyPlan`)

`demandé = borne(p × (1 + a × s), 0, 100)` : `p` = part de référence, `a` = variation / 100, `s` = [`TrendScore`](09-trend.md#score-directionnel-trendscore) de la bougie de décision. Score indisponible ⇒ `p` (signalé). Appliqué une seule fois, au switch Bear -> Bull **confirmé**, avant dimensionnement ; priorités, réservation du cash, plafond d'exposition, route, frais, minimums et carry inchangés. 0 % demandé ⇒ aucun achat de remplacement. L'état virtuel du moteur reste sur `p`. Live, rejeu et simulateur complet : même étage ; les vues économiques sans wallet (simulation Rainbow / Affectation) appliquent la part modulée à leur cash.

En live le score porte sur la bougie provisoire du jour de décision ; la décision enregistrée (score compris) n'est pas réécrite ensuite.

## Dimensionnement par lien (`SizingCore`, live et simulateur complet)

`LiveDemand#withSwitch(exit, cashPct)` (rachat : `withRebuy(exit, plan)`) :
- vente totale = toute la position tradable (part vendable du lien) ; ni puissance, ni biais, ni bande ;
- rachat = X % du cash restant du wallet au moment où le lien est servi (ordre de priorité) ; ni puissance, ni biais, ni montant de base ; borné par l'exposition max de la bande (`LiveModulation#capBuyToBand`) ;
- journal de modulation : `{switch: FULL_EXIT|REBUY, action, finalAmountUsd, finalQuantity}`, plus `rebuy: {mode: FIXED|TREND_SCORE, basePct, variationPct, score, scoreFallback, demandedPct, cashUsd, wantedUsd, blockReason, capped}` (absent des anciennes décisions) ; affiché par `js/explain.js`.

## Simulateur

Preset seul : seul le switch d'entrée dans le régime testé s'applique. Affectation : les deux. `RainbowAtrEngine` (bench / optimiseur) ignore ces options. La coupure hors ligne E1 / E2 est un mécanisme distinct ([`15k-coupure-switch.md`](15k-coupure-switch.md)).

## Interface

- Onglet Rainbow : chaque panneau UP / DOWN n'affiche que les champs lus par son régime (attribut `only` de `X.RAINBOW_GROUPS`) ; en « 1 Rainbow », le panneau unique les affiche tous.
- Graphique de simulation Rainbow / Affectation : un ordre de switch a son marqueur (`-x` / `+x`, `bag vide`, `cash 0`, sans le mot « SWITCH »), colonne `sw` (`DayRow#switchOrder`) : 0 aucun, 1 vente, 2 vente sans bag, 3 rachat, 4 rachat sans cash.

## Limites

- Exécution réelle : la vente de switch n'est pas plafonnée ; le rachat est réduit au plafond admin ou personnel par ordre, et bloqué par le plafond personnel par jour ([`14-execution-reelle.md`](14-execution-reelle.md), verrou 7). Ordres de switch : reliquat renvoyé aussitôt, sortie en escalier puis relancée ([`14-execution-reelle.md`](14-execution-reelle.md), « Ordres de switch »).
- Passe à 23:55 sur bougie ouverte : un switch provisoire invalidé à la clôture a déjà produit son ordre (et peut se reproduire) ; un switch apparu seulement à la clôture ne produit aucun ordre.
