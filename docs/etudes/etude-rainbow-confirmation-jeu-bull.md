---
statut: journal
sujet: Confirmation du jeu Bull Rainbow, rechutes et coût économique par actif
modifié_le: 2026-12-22
---
# Confirmer le retour Bull avant de changer de jeu Rainbow

**Deux clôtures Bull sur BTC améliorent le compromis sur le wallet partagé, avec un jour de retard.** Ce filtre laisse passer les trois épisodes BTC récents qui durent de 6 à 12 jours. Dix clôtures en écartent deux sur trois et réduisent les coûts récents, mais dégradent le rendement et le drawdown sur l'historique continu depuis 2021. L'attente supplémentaire sur ETH et PAXG ne se justifie pas sur les trajectoires retenues.

Dans ce test, le Rainbow continue à tourner avec son jeu Bear jusqu'à la confirmation. Le changement de jeu déclenche alors le rachat exceptionnel prévu par le preset. Le [benchmark précédent sur le rachat](etude-rainbow-solidite-retour-bull.md) décalait uniquement cet ordre. Le [fixe asymétrique de référence](etude-rainbow-bande-atr-adaptative.md) associe BTC en SMA 75 et ETH avec une SMA 100, une bande basse de 1,25 ATR et une bande haute de 1,75 ATR. PAXG a pour référence secondaire la SMA 75 avec bande adaptative protégée.

## Wallet BTC + ETH

Départ du 1er janvier 2024, fin le 23 septembre 2026, 2 000 USDC. Chaque paire présente One Trading puis Revolut X. Une rechute désigne ici un retour en Bear dans les 14 jours après un rachat exceptionnel exécuté qui suit une liquidation exécutée. Le coût à J+60 additionne, en USDC, le manque à gagner des ordres défavorables évalués individuellement.

| Configuration | Gain net (%) | Drawdown max (%) | Liquidations | Rechutes | Coût des ventes | Coût des rachats |
|---|---:|---:|---:|---:|---:|---:|
| Trend Mix | 35,86 / 36,22 | 7,85 / 7,34 | 16 / 16 | 6 / 6 | 189,97 / 193,01 | 167,30 / 169,17 |
| Fixe asymétrique | 43,62 / 44,01 | 7,43 / 7,18 | 14 / 14 | 4 / 4 | 118,65 / 131,09 | 134,29 / 139,61 |
| Asymétrique, deux clôtures sur BTC | 44,96 / 45,28 | 6,18 / 5,80 | 14 / 14 | 4 / 4 | 88,70 / 99,81 | 104,95 / 110,19 |
| Asymétrique, deux clôtures sur ETH | 42,99 / 43,33 | 7,58 / 7,36 | 14 / 14 | 4 / 4 | 138,35 / 150,86 | 106,87 / 111,26 |
| Asymétrique, dix clôtures sur BTC | 43,65 / 44,51 | 6,41 / 6,24 | 11 / 12 | 1 / 2 | 48,03 / 50,99 | 60,04 / 89,05 |
| Asymétrique, quatorze clôtures sur BTC | 36,09 / 37,03 | 6,12 / 5,93 | 11 / 11 | 1 / 1 | 162,56 / 165,11 | 167,76 / 168,12 |
| Asymétrique, quatorze clôtures sur ETH | 40,12 / 39,66 | 8,78 / 8,57 | 13 / 13 | 3 / 3 | 85,33 / 85,82 | 76,06 / 85,33 |
| Asymétrique, quatorze clôtures sur les deux actifs | 40,67 / 41,49 | 6,93 / 6,76 | 10 / 10 | 0 / 0 | 64,32 / 66,17 | 0,00 / 0,40 |

Avec dix clôtures sur BTC, le coût des rachats baisse sur One Trading, mais la somme des avantages des bons rachats à J+60 baisse aussi, de 437,94 à 273,12 USDC. Les rachats comparables à J+60 passent de 12 à 8. Avec deux clôtures sur BTC, le coût baisse de 134,29 à 104,95 USDC et les avantages passent de 437,94 à 441,92. Un rachat favorable peut compenser plusieurs pertes. Les coûts ci-dessus ne s'ajoutent pas au rendement.

Tester deux clôtures sur le Trend Mix lui-même fait légèrement baisser le gain sur les deux plateformes et laisse six rechutes. Les règles plus longues ou adaptatives changent différemment la trajectoire selon l'actif. Par exemple, la règle avec confirmation renforcée sous forte pression sur BTC donne 43,51 % de gain, 6,35 % de drawdown et quatre rechutes sur One Trading. Son coût des ventes est réduit à 44,42 USDC, mais ses bons rachats ne totalisent plus que 312,27 USDC d'avantage à 60 jours. L'ensemble des 12 variantes figure dans la synthèse.

## Résultats par actif

Chaque lien est rejoué isolément avec 1 000 USDC. BTC et ETH utilisent One Trading dans ce tableau. PAXG utilise Kraken avec la route modélisée de l'étude précédente. Le « coût du rachat » désigne toujours les ordres exceptionnels défavorables à J+60.

