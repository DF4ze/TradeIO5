---
statut: journal
sujet: Confirmation du retour Bull avant changement de jeu Rainbow, par actif et coût économique
modifié_le: 2026-12-22
---
# Confirmer le retour Bull avant de changer de jeu Rainbow ?

Étude hors ligne. **Non : aucune règle n'évite les rechutes sans coût.** Référence inchangée : fixe asymétrique `S75:Asym125`. Rien d'appliqué en production.

Différence avec [l'étude du rachat](etude-rainbow-solidite-retour-bull.md) : ici la confirmation retarde le **changement de jeu** (ordres ordinaires + rachat). Bear reste immédiat. Références : [benchmark ATR](etude-rainbow-bande-atr-adaptative.md).

## Règles
`BullN` = N clôtures Bull consécutives. `Pressure`, `Rebound`, `Age`, `Adaptive`, `Follow`, `Persistent` = N variable selon pression, force, rebond, ancienneté (voir `required()` dans le script). `BTC@règle:ETH@règle` dans le wallet.

## Actifs isolés (One Trading, 01/01/2024 → 23/09/2026)
Gain % / drawdown % / rechutes à 14 j ; 2021-2023 = gain %.

| Actif, règle | Gain | DD | Rechutes | 2021-23 |
|---|---:|---:|---:|---:|
| BTC Mix | 18,32 | 6,44 | 3 | 18,56 |
| BTC S75 | 22,21 | 6,41 | 3 | 23,73 |
| BTC S75@Bull2 | 20,75 | 6,03 | 3 | 22,66 |
| BTC S75@Bull3 | 19,40 | 5,74 | 3 | 22,05 |
| BTC S75@Bull14 | 23,60 | 4,38 | 0 | 8,24 |
| ETH Mix | 36,21 | 8,28 | 3 | 17,75 |
| ETH Asym125 | 44,50 | 6,72 | 1 | 16,64 |
| ETH Asym125@Bull2 | 41,83 | 6,93 | 1 | 10,86 |
| ETH Asym125@Bull3 | 39,89 | 7,04 | 1 | 8,30 |
| PAXG Guard (Kraken) | 13,15 | 3,01 | — | -2,35 |
| PAXG Guard@Bull2 | 10,02 | 2,91 | — | -2,49 |

## Wallet BTC + ETH (2 000 USDC)
Coûts à J+60 en USDC (ordres défavorables), One Trading 2024+.

| Règle | Gain ONE / REV | DD ONE / REV | Rechutes | Coût ventes | Coût rachats | Depuis 2021, gain / DD (ONE) |
|---|---:|---:|---:|---:|---:|---:|
| Trend Mix | 35,86 / 36,22 | 7,85 / 7,34 | 6 | 190 | 167 | 61,32 / 11,78 |
| Fixe asymétrique | 43,62 / 44,01 | 7,43 / 7,18 | 4 | 119 | 134 | 77,87 / 10,01 |
| Bull2 sur les deux | 43,11 / 43,34 | 7,23 / 6,86 | 4 | 136 | 102 | 70,69 / 11,85 |
| Bull3 sur les deux | 40,85 / 41,31 | 7,33 / 6,78 | 4 | 157 | 121 | 65,30 / 12,77 |
| Bull2 BTC seul | 44,96 / 45,28 | 6,18 / 5,80 | 4 | 89 | 105 | 77,60 / 9,98 |
| Bull10 BTC seul | 43,65 / 44,51 | 6,41 / 6,24 | 1 | 48 | 60 | 62,98 / 13,29 |

## Rechutes vs retard
- Retard = N-1 jours. Tous les Bull durables (≥ 30 j) restent confirmés, même à 14.
- Jusqu'à 5 clôtures : aucun changement du nombre de rechutes à 14 j. Il faut 10-14, avec perte nette sur 2021-2023.
- Prix d'entrée médian après signal (2024+) : BTC +0,6 % (Bull3), +2,4 % (Bull5) ; ETH +2,1 % (Bull3), +3,0 % (Bull5).
- Grands rebonds (pivots CoinMetrics 2024+) : délai médian ETH 25 → 28 j (Bull3), BTC 14,5 → 17 j avec un rebond de moins détecté.
- Règles adaptatives : toutes sous Bull2/Bull3 sur le wallet.
- PAXG : perte de gain avec toutes les règles.

## `S75@Bull2:Asym125` : artefact, non retenu
Meilleur que la référence sur 17 reprises de robustesse sur 18 (gain médian +0,59 pt, DD -0,17 pt). Mais BTC isolé avec Bull2 fait moins bien sur 18/18 (-1,40 pt). L'écart vient du cash partagé : le 20/05/2024, le retard BTC d'un jour laisse ETH racheter avec 625 USDC au lieu de BTC 432 + ETH 207. Sur 2024+, l'écart avec la référence s'ouvre à cet épisode. BTC seul étant moins bon, le gain wallet tient au partage du cash, pas à un meilleur signal BTC (les autres fenêtres n'ont pas été décomposées).

## Piste ouverte
La répartition du cash de rachat entre actifs (ordre de service BTC → ETH) pèse plus que le délai de confirmation. À étudier à part.

## Reproduction
`python -m tools.research.rainbow_bull_confirmation prepare | robustness | extra | finish | clean`, avec `RainbowBullConfirmationTest` via `test-class:tradeio-5` après chaque étape de préparation. [Script](../../tools/research/rainbow_bull_confirmation.py). Entrées : `target/rainbow-bands`, `target/trend-timing`, `target/rainbow-bull-reentry`.

1 652 scénarios ; 271 références antérieures reproduites à l'identique. Limites : clôtures D1, frais modélisés, fenêtres qui se recouvrent, historiques déjà utilisés par les études précédentes.
