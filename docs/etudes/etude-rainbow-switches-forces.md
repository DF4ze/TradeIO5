---
statut: journal
sujet: Calibration Trend avec vente et rachat Rainbow forcés sur six actifs
modifié_le: 2026-12-22
---
# Trend et Rainbow avec les ordres au changement de régime

La vente totale au passage Bear et le rachat de 20 % du cash au retour Bull changent la conclusion sur XRP et TAO. Sur la dernière baisse, l'activation ramène la perte simulée du Mix de 16,33 % à 10,71 % sur XRP et de 13,60 % à 8,62 % sur TAO. Sur PAXG, elle augmente légèrement la perte. BTC, ETH et SOL avaient déjà ces options dans leurs presets de référence.

## Réglages et décisions

Les coefficients se lisent **Bear / Bull** et s'appliquent à l'ATR(5). Tous les gagnants emploient la mèche basse côté Bear, la clôture côté Bull et une seule clôture finale côté Bear. Ils gardent les régressions 14/30/60 et leur confirmation de dix jours. La colonne Bull indique la confirmation finale après composition SMA et régressions.

| Actif | Gagnant de la grille | Clôtures Bull | Décision après les contrôles |
|---|---|---:|---|
| BTC | SMA 75 · 1,25 / 1,75 | 1 | Candidat prioritaire en simulation. Garder SMA 75 · 1,25 / 1,25 à deux clôtures en témoin. Il offre un drawdown inférieur en continu et sur 2021–2023. |
| ETH | SMA 50 · 3,40 / 3,40 | 2 | Garder le candidat précédent SMA 100 · 1,25 / 1,75 à une clôture comme alternative. Le Mix reste un bon témoin. Le gagnant de grille dépend du début 2025 et sous-performe les deux sur 2021–2023. |
| PAXG | SMA 50 · 2,50 / 2,50 | 1 | Candidat si le switch est activé en simulation. Garder le preset habituel comme référence pour l'activation. La liquidation forcée n'améliore pas le dernier bloc. |
| SOL | SMA 50 · 1,25 / 1,75 | 1 | Conserver le preset natif comme référence, SMA 50 · 3,40 / 3,40 sur clôtures, régressions 20/40/80 et confirmation de régression de huit jours. Le candidat plus rapide gagne en continu et perd sur les fenêtres ancienne et récente isolées. |
| XRP | SMA 75 · 1,25 / 2,25 | 2 | Candidat en simulation avec les switches. Garder aussi une clôture Bull en témoin. Elle gagne 0,88 point de valeur finale par rapport à deux clôtures en continu, avec 0,12 point de drawdown supplémentaire. Le Mix garde un avantage net sur 2021–2023. |
| TAO | SMA 75 · 0,75 / 0,75 | 1 | Candidat prioritaire en simulation avec les switches. Le natif SMA 50 · 1 / 1 sur ATR(3), mèche basse et une clôture par sens, reste le témoin. |

## Coût et délai des ventes

Sur les trois blocs de sélection, les valeurs vont du **Trend Mix avec switches forcés** au **gagnant avec les mêmes switches**. Les frais sont compris dans les rejeux. Une fausse liquidation est une vente exécutée, suivie d'un retour Bull en moins de 30 jours et d'un wallet qui vaut moins à J+60 qu'en omettant cette seule vente. La somme couvre les écarts négatifs observables. Le dernier délai est la médiane des avances sur les mêmes baisses, parmi celles où les deux variantes ont exécuté une vente entre sommet et creux confirmés.

| Actif | Gain moyen | Drawdown moyen | Fausses liquidations à J+60 | Coût à J+60 | Vente avancée, médiane |
|---|---:|---:|---:|---:|---:|
| BTC | +3,80 → +4,82 % | 3,75 → 3,12 % | 2 → 0 | 25,43 → 0 USDC | 7,5 j sur 2 |
| ETH | +6,99 → +10,83 % | 10,03 → 6,50 % | 0 → 0 | 0 → 0 USDC | 0 j sur 1 |
| PAXG | +2,10 → +2,91 % | 3,59 → 2,68 % | 1 → 0 | 14,40 → 0 USDC | 1 j sur 1 |
| SOL | +5,59 → +6,35 % | 4,37 → 3,83 % | 1 → 0 | 40,13 → 0 USDC | 4 j sur 3 |
| XRP | +0,02 → +3,41 % | 13,00 → 9,71 % | 2 → 0 | 26,81 → 0 USDC | 4,5 j sur 2 |
| TAO | −0,40 → +3,61 % | 13,54 → 12,31 % | 0 → 0 | 0 → 0 USDC | 2 j sur 3 |

