---
statut: journal
sujet: Bande ATR adaptative de Trend Mix, délai et coût des liquidations Rainbow
modifié_le: 2026-12-22
---
# La bande adaptative accélère-t-elle les bonnes ventes ?

Étude du 22 décembre 2026, hors ligne. **Sur ETH, les deux derniers retards sont récupérés. Une bande basse fixe à 1,25 ATR et une bande haute à 1,75 ATR y parviennent également.** La combinaison adaptative BTC + ETH rapporte davantage récemment. L'asymétrie fixe protège mieux le portefeuille sur l'historique continu depuis 2021. Je retiens cette dernière comme candidate à valider si la priorité reste d'éviter les fausses liquidations.

Toutes les variantes partent du [dernier benchmark Rainbow](etude-rainbow-cout-economique-trend.md), avec les mêmes six jeux, données D1, frais, règles de dimensionnement et limites d'exposition. L'étude change le seuil de Trend. Les SMA internes au Rainbow et les ordres ordinaires restent inchangés. Le Mix original garde ses rachats de 20 %. Dans les autres variantes, BTC conserve son rachat de 20 % et ETH son rachat modulé entre 10 et 30 % comme au dernier benchmark. Les deux conservent la vente totale au passage Bear. Les chiffres sont des simulations nettes de frais modélisés, sans apports et sans annualisation.

## Portefeuille partagé, 2 000 USDC du 01/01/2024 au 23/09/2026

Chaque vente exécutée au changement de régime est comparée à un rejeu qui omet uniquement cette vente. Le coût brut à J+60 additionne les écarts défavorables en valeur absolue. La dernière colonne isole les ventes suivies d'un retour Bull en moins de 30 jours. Les trajectoires se chevauchent, ces sommes ne sont donc pas des gains récupérables. Le drawdown est la baisse maximale du portefeuille en amplitude positive.

| One Trading | Gain | Drawdown | Régimes courts | Ventes défavorables | Coût brut à 60 j | Retours rapides et leur coût |
|---|---:|---:|---:|---:|---:|---:|
| Trend Mix | 35,86 % | 7,85 % | 15 | 9/16 | 189,97 | 7 · 172,36 |
| Dernier benchmark | 43,09 % | 7,43 % | 8 | 6/14 | 118,74 | 3 · 76,04 |
| ETH adaptatif seul | 44,28 % | 7,32 % | 8 | 6/14 | 123,05 | 3 · 79,03 |
| BTC et ETH adaptatifs | 45,61 % | 7,03 % | 9 | 6/14 | 117,77 | 3 · 82,24 |
| BTC précédent, ETH fixe asymétrique | 43,62 % | 7,43 % | 8 | 6/14 | 118,65 | 3 · 76,04 |

| Revolut X | Gain | Drawdown | Régimes courts | Ventes défavorables | Coût brut à 60 j | Retours rapides et leur coût |
|---|---:|---:|---:|---:|---:|---:|
| Trend Mix | 36,22 % | 7,34 % | 15 | 9/16 | 193,01 | 7 · 175,69 |
| Dernier benchmark | 43,42 % | 7,18 % | 8 | 6/14 | 130,96 | 3 · 84,18 |
| ETH adaptatif seul | 44,77 % | 7,07 % | 8 | 6/14 | 132,49 | 3 · 85,71 |
| BTC et ETH adaptatifs | 46,02 % | 6,78 % | 9 | 6/14 | 128,35 | 3 · 88,60 |
| BTC précédent, ETH fixe asymétrique | 44,01 % | 7,18 % | 8 | 6/14 | 131,09 | 3 · 84,18 |

Les six ventes défavorables restent six sur les deux places. Les trois retours rapides sont tous défavorables. Avec les deux bandes adaptatives, le coût de ces trois épisodes augmente de 6,20 USDC sur One Trading et de 4,42 sur Revolut X face au dernier essai. Sur One Trading, le coût brut de toutes les sorties défavorables baisse de 115,84 à 92,05 USDC à 30 jours et de 121,16 à 114,06 USDC à 90 jours. Douze ventes sur quatorze retrouvent 90 % de la quantité initiale sous 90 jours, comme au dernier essai.