| Actif et configuration | Gain (%) | Drawdown (%) | Rechutes | Coût du rachat en USDC |
|---|---:|---:|---:|---:|
| BTC Trend Mix | 18,32 | 6,44 | 3 | 46,06 |
| BTC SMA 75 fixe | 22,21 | 6,41 | 3 | 53,78 |
| BTC SMA 75, deux clôtures | 20,75 | 6,03 | 3 | 51,37 |
| BTC SMA 75, dix clôtures | 18,22 | 5,73 | 1 | 27,28 |
| BTC SMA 75, quatorze clôtures | 23,60 | 4,38 | 0 | 15,43 |
| ETH Trend Mix | 36,21 | 8,28 | 3 | 49,66 |
| ETH fixe asymétrique | 44,50 | 6,72 | 1 | 16,21 |
| ETH asymétrique, deux clôtures | 41,83 | 6,93 | 1 | 18,76 |
| ETH asymétrique, quatorze clôtures | 36,33 | 8,26 | 0 | 18,11 |
| PAXG Trend Mix | 10,33 | 2,85 | — | — |
| PAXG ATR protégée | 13,15 | 3,01 | — | — |
| PAXG ATR protégée, deux clôtures | 10,02 | 2,91 | — | — |
| PAXG ATR protégée, dix clôtures | 3,50 | 3,00 | — | — |

BTC isolé confirme le compromis sur Revolut X. Deux clôtures donnent +22,29 % avec 5,91 % de drawdown contre +23,71 % et 6,34 % pour la référence. La légère hausse récente de performance observée dans le wallet partagé dépend donc du cash partagé et des ordres sur les deux liens. ETH recule aussi sur Revolut X avec deux clôtures, de +44,09 % à +40,58 %. Sur PAXG, les jeux actuels désactivent la liquidation et le rachat de switch. Le passage au jeu confirmé affecte tout de même les ordres Rainbow ordinaires et la valeur finale.

## Rechutes écartées et reprises retardées

Le point de départ est chaque retour Bull brut de la référence de la variante dans la fenêtre récente. Un épisode court dure au plus 14 jours. Un Bull durable atteint au moins 30 jours observés.

| Actif et confirmation | Bull courts ignorés | Bull durables confirmés | Retard médian et max |
|---|---:|---:|---:|
| BTC, deux clôtures | 0/3 | 6/6 | 1 j / 1 j |
| BTC, dix clôtures | 2/3 | 6/6 | 9 j / 9 j |
| BTC, quatorze clôtures | 3/3 | 6/6 | 13 j / 13 j |
| ETH, deux clôtures | 0/1 | 5/5 | 1 j / 1 j |
| ETH, quatorze clôtures | 1/1 | 5/5 | 13 j / 13 j |
| PAXG, dix clôtures | 1/2 | 5/5 | 9 j / 9 j |

- **BTC, octobre 2025 et janvier 2026.** Dix clôtures évitent les retours du 1er octobre et du 14 janvier, qui durent neuf et six jours. Dans le wallet du fixe asymétrique, leurs rachats coûtent respectivement 10,21 et 23,40 USDC à 60 jours sur One Trading. Le retour du 21 juillet 2024 dure douze jours et passe encore ce filtre.
- **BTC, rebond à partir du 5 février 2026.** Au premier rachat après ce creux externe, il restait 40,64 % de la hausse jusqu'au sommet avec le fixe, 43,08 % avec deux clôtures et 20,99 % avec dix, selon Coin Metrics. Le retard d'un jour coïncide ici avec un prix plus favorable. Celui de neuf jours manque une plus grande part du mouvement.
- **ETH, reprise d'avril à août 2025.** Le rachat passe de J+27 à J+40 avec quatorze clôtures, mesuré depuis le creux du 8 avril. Il reste 70,39 % de la hausse jusqu'au sommet contre 89,54 % dans la référence. Le nouveau prix est supérieur de 37,23 % à celui du jour du signal brut du 5 mai.
- **ETH, reprise de septembre à décembre 2024.** Quatorze clôtures ignorent entièrement le Bull de onze jours ouvert le 1er octobre. Le premier rachat se produit alors à J+75 au lieu de J+25 depuis le creux du 6 septembre. Le décalage entre cycles peut dépasser les treize jours d'attente d'un Bull continu.
- **PAXG, reprise de novembre 2024.** Le premier jeu Bull qui tient sept jours passe de J+8 à J+67 avec dix clôtures, mesuré depuis le creux du 14 novembre. Les deux grandes reprises PAXG de fin 2025 et début 2026 démarrent en jeu Bull dans les deux variantes.

## Robustesse et position retenue

