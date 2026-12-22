---
statut: journal
sujet: Deux clôtures Bull sur BTC, attente sous pression et extension à SOL
modifié_le: 2026-12-22
---
# Prolonger la confirmation Bull uniquement sous forte pression

**Deux clôtures fixes restent le réglage de référence sur BTC.** Une prolongation jusqu'à dix clôtures quand la pression atteint 0,75 réduit les coûts et écarte une rechute récente. Sur l'historique continu depuis 2021, elle donne un gain inférieur et un drawdown supérieur sur les deux plateformes. Sur SOL, les trois retours Bull du preset n'ont déclenché aucune prolongation dans la fenêtre disponible.

Le test adapte uniquement la confirmation avant le choix du jeu BTC. ETH conserve le fixe asymétrique à 1,25/1,75 ATR avec rachat modulé. PAXG conserve la SMA 75 avec bande protégée. Le Trend Mix sert de référence sur chaque actif. Les évaluations PAXG et ETH retrouvent les trajectoires précédentes. [Benchmark précédent](etude-rainbow-confirmation-jeu-bull.md)

## Wallet BTC + ETH

Départ à 2 000 USDC du 1er janvier 2024 au 23 septembre 2026. Chaque paire présente One Trading puis Revolut X. Le coût à J+60 additionne le manque à gagner des ordres défavorables évalués séparément.

| Réglage | Gain net (%) | Drawdown max (%) | Liquidations | Rechutes sous 14 j | Coût ventes à J+60 (USDC) | Coût rachats à J+60 (USDC) |
|---|---:|---:|---:|---:|---:|---:|
| Trend Mix | 35,86 / 36,22 | 7,85 / 7,34 | 16 / 16 | 6 / 6 | 189,97 / 193,01 | 167,30 / 169,17 |
| Fixe asymétrique, deux clôtures BTC | 44,96 / 45,28 | 6,18 / 5,80 | 14 / 14 | 4 / 4 | 88,70 / 99,81 | 104,95 / 110,19 |
| BTC de deux à dix, seuil 0,75 | 44,25 / 45,13 | 6,47 / 6,29 | 13 / 13 | 3 / 3 | 40,02 / 43,71 | 87,84 / 89,81 |
| BTC de deux à dix, seuil 0,60 et sortie anticipée | 42,69 / 43,51 | 6,41 / 6,24 | 12 / 13 | 2 / 3 | 48,03 / 50,99 | 83,78 / 113,29 |
| Dix clôtures fixes BTC | 43,65 / 44,51 | 6,41 / 6,24 | 11 / 12 | 1 / 2 | 48,03 / 50,99 | 60,04 / 89,05 |

Le seuil 0,75 abaisse le coût, mais l'apport cumulé des rachats favorables à 60 jours sur One Trading passe aussi de 441,92 à 300,75 USDC. Depuis 2021 en continu, il produit +74,99 % avec 10,83 % de drawdown sur One Trading, contre +77,60 % et 9,98 % pour deux clôtures. Sur Revolut X, +76,80 % et 10,81 % contre +78,80 % et 9,91 %. Le gain égale ou dépasse deux clôtures dans trois départs sur huit chez One Trading et cinq chez Revolut X. Le drawdown égale ou améliore la référence dans trois départs sur huit sur chaque plateforme. Sur les trois budgets de 2024, il égale ou dépasse le gain fixe une fois par plateforme. Sur le bloc 2021–2023 en portefeuille séparé, cette règle augmente les rechutes après rachat de une à deux sur les deux plateformes. Le seuil 0,90 n'a déclenché aucune attente récente. Le seuil 0,60 retarde toutes les reprises BTC durables récentes.

Sur BTC isolé avec 1 000 USDC sur One Trading, deux clôtures donnent +20,75 %, 6,03 % de drawdown et trois rechutes. Le seuil 0,75 donne +17,99 %, 6,46 % et deux rechutes. Le Mix donne +18,32 %, 6,44 % et trois rechutes. Sur Revolut X, les trois gains correspondants sont +22,29 %, +20,14 % et +20,05 %, avec les mêmes nombres de rechutes.

