---
statut: journal
sujet: Révision des plafonds d'ordres — flux (DCA) contre stock (ventes, switchs), étalement, parité simulateur / live
modifié_le: 2026-12-24
empreinte: 4c99373323
---
# Étude — Plafonds d'ordres (ouverte le 2026-12-24)

Aucune décision prise, rien codé.

## Problème
- Simulations : achats / ventes très au-dessus des plafonds, surtout aux switchs Trend.
- Accumulation en Bear puis vente en zone de vente / au switch : montants sans rapport avec la mise.

## Existant
Référence : [`14-execution-reelle.md`](../architecture/14-execution-reelle.md) (verrou 7), [`08e`](../architecture/08e-rainbow-switch.md), [`13a`](../architecture/13a-rejeu-politique-ath-couts.md) (plafond ATH, rejeu seul).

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
- Simulateur : plafonds d'exécution ignorés ([décision](../decisions/espace-expert.md)) => résultats simulés non atteignables en live.

## Pistes
| # | Piste | Détail |
|---|---|---|
| P1 | Plafonds par nature d'ordre | flux : `k × baseAmount` (plafond ATH) ; stock : % du bag / du cash |
| P2 | Étalement des ordres de stock | `ordre_j = min(reste, max(reste / N, minUSD), plafondStock)`, reste recalculé chaque jour, sans carry, annulé si signal inversé ; même logique que `ReturnCore` |
| P3 | Plafond absolu = anti-bug seul | en % de la valeur du wallet au lieu de $ fixes |
| P4 | Parité simulateur / live | mêmes plafonds dans le rejeu (option) ; revient sur la décision « ignorés » |

La bande max d'exposition borne déjà le bag (en % du wallet).

## Questions ouvertes
1. Vente forcée au switch : étalée, ou immédiate (protection en chute rapide) ?
2. Étalement : N fixe, réglable par l'utilisateur, ou par preset ?
3. Plafond utilisateur : s'applique-t-il encore aux ventes ?
4. Compteurs journaliers séparés achats / ventes ?

## Plan proposé
1. Relever les plafonds de prod et les ordres écrêtés / bloqués (audit `rainbow_live_order_event`).
2. P4 dans le simulateur.
3. Bench P2 : N = 1 / 3 / 7 / 14 j, gain et drawdown, par actif.
4. Décision => `decisions/`, puis live.
