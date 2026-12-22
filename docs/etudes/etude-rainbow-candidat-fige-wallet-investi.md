---
statut: journal
sujet: Rejeu D1 du candidat Trend figé avec un wallet déjà investi
modifié_le: 2026-12-22
---
# Le candidat Trend figé avec un wallet déjà investi

Sur le bloc historique, le candidat réduit le coût des faux départs Bear, même quand les deux stratégies démarrent avec des positions et du cash partagé. Sur les 88 journées suivantes, il liquide BTC neuf jours plus tôt et ETH le même jour. Aucun retour Bull rapide après ces ventes n'est observé sur cette nouvelle fenêtre.

La traduction des candidats en réglages TradeIO est décrite dans l'étude de conception. Les délais de confirmation sont portés par le preset Trend et la modulation du rachat par le preset Rainbow Bull. [Types de presets Trend](etude-types-presets-trend.md)

## Paramètres figés et portefeuille

- **BTC** applique le Trend Mix avec SMA 75, bande ±1,25 ATR(5), mèche basse et deux clôtures Bull pour entrer dans le jeu Bull. La première clôture Bull compte dans les deux. La bascule Bear reste immédiate.
- **ETH** applique SMA 100, seuil de 1,25 ATR(5) vers Bear et 1,75 vers Bull. La liquidation et le rachat modulé entre 10 et 30 % du cash reprennent le dernier benchmark.
- **PAXG** reprend la SMA 75 avec bande adaptative protégée. Les presets PAXG désactivent les ventes et rachats de switch.
- **SOL** garde la Trend propre au lien de simulation Bitvavo, preset 10 révision 2. Sa SMA 50 et ses bandes de 3,4 ATR(5) emploient les clôtures. Elle sert de référence par actif depuis le dernier benchmark SOL. Chaque candidat est comparé au Trend Mix général avec les mêmes jeux Rainbow.

Le scénario principal part avec une valeur de portefeuille de 2 000 USDC, dont 1 400 USDC de cash, 400 USDC de BTC et 200 USDC d'ETH. Les quantités sont calculées au dernier cours clôturé avant le départ. On rejoue aussi avec 15 % et 50 % de crypto, répartis selon les mêmes proportions. Le cash est partagé et BTC passe avant ETH. Les liens isolés partent avec 1 000 USDC dont 30 % déjà investis. Ce sont des portefeuilles simulés à allocation explicite. PAXG Kraken et SOL Bitvavo sont isolés de BTC et ETH, chacun avec son propre cash et sa propre route. [Dernier benchmark et réglages par actif](etude-rainbow-confirmation-risque-btc-sol.md)

Conformément à la convention choisie, la clôture D1 représente la décision de 23 h 55 UTC. Les deux stratégies utilisent exactement la même bougie et les frais et minimums modélisés des études précédentes. Les cotations One Trading alimentent BTC et ETH sur les simulations des deux plateformes dans la nouvelle fenêtre. Les cotations PAXG reprennent la référence Kraken et les cours SOL la paire SOL-USDC de Bitvavo. La série ajoute les 88 clôtures du 24 septembre au 20 décembre 2026, lues dans l'archive TradeIO sans retoucher l'ancien historique. Le signal historique du candidat et le score de modulation ETH sont vérifiés sur le préfixe jusqu'au 23 septembre.

## Historique déjà étudié avec bag initial

Wallet BTC + ETH, 1er janvier 2024 au 23 septembre 2026. Un faux départ économique désigne une liquidation suivie d'un retour Bull en moins de 30 jours et d'un wallet de moindre valeur à J+60 que le même rejeu qui omet uniquement cette vente.

| Plateforme et scénario | Gain net | Drawdown max | Liquidations | Faux départs à J+60 | Leur coût | Coût de toutes les ventes défavorables |
|---|---:|---:|---:|---:|---:|---:|
| One Trading · Trend Mix | +39,54 % | 7,47 % | 17 | 8 | 265,10 USDC | 283,12 USDC |
| One Trading · Candidat | +47,52 % | 6,05 % | 15 | 4 | 163,65 USDC | 180,38 USDC |
| Revolut X · Trend Mix | +39,69 % | 7,41 % | 17 | 8 | 273,41 USDC | 291,24 USDC |
| Revolut X · Candidat | +47,73 % | 6,05 % | 15 | 4 | 177,04 USDC | 196,35 USDC |

| Actif dans le wallet partagé | Faux départs Mix → candidat | Coût One Trading à J+60 | Coût Revolut X à J+60 |
|---|---:|---:|---:|
| BTC | 4 → 2 | 172,65 → 102,28 USDC | 175,92 → 105,08 USDC |
| ETH | 4 → 2 | 92,45 → 61,37 USDC | 97,49 → 71,96 USDC |

Chez One Trading, le coût de toutes les ventes défavorables passe de 242,05 à 154,86 USDC à 30 jours. L'amélioration du gain, du drawdown et du coût à J+60 se retrouve pour les trois expositions initiales et aux six points de départ historiques du wallet partagé sur les deux plateformes. Les fenêtres se recouvrent. Les coûts sont calculés par omission individuelle. Leur somme décrit les ordres testés et ne s'ajoute pas à la performance.