Adapter aussi la bande de retour Bull sur les deux actifs (`Dual`) provoque 17 régimes courts et huit ventes suivies d'un retour rapide, pour un coût brut toutes sorties de 165,08 USDC à 60 jours sur One Trading. Cette variante compromet la stabilité recherchée.

## Par actif, 1 000 USDC chacun, même période

La colonne « coût » porte sur toutes les ventes défavorables à 60 jours. Les performances individuelles ne s'additionnent pas dans le wallet partagé.

| Actif et place | Réglage | Gain | Drawdown | Régimes courts | Coût en USDC |
|---|---|---:|---:|---:|---:|
| BTC One Trading | Mix | 18,32 % | 6,44 % | 8 | 65,80 |
| | Dernier, SMA 75 | 22,21 % | 6,41 % | 5 | 42,72 |
| | Large adaptative | 23,64 % | 6,10 % | 6 | 38,63 |
| BTC Revolut X | Mix | 20,05 % | 5,95 % | 8 | 68,17 |
| | Dernier | 23,71 % | 6,34 % | 5 | 48,34 |
| | Large adaptative | 25,29 % | 6,02 % | 6 | 45,82 |
| ETH One Trading | Mix | 36,21 % | 8,28 % | 7 | 85,69 |
| | Dernier, 1,75 ATR | 44,42 % | 7,48 % | 3 | 65,79 |
| | Rapide adaptative | 46,88 % | 6,69 % | 3 | 69,16 |
| | Fixe 1,25 / 1,75 | 44,50 % | 6,72 % | 3 | 65,79 |
| ETH Revolut X | Mix | 34,98 % | 8,39 % | 7 | 83,63 |
| | Dernier | 43,81 % | 7,53 % | 3 | 66,72 |
| | Rapide adaptative | 46,54 % | 6,75 % | 3 | 67,05 |
| | Fixe 1,25 / 1,75 | 44,09 % | 6,77 % | 3 | 66,72 |
| PAXG Kraken | Mix | 10,33 % | 2,85 % | 8 | — |
| | Dernier, SMA 75 | 12,75 % | 3,03 % | 7 | — |
| | Adaptative protégée | 13,15 % | 3,01 % | 5 | — |
| | Rapide adaptative | 13,73 % | 3,00 % | 7 | — |

BTC large améliore le gain et le drawdown isolés sur les huit départs face à la SMA 75 du dernier essai, mais a deux sorties rapides en 2021–2023 contre une. Sur ETH, le 12 octobre 2024 reste l'unique sortie perdante récente des variantes retenues, avec retour Bull après 26 jours. Sur PAXG, aucune vente automatique de switch n'est activée. La route Kraken via BTC est approximative. La variante protégée réduit les phases courtes, mais son drawdown dépasse celui du Mix. Deux des trois grandes baisses PAXG n'ont aucun Bear durable pendant la jambe de baisse et la troisième est détectée à J+17, comme avec la SMA 75.

## Est-ce réellement plus tôt ?

Premier Bear tenant au moins sept jours sur la baisse externe, puis première liquidation exécutée sur l'actif isolé. Les sommets et creux sont rétrospectifs. Les séries Coin Metrics et Yahoo Finance archivées pour [l'étude de timing](etude-timing-trend-externe.md) ont été revérifiées par empreinte. Les deux sources donnent les mêmes délais ci-dessous. Elles ne servent jamais à piloter le signal.

| Sommet | Mix, signal / vente | Dernier, signal / vente | Adaptatif, signal / vente | Fixe asymétrique, signal / vente |
|---|---:|---:|---:|---:|
| BTC 06/10/2025 | 4 / 4 j | 4 / 4 j | 4 / 4 j | 4 / 4 j |
| ETH 11/03/2024 | 47 / 115 j | 47 / 115 j | 39 / 105 j | 47 / 115 j |
| ETH 06/12/2024 | 52 / 38 j | 58 / 58 j | 38 / 38 j | 38 / 38 j |
| ETH 22/08/2025 | 49 / 49 j | 61 / 61 j | 49 / 49 j | 49 / 49 j |

En mars 2024, il n'y a rien à liquider au premier signal ETH. À la première vente effective, la part de la baisse de prix restant jusqu'au creux passe de 46,43 % à 60,85 % avec l'adaptation rapide. En décembre 2024 elle passe de 54,01 % à 65,37 %, et en août 2025 de 68,41 % à 70,49 % avec les deux nouvelles méthodes. Sur BTC elle reste à 83,30 %. Une seule baisse majeure BTC est disponible.