## Quel retard paie-t-on pour cette protection ?

Dans le bloc récent, le seuil 0,75 prolonge cinq retours Bull sur neuf. Il annule un des trois Bull courts et ajoute huit jours à trois des six reprises durables par rapport aux deux clôtures fixes, qui ajoutent un seul jour au signal brut. Les six reprises durables sont confirmées. La règle annule le retour du 1er octobre 2025, qui dure neuf jours et affiche une pression de 0,82 à la deuxième clôture. Elle laisse passer celui du 14 janvier 2026, qui dure six jours avec une pression de 0,51.

Les trois reprises durables retardées commencent les 7 février 2024, 21 septembre 2024 et 19 août 2026. Le prix à la confirmation avec le seuil 0,75 est respectivement 15,09 % plus haut, 0,40 % plus bas et 6,60 % plus haut qu'avec deux clôtures fixes. Le délai a donc parfois un coût de prix important. Sur la jambe de hausse BTC du creux du 8 avril 2025 au sommet du 6 octobre, le premier rachat arrive à J+15 avec les deux règles et à J+17 avec le Mix, selon les dates archivées Coin Metrics. Sur la jambe de septembre 2024, la règle prolonge de J+16 à J+24. Le cours de rachat y est légèrement inférieur.

## SOL ajouté au benchmark

Le rejeu SOL commence le 1er février 2025, avec 1 000 USDC sur Bitvavo et le même dernier jour que BTC. Ce lien a des presets Rainbow avec liquidation et rachat de switch. Le point de comparaison est le preset SOL associé au lien de simulation. Le Trend Mix général est aussi rejoué avec ces mêmes paramètres Rainbow.

| Configuration SOL | Gain net | Drawdown | Liquidations | Rechutes | Coût des ventes | Coût des rachats |
|---|---:|---:|---:|---:|---:|---:|
| Trend Mix général | +16,17 % | 6,55 % | 5 | 1 | 98,13 USDC | 6,97 USDC |
| Trend SOL associée au lien | +15,75 % | 6,22 % | 3 | 0 | 31,22 USDC | 22,40 USDC |
| Trend SOL, deux clôtures | +14,57 % | 5,97 % | 3 | 0 | 30,48 USDC | 31,58 USDC |
| Trend SOL, deux à dix avec seuil 0,75 | +14,57 % | 5,97 % | 3 | 0 | 30,48 USDC | 31,58 USDC |

Les trois passages Bull observés avec la Trend SOL durent 54, 106 et au moins 34 jours. Leur pression à la deuxième clôture vaut zéro. Tous les seuils adaptatifs testés donnent donc les mêmes décisions que deux clôtures. C'est un test de transfert du protocole et du moteur avec de vrais presets. Cette fenêtre ne permet pas de mesurer la capacité du seuil à écarter des faux retours Bull SOL après la Trend native. Sur le swing local du 8 avril au 18 septembre 2025, l'attente de deux clôtures déplace la première séquence de sept jours Bull de J+30 à J+31. La part de hausse restante baisse de 58,40 % à 52,25 %. Le Mix passe en Bull plus tôt sur cette jambe, à J+18, avec davantage de ventes coûteuses sur l'ensemble de la période.

Le benchmark couvre 720 scénarios distincts, dont 122 avec comparaison par opération. Les deux passages Java du rejeu et l'export Java SOL ont réussi, de même que les 10 tests Python ciblés. Les 246 trajectoires communes à l'archive précédente coïncident. On compte 1 104 ventes et 876 rachats comparables à 60 jours. Les dates de départ se recouvrent, les seuils sont exploratoires sur l'historique déjà étudié et les frais sont modélisés.

## Méthode et reproduction