Le nombre de ventes réellement évaluables à J+60 dans ces blocs va de 1 à 5 par actif et par variante. Les pertes de toutes les sorties à J+60, y compris sans retour Bull rapide, sont dans `grossLoss60`. Par exemple BTC atteint 0 USDC de faux départs avec le candidat, mais garde 16,82 USDC de pertes sur d'autres ventes dans les blocs de sélection. Les coûts calculés par omission individuelle ne s'additionnent pas au P&L.

## Dernier bloc, du 24 septembre au 20 décembre 2026

| Actif | Mix, switches coupés | Mix, switches forcés | Gagnant, switches forcés | Vente du Mix → gagnant sur le repli observé |
|---|---:|---:|---:|---|
| BTC | −8,85 % | −2,82 % | −2,08 % | 8 nov. → 30 oct. · 9 jours d'avance et 78 % de la baisse encore devant, contre 72 % |
| ETH | −13,46 % | −2,68 % | −2,68 % | 19 oct. → 19 oct. |
| PAXG | −4,67 % | −4,77 % | −5,01 % | 25 sept. → 24 sept. · la seconde vente précède le sommet de référence d'un jour |
| SOL | −14,71 % | +0,77 % | +0,09 % | Aucune vente exécutée au switch dans les deux cas |
| XRP | −16,33 % | −10,71 % | −10,71 % | 17 oct. → 17 oct. |
| TAO | −13,60 % | −8,62 % | −8,62 % | 23 oct. → 23 oct. · le natif vend le 22 oct. |

Sur SOL, le gagnant passe Bear 19 jours avant le natif, mais la quantité négociable a déjà été vendue par les ordres ordinaires. L'écart entre ON et OFF dépend aussi de l'état Rainbow construit à l'amorçage. Par exemple sur le preset natif, le rejeu ON vend via un ordre ordinaire le 28 septembre, et le rejeu OFF ne génère pas cet ordre. Il n'y a pas de rachat de switch dans ce bloc. Le gain final du natif ON est +0,98 % avec 1,12 % de drawdown, contre +0,09 % et 2,34 % pour le gagnant.

Sur PAXG, le coût à J+60 de la vente du 24 septembre est de 3,29 USDC contre 0,78 USDC pour celle du 25. Ces ventes restent hors de la catégorie « fausse liquidation » au sens du tableau, faute de retour Bull rapide. Pour BTC et TAO, les ventes de ce bloc sont encore incomplètes à J+60 à la coupure du benchmark.

Sur le wallet partagé BTC + ETH, les gagnants et le couple précédent font jeu égal dans ce bloc. Sur One Trading, ils passent de −2,66 % à −2,20 % de valeur finale face au Mix, et de 4,51 % à 4,04 % de drawdown. Sur Revolut X, ils passent de −2,63 % à −2,23 % et de 4,48 % à 4,09 %.

## Ce que les autres fenêtres changent

- **BTC**. En continu depuis février 2025, le gagnant donne +8,72 % et 5,31 % de drawdown, contre +5,15 % et 6,30 % pour le Mix. Le candidat à deux clôtures donne +7,78 % et 4,40 %. Tous deux ramènent le coût des faux départs de 25,00 à 0 USDC. Sur 2021–2023, le candidat à deux clôtures donne +40,37 % et 12,02 % de drawdown, contre +38,85 % et 12,88 % pour le gagnant.
- **ETH**. En continu, la SMA 50 donne +33,14 % et 8,31 % de drawdown, contre +18,12 % et 18,92 % pour le Mix et l'asymétrique 100. Sur 2021–2023, le Mix donne +49,56 % et 8,66 %, l'asymétrique 100 +45,94 % et 11,04 %, et la SMA 50 +33,36 % et 13,19 %. La SMA 50 n'apporte aucune avance sur la vente du dernier bloc.
- **PAXG**. Sur 2024 avec switches, le gagnant donne +4,12 % et 2,22 % de drawdown, contre −0,61 % et 4,53 % pour le Mix. Sur 2021–2023, il ramène le coût des faux départs de 40,56 à 0 USDC. Sur la dernière baisse, le témoin sans switch fait mieux. Les transactions sont modélisées via BTC et les frais Kraken du banc.
- **SOL**. En continu, la SMA 50 asymétrique donne +14,22 % et 4,86 % de drawdown, contre +13,10 % et 6,55 % pour le Mix et +6,91 % et 10,03 % pour le natif. Elle réduit le coût des faux départs du Mix de 95,98 à 54,14 USDC. Le natif en coûte 28,78 USDC. Du 1er décembre 2024 au 31 janvier 2025, le natif donne +0,68 %, le Mix −3,58 % et l'asymétrique −7,11 %.
- **XRP**. En continu, le gagnant passe de −15,42 % à −3,34 % de valeur finale, de 17,74 % à 16,14 % de drawdown et de 27,43 à 0 USDC de faux départs face au Mix forcé. Sur 2021–2023, il donne +66,65 % et 23,23 % de drawdown face à +125,83 % et 14,87 % pour le Mix. Ce contrôle ancien repose sur un proxy Binance USDT.
- **TAO**. En continu avec Binance USDC, la SMA 75 passe de −11,45 % à +0,45 %, de 19,16 % à 14,43 % de drawdown et de 41,21 à 18,32 USDC de coût des faux départs face au Mix forcé. Le natif avec switches donne −1,23 %, 18,06 % et 19,06 USDC. Les bougies Binance USDT sur le même trajet confirment l'ordre des variantes face au Mix (−15,53 % → −3,75 %). Du 1er juillet au 20 décembre 2026 avec les bougies OKX USDC, le passage du Mix à la SMA 75 donne −1,76 % → −1,15 % et 12,99 % → 12,49 % de drawdown. La vente intervient le 23 octobre dans les deux cas et aucune des deux n'est évaluable à J+60. Sur la courte fenêtre de fin 2024, la SMA 75 vend dix jours avant le Mix, mais son drawdown de 6,43 % reste supérieur à celui du natif (5,23 %).

