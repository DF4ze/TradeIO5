---
statut: archivé
sujet: Révision des plafonds d'ordres — flux (DCA) contre stock (ventes, switchs), étalement, parité simulateur / live
modifié_le: 2026-12-24
empreinte: 4c99373323
archivé_le: 2026-12-24
raison: L1 à L3 faits, décision reprise
remplacé_par: docs/decisions/chemin-achat-execution.md
---
# Étude — Plafonds d'ordres (ouverte le 2026-12-24)

> ⚠ **ARCHIVÉ le 2026-12-24** — L1 à L3 faits, décision reprise. Remplacé par `docs/decisions/chemin-achat-execution.md`. Ne jamais lire comme référence de l'état courant.

Rien codé. Positions tranchées le 2026-12-24 : [décisions](../../decisions/chemin-achat-execution.md).

## Problème
- Simulations : achats / ventes très au-dessus des plafonds, surtout aux switchs Trend.
- Accumulation en Bear puis vente en zone de vente / au switch : montants sans rapport avec la mise.

## Existant
Référence : [`14-execution-reelle.md`](../../architecture/14-execution-reelle.md) (verrou 7), [`08e`](../../architecture/08e-rainbow-switch.md), [`13a`](../../architecture/13a-rejeu-politique-ath-couts.md) (plafond ATH, rejeu seul).

| Plafond | Base | Effet | Achat | Vente |
|---|---|---|---|---|
| Ordre relatif | `maxOrderMultiplier` (défaut 1) × `baseAmount` | écrête | oui | oui |
| Ordre utilisateur | `maxOrderUsd` | écrête | oui | oui |
| Ordre absolu | 30 $ (défaut) | écrête | oui | oui |
| Jour relatif / utilisateur | `maxDayMultiplier` (2) × Σ `baseAmount`, `maxDayUsd` | bloque | oui | oui |
| Jour absolu | 100 $ (défaut) | bloque | oui | oui |
| Retour dans la bande | plafonds dédiés, compteurs séparés | idem | oui | oui |

Valeurs de prod : non relevées.

## Diagnostic
- Plafonds dimensionnés sur un **flux** (`baseAmount`) ; ventes et switchs agissent sur un **stock** (% du bag / du cash) qui grossit avec l'accumulation.
- Achat écrêté : reporté (carry). Vente ou switch écrêté : reliquat non renvoyé.
- Achats et ventes partagent les compteurs journaliers : une grosse vente peut bloquer un achat du même jour, et inversement.
- Simulateur : plafonds d'exécution ignorés ([décision](../../decisions/espace-expert.md)) => résultats simulés non atteignables en live.

## Piste en discussion : plafond calculé
- Achat DCA : max = `baseAmount × zone max × facteur ATH max` (du preset joué) `× modulationProductMax` (puissance, biais, bande, macro inclus) `+ carry`. Dépassement = bug => blocage + alarme, pas d'écrêtage.
- Rachat au switch : max = % de rachat × cash du wallet.
- Vente : aucun plafond ; borne naturelle = position vendable (`bagPercent`).
- Retrait envisagé : les 4 plafonds (absolu ordre / jour, multiplicateur ordre / jour).
- Limite : un plafond dérivé ne voit pas une erreur sur ses entrées (`baseAmount`, preset).
- Plafond ATH : rien à porter en live, `athBuyMax` du preset borne déjà le facteur.

## Surveillance du plafond (principe tranché)
Max potentiel par lien = le plus grand de : max DCA calculé ; % de rachat × valeur totale du wallet (pire cas : tout en cash).

## Lots
- L1 : plafonds à l'achat seul, retrait des multiplicateurs et des plafonds jour, plafond fixe admin, max calculé. **Fait** ([14](../../architecture/14-execution-reelle.md), verrou 7).
- L2 : contrôle Docteur, rapport admin, validation de la valeur proposée. **Fait** ([12](../../architecture/12-doctor.md)).
- L3 : exécution du switch (renvoi du reliquat, dont celui d'un rachat écrêté après validation admin ; escalier en sortie). **Fait** ([14](../../architecture/14-execution-reelle.md), « Ordres de switch »).

## Mesure : trailing stop H1 contre D1 (2026-12-24)
Script : `tools/bench-h1/trailing_h1_vs_d1.py`. Binance USDT H1, 2018 => 2026 (PAXG 2020), un trailing armé à chaque jour, 90 j max, prix obtenu H1 contre clôture D1. Gain du H1, en % (BTC / ETH) :

| Sens | Stop | Médiane | Moyenne |
|---|---|---|---|
| Vente | 2 à 5 % | +0,8 à +2,1 | -0,5 à +0,4 |
| Achat | 2 à 5 % | +1,0 à +2,6 | +0,5 à +1,0 |

- Vente : souvent un peu mieux, mais les mèches annulent le gain en moyenne.
- Achat : léger avantage moyen.
- Limites : indépendant du moteur Rainbow (pas de réarmement ni de cumul), sans frais ni slippage, fenêtres chevauchantes, cas sans déclenchement D1 sous 90 j exclus.