Pour le sommet du 6 décembre 2024, **le Mix avait déjà vendu le 13 janvier 2025**, puis était revenu Bull deux jours plus tard. Le dernier benchmark attendait le 2 février. Les nouvelles méthodes vendent le 13 janvier et restent en Bear 112 jours. Dans le wallet One Trading, la vente du Mix coûte 3,87 USDC à J+60. Celle de la variante asymétrique apporte 57,81 USDC face à son propre scénario sans vente. Pour le sommet d'août 2025, vendre le 10 octobre rapporte 8,57 USDC face à l'omission, contre 20,38 USDC pour la vente plus tardive du 22 octobre dans le dernier benchmark. Chaque trajectoire a son propre bag.

## Robustesse et apport de l'adaptation

| Rejeu continu du 01/01/2021 au 23/09/2026 | Gain One | Drawdown One | Gain Revolut X | Drawdown Revolut X | Régimes courts |
|---|---:|---:|---:|---:|---:|
| Trend Mix | 61,32 % | 11,78 % | 63,41 % | 11,31 % | 20 |
| Dernier benchmark | 75,09 % | 10,18 % | 74,98 % | 10,01 % | 15 |
| ETH adaptatif seul | 77,81 % | 12,57 % | 78,26 % | 12,53 % | 19 |
| BTC et ETH adaptatifs | 79,30 % | 12,46 % | 79,91 % | 12,40 % | 21 |
| BTC précédent, ETH fixe asymétrique | 77,87 % | 10,01 % | 78,45 % | 9,94 % | 15 |

Le drawdown maximal des combinaisons adaptatives sur One Trading court du 29 mars au 9 novembre 2022. Par exemple, avec les deux actifs adaptatifs, ETH vend le 27 août, rachète 464,55 USDC le 9 septembre et revend 360,46 le 18 septembre. La configuration précédente reste Bull sur cette séquence jusqu'au 21 septembre. L'épisode illustre le risque de réexposition, sans attribuer tout le drawdown à une transaction.

Sur le bloc séparé 2021–2023, le wallet One Trading compte cinq retours rapides avec les deux bandes adaptatives, dont quatre défavorables pour 146,40 USDC. Le dernier benchmark en a trois pour 106,95 USDC. La règle asymétrique en a deux pour 95,19 USDC. Le coût brut de toutes les sorties défavorables est respectivement de 272,99, 244,85 et 218,87 USDC. Les opérations dont l'horizon dépasse le bloc sont exclues de ce calcul.

Les huit dates de départ et les trois budgets sont ceux du [protocole précédent](etude-rainbow-cout-economique-trend.md). Face au dernier benchmark, les deux bandes adaptatives améliorent le gain sur huit départs et le drawdown est égal ou inférieur sur six, sur les deux places. L'asymétrie fixe améliore le gain sur sept départs et le drawdown est égal ou inférieur sur cinq chez One Trading, six chez Revolut X. Sur les trois budgets du départ 2024, les deux solutions améliorent le gain sans dégrader le drawdown.

**Contrôle de la contribution du score.** Pour isoler la bande de sortie ETH, BTC reste en SMA 75 fixe et le rachat ETH demeure modulé. En 2024–2026, une sortie fixe à 0,50 ATR, la force seule et la règle rapide complète aboutissent aux mêmes gains, drawdowns et coûts à 60 jours, malgré quelques jours de régime différents. En continu depuis 2021 sur One Trading, la force seule donne +81,35 % avec 11,03 % de drawdown, la pression seule +76,96 % avec 12,80 % et la formule rapide complète +77,81 % avec 12,57 %. Le bénéfice supplémentaire de la pression n'est donc pas établi. Le changement de seuil de retour Bull explique en particulier pourquoi la solution fixe 1,25 / 1,75 arrive à maintenir la sortie du 13 janvier 2025.

Les choix sont exploratoires. Les fenêtres sont corrélées, la période récente a déjà servi aux études précédentes et les témoins supplémentaires ont été introduits après les premiers résultats. Il faut une période inédite pour valider la règle. Les clôtures journalières, les coûts proportionnels et le démarrage sans bag ne reproduisent pas les soldes et exécutions réels.