## Protocole et reproductibilité

- **Rainbow.** J'ai copié les presets précédents, forcé la vente totale à Bull → Bear et le rachat fixe de 20 % du cash disponible à Bear → Bull. J'ai gardé les délais Bear existants, dont zéro jour pour les trois actifs nouvellement activés, les paramètres d'ordres ordinaires, la réserve et le modèle d'exécution de chaque place. Les groupes `current` et `off` contrôlent respectivement les réglages actuels et la désactivation des deux ordres, avec amorçage cohérent pour chaque scénario. Les presets utilisés sont archivés.
- **Capital et clôtures.** Le rejeu isolé part de 1 000 USDC dont 30 % déjà investis. Le contrôle BTC + ETH part de 2 000 USDC, avec 20 % en BTC, 10 % en ETH et 70 % de cash partagé. Les ordres se font au close D1 par convention pour 23 h 55. Les OHLC de la journée sont disponibles au calcul. Les frais et minimums sont modélisés, sans simulation de carnet. Les autres actifs reprennent les séries D1 de la calibration précédente.
- **TAO.** L'API spot Binance fournit 759 bougies brutes TAO/USDC du 22 novembre 2024 au 20 décembre 2026, et 984 bougies brutes TAO/USDT du 11 avril 2024 au 20 décembre 2026. J'ai écarté la première séance partielle de chaque paire, qui contient une mèche de cotation. Le flux principal prend TAO/USDT pour amorcer la Trend jusqu'au 22 novembre 2024 puis TAO/USDC. Tous les trades mesurés dans le flux principal sont sur le segment USDC. Les contrôles changent le flux de bougies. Le modèle d'exécution TAO reste OKX, y compris dans les replays alimentés par Binance. [API spot Binance](https://developers.binance.com/en/docs/catalog/core-trading-spot-trading/api/rest-api/market) · [Données D1](donnees-d1-recherche.md)
- **Sélection.** La même grille de 112 candidats par actif a été rejouée sur février–juin 2025, juillet–décembre 2025 et janvier–23 septembre 2026. J'ai étendu aux six actifs le classement économique des actifs à liquidation (drawdown 30 %, gain 25 %, coût des faux départs 20 %, retard Bear 20 %, retard Bull 5 %). La présélection utilise le nombre de ventes suivies d'un retour rapide comme proxy du coût. Les contraintes par rapport au natif forcé sont celles de la première calibration. Le classement retient un seul gagnant par actif avant le dernier bloc. La reprise en continu recouvre les blocs de sélection et les périodes antérieures restent des tests rétrospectifs. [Première calibration](etude-calibration-trend-six-actifs.md)
- **Vérification.** 2 055 scénarios de grille, 156 finalistes et 265 scénarios de comparaison et de contrôle. Les 1 026 scénarios de grille de BTC, ETH et SOL reproduisent les six mesures vérifiées de la calibration précédente. Les trois passages du test Java ciblé et les 53 tests Python de recherche réussissent. Aucune modification du live.

Restaurer le groupe `rainbow-per-asset-calibration` puis le groupe `rainbow-forced-switch` pour réutiliser les bougies et les caches Binance. Pour rejouer, exécuter `python -m tools.research.rainbow_forced_switch prepare`, puis lancer `RainbowPerAssetCalibrationTest` via `test-class:tradeio-5`. Exécuter `shortlist` dans le même module et relancer la classe, puis `freeze` et un dernier passage de la classe. Les commandes `finish` et `clean` produisent les synthèses et retirent les sources temporaires de test. [Script Python](../../tools/research/rainbow_forced_switch.py) · [Synthèse CSV](../../tools/research/artifacts/runs/rainbow-forced-switch/synthese.csv) · [Catalogue et restauration](../../tools/research/artifacts/README.md)
