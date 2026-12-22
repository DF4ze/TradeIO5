---
statut: journal
sujet: Emplacements et formats des bougies D1 pour les benchmarks
modifié_le: 2026-12-22
---
# Réutiliser les bougies D1 dans les études

Les chemins sont relatifs à la racine de TradeIO-5. Les séries suivies par Git sont utilisables dès le checkout. Les fichiers sous `target/` sont des sorties ou des entrées locales de benchmark à restaurer si le dossier a été nettoyé.

## Historiques suivis par Git

| Actif | Fichier OHLC | Source | Dates UTC incluses | Bougies |
|---|---|---|---|---:|
| BTC | [`tools/rainbow-replay/data/d1_BTC.csv`](../../tools/rainbow-replay/data/d1_BTC.csv) | Binance BTC/USDT | 2017-08-17 au 2026-09-24 | 3 326 |
| ETH | [`tools/rainbow-replay/data/d1_ETH.csv`](../../tools/rainbow-replay/data/d1_ETH.csv) | Binance ETH/USDT | 2017-08-17 au 2026-09-24 | 3 326 |
| PAXG | [`tools/rainbow-replay/data/d1_PAXG.csv`](../../tools/rainbow-replay/data/d1_PAXG.csv) | Binance PAXG/USDT | 2020-08-28 au 2026-10-02 | 2 227 |

Format sans en-tête, séparateur virgule, décimales au point. Chaque ligne représente l'ouverture de la journée UTC sous forme de timestamp Unix en millisecondes, puis `open,high,low,close`. Les jours sont contigus et triés. Les trois séries OHLC coïncident avec les JSON historiques de calibration, qui comprennent aussi le volume. [JSON BTC](../../tools/calibration/btcusdt_klines_d1_full.json) · [JSON ETH](../../tools/calibration/ethusdt_klines_d1_full.json) · [JSON PAXG](../../tools/calibration/paxgusdt_klines_d1_full.json)

Pour élargir une étude à d'autres actifs, le dossier [`tools/rainbow-replay/data-bench/`](../../tools/rainbow-replay/data-bench/) contient ADA, AVAX, BNB, DOGE, DOT, LINK, LTC, SOL, TAO et XRP. Ces séries historiques Binance en USDT ont **six colonnes** avec le volume en dernière position. Le manifeste donne la paire, les dates et l'empreinte de chaque fichier. [Manifeste](../../tools/rainbow-replay/data-bench/manifest.json) · [Exporteur](../../tools/bench-data/fetch_binance_d1.py)

Le nom générique `d1.csv` est aussi utilisé par le banc de parité Pine. Le script de conversion écrit **quatre colonnes** `timestamp_ms,high,low,close` dans le dossier passé en argument. Le lecteur du banc Pine et les fichiers de rejeu à cinq colonnes attendent donc des formats différents. [Convertisseur Pine](../../tools/pine/rainbow_atr_pine_port.py)

## Séries locales des derniers benchmarks

| Jeu de données | Emplacement dans le dépôt de travail | Récupération |
|---|---|---|
| SOL/USDC Bitvavo, 805 bougies du 2024-07-11 au 2026-09-23 | `target/rainbow-bull-risk/d1_SOL.csv` | `data/d1_SOL.csv` dans `benchmark-rainbow-risque-bull-btc-sol.zip`. [Étude SOL](etude-rainbow-confirmation-risque-btc-sol.md) |
| Extension de 88 jours par actif, du 2026-09-24 au 2026-12-20 | `target/rainbow-funded-daily/extension-{BTC,ETH,PAXG,SOL}.csv` | Les quatre fichiers `data/extension-*.csv` dans `benchmark-rainbow-wallet-investi.zip`. |
| Séries assemblées jusqu'au 2026-12-20 pour le rejeu avec wallet investi | `target/rainbow-funded-daily/d1_{BTC,ETH,PAXG,SOL}.csv` | Remettre les extensions et le fichier SOL aux emplacements ci-dessus, puis lancer `python -m tools.research.rainbow_funded_daily export`. [Étude et protocole](etude-rainbow-candidat-fige-wallet-investi.md) |

Les archives sont les pièces jointes des études correspondantes. Elles ne sont pas suivies dans Git. Dans les séries assemblées, le préfixe s'arrête au 2026-09-23 avant la jonction. Les extensions proviennent de One Trading BTC/USDC et ETH/USDC, Kraken PAXG/USD et Bitvavo SOL/USDC. L'étude considère la clôture D1 comme le prix de décision à 23 h 55 UTC par convention. Ces colonnes ne contiennent aucun cours intrajournalier effectivement enregistré à 23 h 55. La paire et la source du premier segment peuvent donc différer de celles du second. Le fichier SOL sous `data-bench` est une autre série, en USDT et avec volume.

## Avant de lancer une autre étude

1. Choisir la série selon la paire, la place de cotation et la période souhaitées. Documenter le fichier, le fournisseur, la devise de cotation, les bornes retenues et les éventuelles jonctions. Conserver le CSV brut ou son empreinte avec le résultat.
2. Contrôler que chaque timestamp correspond à minuit UTC, que les dates sont uniques et triées et qu'aucun jour ne manque sur la plage de comparaison. Conserver autour de la date de départ l'historique antérieur nécessaire pour amorcer la Trend et le Rainbow. Pour comparer deux candidats, leur donner la même série et les mêmes jours.
3. Fixer la dernière bougie explicitement. Les premiers benchmarks Trend et Rainbow s'arrêtent au **2026-09-23**. Les trois fichiers Git contiennent des bougies après cette date. Le segment ajouté au rejeu du wallet investi sert à une validation chronologique séparée.
4. Utiliser les `d1_<ACTIF>.csv` comme prix d'entrée. Les `target/trend-timing/<ACTIF>.csv` et les `replay_*.csv` sont des résultats de calcul. Les pivots Coin Metrics et Yahoo Finance sont des repères externes de mesure. [Protocole des repères externes](etude-timing-trend-externe.md)

Les lecteurs Java existants acceptent le format de rejeu à cinq colonnes depuis la racine du dépôt. [Fixtures de simulation](../../src/test/java/fr/ses10doigts/tradeIO5/service/expert/simulation/SimulationFixtures.java) · [Export de signaux Trend](../../src/test/java/fr/ses10doigts/tradeIO5/service/dca/atr/TrendTimingExportTest.java)