## Règles et reproduction

Le calcul reprend [la force avant attaque](etude-force-avant-attaque.md) sur le régime de la variante jusqu'à la veille. La force combine le score des régressions et la distance à la SMA de soutien. La pression opposée P combine régression rapide (40 %), efficacité directionnelle à dix jours (35 %) et cassure Donchian (25 %). La force F est la moyenne du soutien courant lissé sur cinq jours et du soutien sur au plus dix jours avant l'attaque si disponible. D mesure la perte de soutien ramenée à cinq jours. La résistance R vaut `(0,5 + 0,5 × F) × (1 − D) × (1 − P)`. Les trois variables sont bornées entre zéro et un. Les données du jour sont celles de la bougie finale. La première date d'adaptation est le 1er janvier 2021.

- `Mix` désigne la référence originale. `S75:SlowRebuy` désigne la référence précédente, BTC en SMA 75 et 1,25 ATR, ETH en SMA 100 et 1,75 ATR. Le séparateur place BTC avant ETH. Sur PAXG, la référence précédente est `S75`.
- `Wide:Fast` adapte les sorties BTC entre 0,75 et 2,25 ATR et ETH entre 0,50 et 1,75 ATR. Le multiplicateur vaut le minimum plus R fois l'écart entre maximum et minimum. Sur BTC, la bande reste au moins à 1,25 sans clôture sous la SMA 30. `S75:Fast` change uniquement la sortie ETH. Ici `Fast` est une variante adaptative propre à cette étude.
- `Smooth` va de 0,75 à 1,75. `Guard` garde au moins la largeur précédente en l'absence d'attaque en clôture. `Wick` impose alors au moins 2 ATR. `Shock` exige une attaque avec P ≥ 0,50 pour réduire la largeur. `Dual` applique aussi la logique protégée au retour en Bull avec SMA 50 de soutien (30 sur PAXG). `Strong` et `Pressure` remplacent R par le soutien courant ou 1 − P. `ForceOnly` et `RiskOnly` font de même sur la plage de la formule rapide.
- `Fix050` à `Fix225` imposent une largeur basse fixe lorsque le régime précédent est Bull. `Asym125` et `Asym050` appliquent aussi ce seuil bas en Bear. Les régimes ETH de chaque paire de témoins correspondants coïncident sur les 2 092 dates. La solution fixe retenue est `S75:Asym125`. En dehors de `Dual`, la bande haute garde sa largeur précédente. La régression garde sa priorité. La mèche basse et la clôture haute restent les prix de test.
- Les règles de rachat, de frais et d'omission d'une vente sont identiques au dernier benchmark. Un retour rapide compte une vente exécutée suivie d'un retour Bull en moins de 30 jours. Les régimes courts incluent les deux sens. Aucun calcul de coût n'est interprétable sans comparaisons à l'horizon demandé.

Pour reproduire, conserver les entrées des études précédentes dans `target/trend-timing` et `target/rainbow-economic`. Utiliser un dossier `target/rainbow-bands` neuf. Lancer `python -m tools.research.rainbow_bands prepare`, puis la classe `RainbowBandsTest` via `test-class:tradeio-5`. Répéter cette alternance pour `detail`, `controls` et `dates`. Terminer par les commandes Python `finish` puis `clean`. Le [générateur](../../tools/research/rainbow_bands.py) s'appuie sur le [gabarit Rainbow](../../tools/research/RainbowEconomicTest.java.in), l'[analyse économique](../../tools/research/rainbow_economic.py) et les [tests dédiés](../../tools/research/test_rainbow_bands.py).

Les quatre passages Java et les 46 tests Python ont réussi. Les régimes des références sont vérifiés jour par jour contre Java, le Mix contre le moteur original et 140 scénarios communs contre l'archive précédente. Les 969 scénarios comprennent les variantes, les témoins et les contrôles de robustesse. Les 2 895 ventes avec comparaison à 60 jours sont des simulations répétées sur les mêmes marchés. Les relectures individuelles portent sur les deux blocs séparés, au budget central. Les autres budgets et départs servent à vérifier les trajectoires. Les fichiers `all-runs.csv`, `all-exits.csv`, `timing.csv` et `bands.csv` contiennent les résultats, ventes, détections et seuils journaliers.