Le jeu Rainbow reste Bear durant la confirmation et les ordres ordinaires de ce jeu continuent selon le preset. Au deuxième jour Bull brut consécutif, une pression supérieure ou égale au seuil déclenche une attente plus longue. Elle est fixée pour cet épisode. Une nouvelle bougie Bear annule le candidat. Une des variantes peut écourter l'attente après deux pressions consécutives au plus égales à 0,35, mesurées à partir de la troisième clôture. Une autre exige une pression supérieure ou égale à 0,60 dès les deux premières clôtures. Aucun de ces réglages ne retarde un passage en Bear. Les tests de préfixe vérifient que l'ajout de données futures ne change pas les décisions déjà prises.

Le score entre zéro et un reprend le calcul précédent. Il combine l'opposition de la régression rapide (40 %), le ratio d'efficacité signé à dix jours (35 %) et la cassure basse Donchian à vingt jours (25 %). Le score sert de mesure de pression. Le rapport compare plusieurs seuils et durées observés sur les mêmes historiques. Un score de 0,75 ne représente pas une probabilité de rechute de 75 %. [Benchmark de confirmation précédent](etude-rainbow-confirmation-jeu-bull.md)

Le coût à 60 jours est mesuré en rejouant le même wallet avec omission d'un ordre exécuté à la fois. On soustrait la valeur sans l'ordre de la valeur avec lui. Les résultats négatifs sont additionnés en valeur absolue. Ces trajectoires se recouvrent, les montants ne s'ajoutent pas au rendement. Une rechute après rachat désigne un retour au jeu Bear dans les 14 jours après l'achat de switch qui suit une liquidation exécutée. Un Bull court dure au plus 14 jours dans le signal brut. Les retards se mesurent depuis la première clôture Bull brute. Les hausses de référence BTC sont vérifiées sur les séries externes archivées. Les hausses SOL sont des swings rétrospectifs de 25 % et 45 % mesurés sur la même série Bitvavo que le rejeu.

Sources SOL lues dans la base locale. La série `candle` Bitvavo `SOL-USDC` contient 805 bougies D1 UTC du 11 juillet 2024 au 23 septembre 2026. Le lien de simulation SOL utilise le preset Trend 10 révision 2 et les presets Rainbow 23 (Bull) et 22 (Bear), révision 1. La Trend utilise des régressions 20/40/80, une confirmation de huit jours, une SMA 50 et des bandes à 3,4 ATR(5) sur clôture. La taille de base est 1 USDC. Les jeux prévoient une liquidation complète, un cooldown de 30 jours et un rachat de 20 % du cash au retour Bull. Le rejeu applique le minimum de 5 USDC de Bitvavo, les arrondis de l'instrument et le coût de 0,080522 % observé dans le test local du lien. L'exposition reprend la bande 0–30 % et la marge de 15 du banc. Le choix de simuler SOL seul et le départ du 1er février 2025 permettent la préparation des indicateurs et du Rainbow en USDC. XRP n'a pas été ajouté. Ses presets locaux désactivent les ordres de switch étudiés.

Pour reproduire, remettre `d1_SOL.csv` et `sol-presets.csv` de l'archive sous `target/rainbow-bull-risk` et conserver les résultats d'entrée des benchmarks précédents. Générer la classe `SolBullRiskExportTest` à partir de son gabarit avec `rainbow_economic_setup.write` dans le package `service/dca/atr`, puis la lancer via `test-class:tradeio-5`. Exécuter `python -m tools.research.rainbow_bull_risk prepare`, puis `RainbowBullRiskTest` via la même opération. Exécuter `robustness`, rejouer la classe, puis lancer `finish` et `clean`. [Script de rejeu](../../tools/research/rainbow_bull_risk.py) · [Gabarit de l'export SOL](../../tools/research/SolBullRiskExportTest.java.in) · [Tests](../../tools/research/test_rainbow_bull_risk.py)