| Wallet continu depuis le 01/01/2021 | Gain One Trading | Drawdown One Trading | Gain Revolut X | Drawdown Revolut X |
|---|---:|---:|---:|---:|
| Trend Mix | 61,32 % | 11,78 % | 63,41 % | 11,31 % |
| Fixe asymétrique | 77,87 % | 10,01 % | 78,45 % | 9,94 % |
| Deux clôtures sur BTC | 77,60 % | 9,98 % | 78,80 % | 9,91 % |
| Dix clôtures sur BTC | 62,98 % | 13,29 % | 64,52 % | 12,98 % |
| Quatorze clôtures sur BTC | 54,12 % | 13,18 % | 55,50 % | 12,86 % |
| Quatorze clôtures sur les deux actifs | 54,71 % | 14,93 % | 56,32 % | 14,30 % |

Deux clôtures sur BTC font au moins aussi bien en gain que le fixe sur sept départs sur huit chez One Trading et huit sur huit chez Revolut X. Le drawdown est égal ou inférieur sur huit et sept départs. Les deux mesures s'améliorent pour les trois budgets testés depuis 2024 sur chaque plateforme. Sur le bloc séparé 2021–2023, le gain passe de 27,21 % à 25,73 % sur One Trading, avec un coût de liquidation à J+60 de 218,87 à 196,77 USDC. Dix clôtures sur BTC retombent à 15,09 % et 277,05 USDC dans le même bloc.

**Pour le wallet partagé, deux clôtures sur BTC sont la variante à suivre si l'objectif est de réduire le coût et le drawdown avec peu de retard.** Le filtre raccourci conserve le nombre de rechutes récent. Les règles qui en éliminent le plus dégradent le rejeu long. Pour ETH et PAXG, les résultats favorisent les références sans attente supplémentaire.

## Méthode et reproduction

Le filtre se place entre la Trend brute et le choix du jeu Rainbow. Une bascule brute Bear s'applique immédiatement. Tant que le jeu est Bear, le filtre compte les clôtures Bull consécutives, jour de bascule inclus. Un retour brut Bear remet le compteur à zéro. Un Bull non confirmé ne déclenche aucun rachat de switch ni aucune nouvelle liquidation lors de son annulation. Les ordres permis par le jeu Bear restent actifs conformément à son cooldown. Le filtre démarre le 1er janvier 2021 et couvre tous les retours Bull, y compris les épisodes sans liquidation exécutée.

Les variantes testées exigent 2, 3, 5, 7, 10 ou 14 clôtures. Les variantes adaptatives utilisent la force haussière, la pression opposée, la distance à la SMA, le rebond en ATR depuis le creux du Bear courant, la durée de ce Bear ou la progression depuis le signal brut. Les seuils exacts sont dans la fonction `required`. Les données de la journée sont disponibles à la clôture. Les tests de préfixe vérifient que l'ajout de données futures ne change aucun résultat antérieur. Les six presets, les frais modélisés, les contraintes d'exécution et les règles de rachat reprennent le cadre précédent. Le rachat modulé d'ETH est calculé le jour du changement de jeu effectif. [Script de la confirmation](../../tools/research/rainbow_bull_confirmation.py) · [Tests](../../tools/research/test_rainbow_bull_confirmation.py)

Les sommets et creux Coin Metrics et Yahoo Finance archivés pour l'étude de timing servent de repères externes, avec empreintes vérifiées. On relève séparément le premier jeu Bull qui tient sept jours et le premier rachat effectivement exécuté. La hausse restante est exprimée en fraction de l'écart de prix entre le creux et le sommet. [Étude de timing](etude-timing-trend-externe.md)

Pour le coût économique, le moteur rejoue la même trajectoire jusqu'à l'exécution, puis omet uniquement l'ordre étudié. L'apport est la valeur du wallet avec l'ordre moins la valeur du wallet sans lui à l'horizon considéré. Le cash et les quantités peuvent modifier les ordres suivants. Le coût brut additionne les écarts négatifs en valeur absolue. Ces trajectoires se recouvrent, les montants ne s'additionnent pas au rendement. Les rechutes après rachat et les Bull courts ignorés par le filtre se mesurent avec des dénominateurs différents.

Le script utilise les entrées archivées dans `target/rainbow-bands`, `target/rainbow-bull-reentry` et `target/trend-timing`. Dans un dossier de résultats neuf, exécuter `python -m tools.research.rainbow_bull_confirmation prepare` puis la classe `RainbowBullConfirmationTest` via `test-class:tradeio-5`. Répéter cette alternance pour `robustness` et `extra`. Terminer par les commandes Python `finish` puis `clean`. La phase `extra` isole les 14 clôtures sur un seul lien du wallet après lecture des premiers résultats. Ses comparaisons par opération portent sur le bloc récent.

Le benchmark couvre 1 652 scénarios distincts, 3 907 ventes et 3 173 rachats avec mesure d'omission à 60 jours. Les trois passages Java et les 49 tests Python de la série ont réussi. Les 271 résultats communs reproduits ont été comparés à l'archive ATR. Les fenêtres de départ se recouvrent et les seuils restent exploratoires sur l'historique déjà étudié. Les conditions correspondent aux rejeux D1 avec frais modélisés et départ en cash.
