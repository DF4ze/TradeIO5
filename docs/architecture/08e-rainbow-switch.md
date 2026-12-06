---
statut: courant
vérifié_le: 2026-12-05
modifié_le: 2026-12-06
empreinte: 6dcb2ffd60
---
# Rainbow — Options de switch Bull / Bear

Suite de [`08-rainbow-live.md`](08-rainbow-live.md). Décisions : [`../decisions/espace-expert.md`](../decisions/espace-expert.md).

## Réglages (`RainbowAtrTuning`, portés par le preset Rainbow, désactivés par défaut)

| Champ | Lu dans le preset joué en | Effet |
|---|---|---|
| `sellAllOnBearSwitch` | Down | au switch Bull -> Bear : vente de 100 % de la position (réserve moon comprise) |
| `bearSwitchCooldownDays` (≥ 0) | Down | aucun achat pendant N jours après la bougie du switch (bougie du switch bloquée aussi si N > 0 ou vente totale) |
| `bullSwitchRebuyCashPct` (0..100) | Up | au switch Bear -> Bull : achat de X % du cash restant |

Absents du pine : le Java ne s'en écarte que si une option est activée. Empreintes (`RainbowAtrConfig#hash` via `RainbowAtrTuning#hashForm`, config effective via `RainbowLiveTrendConfigs#toHashJson`) inchangées options désactivées ; en activer une ré-amorce l'état moteur (aucun ordre rétroactif).

## Mécanique

- Détection : `RainbowSwitch.at(setOfBar, i)` (jeu de la veille ≠ jeu du jour), passée à `RainbowAtrStrategy#step`.
- Un switch inverse (Bear -> Bull) met fin au délai sans achat.
- Rachat : remplace l'achat du jour, ignore cooldown, verrou et armements ; une vente (moon) sur la même bougie l'emporte.
- État (`RainbowAtrState`, `rainbow_live_engine_state`) : `switchCooldown`, `virtualCash` (produit des ventes virtuelles non réinvesti), `walletPeak` (plus haute valeur de cash virtuel + actif au cours du jour).
- Cash restant : avec wallet (live, simulateur complet) = cash du wallet ; sans wallet (simulation Rainbow / Affectation, position virtuelle du moteur) = `walletPeak − actif du jour` (`RainbowAtrState#remainingCash`). Il peut dépasser le cash dégagé par la simulation : l'excédent augmente alors le capital affiché, comme un achat DCA.

## Dimensionnement par lien (`SizingCore`, live et simulateur complet)

`LiveDemand#withSwitch(exit, cashPct)` :
- vente totale = toute la position tradable (part vendable du lien) ; ni puissance, ni biais, ni bande ;
- rachat = X % du cash restant du wallet au moment où le lien est servi (ordre de priorité) ; ni puissance, ni biais, ni montant de base ; borné par l'exposition max de la bande (`LiveModulation#capBuyToBand`) ;
- journal de modulation : `{switch: FULL_EXIT|REBUY, action, finalAmountUsd, finalQuantity}` (affiché par `js/explain.js`).

## Simulateur

Preset seul : seul le switch d'entrée dans le régime testé s'applique. Affectation : les deux. `RainbowAtrEngine` (bench / optimiseur) ignore ces options. La coupure hors ligne E1 / E2 est un mécanisme distinct ([`15k-coupure-switch.md`](15k-coupure-switch.md)).

## Interface

- Onglet Rainbow : chaque panneau n'affiche que les champs lus par son régime (attribut `only` de `X.RAINBOW_GROUPS`).
- Graphique de simulation Rainbow / Affectation : un ordre de switch a son marqueur (`SWITCH -x` / `SWITCH +x`, `SWITCH bag vide`, `SWITCH cash 0`), colonne `sw` (`DayRow#switchOrder`) : 0 aucun, 1 vente, 2 vente sans bag, 3 rachat, 4 rachat sans cash.

## Limites

- Exécution réelle : les plafonds s'appliquent aux ordres de switch comme aux autres ([`14-execution-reelle.md`](14-execution-reelle.md)) : ordre réduit au plafond par ordre, plafond journalier bloquant. Le reliquat n'est pas renvoyé les jours suivants.
- Passe à 23:55 sur bougie ouverte : un switch provisoire invalidé à la clôture a déjà produit son ordre (et peut se reproduire) ; un switch apparu seulement à la clôture ne produit aucun ordre.