Sur les baisses majeures externes de la fenêtre historique, BTC reste à J+4 dans les deux scénarios. ETH reste à J+47 et J+49 sur les replis de mars 2024 et août 2025. En décembre 2024, le Mix et le candidat vendent tous deux à J+38. Le Mix repasse brièvement Bull, tandis que le jeu du candidat reste Bear. Le premier Bear qui tient sept jours passe donc de J+52 à J+38. Les premiers départs en cash des études précédentes pouvaient différer sur les dates de **vente effective** faute de position. Les sommets et creux historiques viennent de Coin Metrics et Yahoo Finance archivés. [Protocole des repères externes](etude-timing-trend-externe.md)

SOL est plus nuancé. Du 1er février 2025 au 23 septembre 2026, le preset SOL réduit les faux départs défavorables de deux à un et leur coût de 95,98 à 28,78 USDC. Le gain baisse de 13,39 % à 7,15 % et le drawdown monte de 6,55 % à 10,03 % avec le bag initial. Sur PAXG, le gain passe de 14,78 % à 17,07 % avec un drawdown de 2,78 à 2,93 %. Le preset PAXG ne déclenche aucune liquidation de switch.

## Les 88 jours après le gel des réglages

Wallet partagé avec 30 % déjà investi. Les deux stratégies exécutent une liquidation BTC et une liquidation ETH. Ni l'une ni l'autre n'est suivie d'un retour Bull au 20 décembre.

| Actif | Trend Mix | Candidat | Effet observé |
|---|---|---|---|
| BTC | Vente le 8 novembre | Vente le 30 octobre | **9 jours d'avance**. À partir du sommet D1 du 4 octobre, J+35 vers J+26. La baisse restant jusqu'au creux du 5 décembre passe de 72 % à 78 %. |
| ETH | Vente le 19 octobre | Vente le 19 octobre | Même délai, 18 jours après le plus haut D1 du 1er octobre dans cette fenêtre. |
| PAXG | Bear le 25 septembre | Bear le 25 septembre | Même délai. Aucune vente de switch selon le preset. |
| SOL | Bear le 21 octobre | Bear le 1er novembre | 11 jours de retard de signal pour le preset SOL. Le Rainbow avait déjà vendu la quantité négociable via ses ordres ordinaires. Aucun des deux switches n'exécute de liquidation supplémentaire. |

Les prix BTC clés ont aussi été contrôlés dans l'archive Revolut X et OKX en USDC. Les deux ventes BTC ont une valeur positive par rapport à l'omission à J+30 sur les deux plateformes. L'échéance J+60 n'est atteinte pour aucune des ventes BTC à la fin de la fenêtre. La vente ETH est comparable à J+60 et apporte +80,61 USDC dans les deux scénarios sur One Trading. Son apport est de +80,38 USDC sur Revolut X. Le coût des faux départs de la nouvelle fenêtre demeure donc inconclusif à l'horizon demandé.

| Wallet et plateforme | Trend Mix, gain / drawdown | Candidat, gain / drawdown |
|---|---:|---:|
| BTC + ETH One Trading | −2,66 % / 4,51 % | −2,20 % / 4,04 % |
| BTC + ETH Revolut X | −2,63 % / 4,48 % | −2,23 % / 4,09 % |
| PAXG Kraken | −4,67 % / 5,52 % | −4,67 % / 5,52 % |
| SOL Bitvavo | +0,77 % / 1,42 % | +0,98 % / 1,12 % |

La perte du wallet partagé est plus faible avec le candidat aux trois expositions initiales sur les deux plateformes. Cette fenêtre confirme un signal de protection BTC sur une baisse, avec peu d'événements pour juger la fréquence des fausses liquidations. Pour SOL, le retard du signal et le résultat historique avec bag conduisent à garder un avis séparé de BTC et ETH.

## Reproduction

Le rejeu utilise les presets et séries des études précédentes, plus les fichiers `extension-{actif}.csv` de l'archive. Les bougies sont continues et cotées selon les sources ci-dessus. Lancer `python -m tools.research.rainbow_funded_daily export`, puis les classes `FundedTimingExportTest,FundedSolExportTest` via `test-class:tradeio-5`. Lancer `prepare`, puis `RainbowFundedDailyTest` via la même opération. Terminer avec `finish` et `clean`. Le moteur de référence vérifie jour par jour le cash, les quantités et la valeur pour le Trend Mix avec positions initiales. Le rejeu par omission contrôle l'égalité du wallet la veille des ordres étudiés. [Script de reproduction](../../tools/research/rainbow_funded_daily.py)

Le benchmark compte 110 scénarios avec 675 ventes et 527 rachats évaluables à J+60. Les deux exports Java, le rejeu Java ciblé et 10 tests Python ont réussi. L'analyse mesure des décisions à la clôture et des frais modélisés. Les positions initiales sont théoriques et l'état virtuel Rainbow est amorcé à partir des bougies antérieures. Le benchmark ne mesure pas l'écart de prix entre 23 h 55 et la clôture, conformément à la convention validée.
