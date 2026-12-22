---
statut: journal
sujet: Calibration par actif de la Trend avec Rainbow sur six actifs
modifié_le: 2026-12-22
---
# Quels réglages Trend retenir pour six actifs ?

Le classement fait ressortir une asymétrie différente sur BTC, SOL et XRP. Le gagnant de la grille est une hypothèse de réglage. Le tableau distingue le réglage choisi par le classement et la décision après le contrôle chronologique et les périodes antérieures.

| Actif | Gagnant du classement | Décision proposée |
|---|---|---|
| BTC | SMA 75, ATR(5) **1,25 Bear / 1,75 Bull**, mèche basse, **1 Bull / 1 Bear** | Meilleur candidat à comparer à BTC SMA 75, 1,25/1,25 et 2 Bull / 1 Bear. Les deux ont la même sortie sur la baisse de fin 2026. La nouvelle asymétrie améliore la stabilité sur les trois blocs de sélection et sur 2024. |
| ETH | SMA 50, ATR(5) **3,4 / 3,4**, mèche basse et **2 Bull / 1 Bear** | Garder **SMA 100, 1,25 Bear / 1,75 Bull, 1 / 1**, le candidat des études précédentes. Le gagnant dépend surtout du premier bloc de 2025 et dégrade nettement 2021–2023. |
| PAXG | SMA 100, ATR(5) **2,50 / 2,50**, clôture des deux côtés et **1 / 1** | Candidat de stabilité si l'on souhaite moins de changements de jeu. L'amélioration du portefeuille est minime dans la sélection et indiscernable dans le dernier bloc. |
| SOL | SMA 50, ATR(5) **1,25 Bear / 1,75 Bull**, mèche basse et **1 / 1** | Conserver pour l'instant le natif **SMA 50, 3,4 / 3,4, clôtures, 1 / 1**, régressions 20/40/80 et confirmation de régression de 8 jours. L'asymétrie est une candidate à garder en simulation. |
| XRP | SMA 75, ATR(5) **1,25 Bear / 2,25 Bull**, mèche basse et **1 / 1** | Conserver le Mix natif **SMA 100, 1,25 / 1,25, 1 / 1**. Le résultat en dehors de la sélection ne justifie pas le changement. |
| TAO | **Natif** · SMA 50, ATR(3) **1 / 1**, mèche basse, confirmation finale **1 / 1** | Conserver le natif. Aucun autre réglage de la grille ne passe les marges retenues. L'historique natif en USDC est court. |

La confirmation dans le tableau s'applique à la sortie du Mix. Tous les candidats de la grille gardent une bascule Bear immédiate. Les variantes à mèche basse utilisent une clôture pour franchir la bande haute. PAXG, XRP et TAO n'activent ni liquidation ni rachat au changement de régime dans leurs presets actuels. Pour eux, la qualité d'un régime se mesure sur les ordres Rainbow ordinaires et les dates de bascule.

## Les trois blocs de sélection

Gains et drawdowns moyens des trois rejeux isolés. Le cash et les quantités sont réinitialisés à chaque départ. Les gains sont des moyennes de variations de valeur, sans annualisation. La colonne coût est la somme des seuls faux départs évaluables à J+60. Les cases vides correspondent aux presets sans liquidation de switch.

| Actif et place | Gain natif → gagnant | Drawdown natif → gagnant | Régimes courts natif → gagnant | Coût des faux départs natif → gagnant |
|---|---:|---:|---:|---:|
| BTC One Trading | 3,80 → 4,82 % | 3,75 → 3,12 % | 4 → 1 | 25,43 → 0,00 USDC |
| ETH One Trading | 6,99 → 10,83 % | 10,03 → 6,50 % | 0 → 0 | 0,00 → 0,00 USDC |
| PAXG Kraken | 2,59 → 2,60 % | 2,93 → 2,93 % | 3 → 0 | — |
| SOL Bitvavo | 2,68 → 6,35 % | 5,47 → 3,83 % | 0 → 4 | 42,88 → 0,00 USDC |
| XRP Bitvavo | −1,68 → −1,39 % | 15,42 → 14,97 % | 6 → 1 | — |
| TAO OKX | 1,65 → 1,65 % | 12,71 → 12,71 % | 4 → 4 | — |

Un coût de zéro peut provenir de l'absence de rebond rapide ou d'une vente non défavorable parmi les observations complètes. SOL illustre la distinction entre stabilité et coût. Son candidat crée quatre régimes courts dans la sélection, mais aucun de ses faux départs n'est défavorable à J+60 dans ces blocs. Pour ETH, il n'y a pas d'écart à J+60 entre les gagnants sur les faux départs de la sélection. Son score vient surtout du repli de février à juin 2025, où son gain passe de −3,71 % à +7,85 % et son drawdown de 18,92 % à 8,31 %.

## Contrôle après sélection, du 24 septembre au 20 décembre 2026

| Actif et place | Gain natif → gagnant | Drawdown natif → gagnant | Bascules ou ventes sur le repli observé |
|---|---:|---:|---|
| BTC One Trading | −2,82 → −2,08 % | 3,88 → 3,12 % | Vente à J+35 → J+26. Le candidat précédent à deux clôtures obtient le même résultat. |
| ETH One Trading | −2,68 → −2,68 % | 5,29 → 5,29 % | Vente à J+18 dans les trois configurations. |
| PAXG Kraken | −4,67 → −4,67 % | 5,52 → 5,52 % | Bear dès le sommet de référence dans les deux cas. |
| SOL Bitvavo | +0,98 → +0,09 % | 1,12 → 2,34 % | Jeu Bear à J+37 → J+18. Les ordres ordinaires ont déjà vendu la quantité négociable avant le switch. |
| XRP Bitvavo | −16,33 → −16,33 % | 18,75 → 18,75 % | Jeu Bear à J+22 dans les deux cas. |
| TAO OKX | −13,60 → −13,60 % | 20,61 → 20,61 % | Jeu Bear à J+26 avec le natif, qui est le réglage retenu. |

Le délai de cette table est mesuré depuis le plus haut clôturé de la fenêtre jusqu'au creux observé ensuite, y compris si le rebond de confirmation du creux manque. Le jeu Bear peut précéder une vente ou ne provoquer aucune vente lorsque l'option est désactivée. Le fichier des mouvements confirmés utilise un critère plus strict et reste disponible à part. Il ne contient que des mouvements confirmés à l'intérieur de cette fenêtre courte.

Sur le wallet partagé, la sélection BTC + ETH et le couple précédent aboutissent tous deux à −2,20 % de gain et 4,04 % de drawdown sur One Trading, contre −2,66 % et 4,51 % pour le Mix. Sur Revolut X, ils aboutissent à −2,23 % et 4,09 % contre −2,63 % et 4,48 %. La vente BTC intervient neuf jours plus tôt sur les deux places. La baisse BTC restant jusqu'au creux passe de 72 % à 78 % sur la série utilisée. La nouvelle fenêtre ne contient pas de retour Bull rapide après ces deux ventes, et les ventes BTC n'y atteignent pas J+60.

## Pourquoi je n'appliquerais pas mécaniquement le classement

- **BTC**. Sur 2024, la nouvelle asymétrie donne +9,56 % avec 5,17 % de drawdown, contre +7,89 % et 6,48 % pour le Mix. Sur 2021–2023, elle donne +38,85 % et 12,88 %, contre +36,51 % et 15,14 % pour le Mix. Le candidat à deux clôtures donne encore un meilleur résultat sur ce bloc ancien (+40,37 %, 12,02 %). La nouvelle asymétrie est une amélioration candidate à comparer, avec un coût des faux départs légèrement supérieur au témoin à deux clôtures sur 2024.
- **ETH**. Le gagnant 3,4 ATR tombe à +33,36 % et 13,19 % de drawdown sur 2021–2023, contre +45,94 % et 11,04 % avec l'asymétrique 100. Sur 2024, le gagnant donne +10,89 % et 7,69 % contre +13,09 % et 7,40 % avec l'asymétrique 100. Le dernier bloc est à égalité. Je n'échange pas l'asymétrique 100 contre le meilleur réglage du seul bloc 2025.
- **PAXG**. Le candidat à 2,50 ATR élimine les trois régimes courts de la sélection sans différence matérielle de gain. Sur 2024, le drawdown baisse de 2,23 % à 1,78 % face au Mix alors que le gain baisse de 5,82 % à 4,85 %. Sur 2021–2023, il améliore ces deux mesures. C'est un réglage de stabilité et non une amélioration économique uniforme.
- **SOL**. Le candidat plus rapide s'améliore pendant la sélection. Il perd son avantage dans le dernier bloc même avec une entrée en Bear avancée de 19 jours. Le bag tradable a déjà été vidé avant la bascule. Le gain et la variation du drawdown reflètent alors les ordres ordinaires. La conclusion ne se réduit pas à la date du signal.
- **XRP**. Le drawdown baisse sur 2024, mais le gain du réglage asymétrique sur 2021–2023 est de +85,09 % contre +97,25 % pour le natif et ses régimes courts passent de 7 à 10. Les sources de cette période incluent le préfixe Binance USDT. Le dernier bloc Bitvavo USDC ne départage pas les deux.
- **TAO**. On dispose de 174 journées natives OKX USDC, dont 88 après la sélection. Le Mix générique est un témoin, mais son pire écart de drawdown dans les blocs de sélection dépasse la marge d'un point. Je garde le preset natif sans extrapoler des conclusions à d'autres actifs.

## Cadre et règle de sélection

Chaque comparaison isolée démarre avec 1 000 USDC de valeur, dont 30 % déjà investis au cours clôturé de la veille. Le Rainbow reçoit les presets Bull et Bear associés à l'actif, avec les quantités, minimums et frais du rejeu. Le portefeuille BTC + ETH est vérifié séparément après la sélection, avec 2 000 USDC, dont 20 % en BTC, 10 % en ETH et 70 % de cash partagé. Pour isoler la qualité du régime, le premier benchmark garde le rachat Rainbow de référence. Sur ETH, le candidat asymétrique de l'étude précédente est donc évalué avec le rachat fixe de 20 % dans cette comparaison.

Les entrées sont les bougies D1, la clôture faisant office de décision de 23 h 55 selon la convention des études précédentes. BTC, ETH, PAXG et SOL reprennent le rejeu avec wallet investi. Les séries XRP et TAO complètent le préfixe Binance USDT par les bougies USDC du fournisseur du lien, Bitvavo à partir du 22 décembre 2024 pour XRP et OKX à partir du 30 juin 2026 pour TAO. L'historique de préfixe est un proxy de prix, annoncé séparément dans les données. Le test après sélection est en USDC pour ces deux actifs. BTC et ETH utilisent les mêmes bougies pour les deux modèles d'exécution One Trading et Revolut X. [Données D1](donnees-d1-recherche.md) · [Rejeu précédent](etude-rainbow-candidat-fige-wallet-investi.md)

La grille teste 112 jeux par actif. Les périodes SMA sont 50, 75, 100 et 125. Les bandes ATR(5) vers Bear / Bull sont 0,75/0,75, 1,25/1,25, 1,75/1,75, 2,50/2,50, 3,40/3,40, 1,25/1,75 et 1,25/2,25. Chaque jeu utilise soit la clôture des deux côtés, soit la mèche sous la bande basse et la clôture au-dessus de la bande haute. Le passage Bull prend une ou deux clôtures, le Bear une seule. Les régressions 14/30/60, leur confirmation de dix jours et les règles de composition du Mix sont communes. Les références natives de SOL et TAO et le réglage précédemment étudié sur PAXG sont aussi comparés.

Les trois blocs de sélection couvrent février à juin 2025, juillet à décembre 2025 et janvier au 23 septembre 2026. Le classement impose un gain moyen d'au moins le gain de la configuration native moins un point et un drawdown au plus un point au-dessus du natif dans chaque bloc. Pour BTC, ETH et SOL, le nombre de ventes avec retour Bull sous 30 jours peut dépasser le natif d'au plus une vente sur l'ensemble des blocs. Les replays des finalistes mesurent le coût d'omission à 30, 60 et 90 jours, dès que l'horizon est observable.

Pour les actifs avec liquidation, le classement des finalistes pondère le drawdown (30 %), le gain (25 %), le coût des faux départs à J+60 (20 %), le retard Bear (20 %) et le retard Bull (5 %). Un faux départ est une vente défavorable à J+60 suivie d'un retour Bull sous 30 jours. Pour les actifs dont le preset désactive les liquidations, le classement pondère le gain (40 %), le drawdown (35 %), les régimes courts (10 %), le retard Bear (10 %) et le retard Bull (5 %). Les pondérations s'appliquent aux rangs dans la liste admissible, pour rapprocher des mesures aux unités différentes. Elles traduisent la priorité au risque exprimée par l'utilisateur.

Pour mesurer le délai, les repères sont des sommets et creux de prix confirmés rétrospectivement dans chaque bloc, avec un seuil fixe par actif. On mesure la part de mouvement passée avant le premier régime durable de sept jours, puis la première vente réellement exécutée lorsque le preset le permet. Les repères ne sont pas utilisés par le signal. Une jambe inachevée est absente, ce qui réduit le nombre de mesures dans la fenêtre courte. Le rejeu par omission enlève uniquement la vente évaluée, à partir de la même trajectoire. Les écarts ne sont pas additifs.

La sélection est figée avant le dernier bloc, du 24 septembre au 20 décembre 2026. Ce bloc n'entre pas dans le classement de cette calibration. Il a déjà été observé pour les candidats BTC, ETH, PAXG et SOL lors de l'étude antérieure. Il fournit un test chronologique du réglage sélectionné et de son transfert, avec une portée limitée pour établir un avantage inédit sur ces quatre actifs.

## Reproduction et livrables

Le banc fabrique des sources Java de test à partir de la version des moteurs déjà utilisée par les études, au commit `0504eb08`. Il conserve les jeux Rainbow saisis et l'exécution simulée du dépôt. La grille de Trend et la confirmation finale sont injectées dans le moteur de rejeu. Les presets sont des snapshots en lecture seule. La route PAXG passe par BTC avec les coûts modélisés historiques. XRP utilise Bitvavo, SOL Bitvavo et TAO OKX. Pour TAO, le minimum en quantité de l'instrument est disponible, tandis que le minimum en montant de la fiche locale est absent. Le calcul conserve ce champ absent. Les tailles, prix et frais modélisés ne reproduisent pas les fills individuels.

Conserver les archives de données existantes et restaurer le groupe de cette calibration sous `target/`. Pour recommencer avec un dossier neuf, reprendre seulement `native-XRP.csv`, `native-TAO.csv` et `presets.csv` dans ce dossier. Le préfixe D1 des quatre autres actifs est assemblé sous `target/rainbow-funded-daily` et les historiques XRP et TAO intégrés au dépôt sont dans `tools/rainbow-replay/data-bench`. Le script utilise `prepare`, puis la classe `RainbowPerAssetCalibrationTest` via `test-class:tradeio-5`. Exécuter ensuite `shortlist` et rejouer la classe. Exécuter `freeze` et rejouer la classe avant d'appeler `finish`. Le contrôle rétrospectif additionnel se lance avec `stress`, la classe de test, puis `finish-stress`. La commande `clean` retire les générateurs Java temporaires. [Script Python](../../tools/research/rainbow_per_asset_calibration.py) · [Test Java](../../tools/research/PerAssetCalibrationTest.java.in) · [Catalogue des artefacts](../../tools/research/artifacts/README.md)

Le benchmark contient 2 055 scénarios de grille, 159 rejeux détaillés de finalistes, 34 scénarios après sélection et 30 contrôles rétrospectifs. Les quatre passages Java ciblés et les 53 tests Python de recherche ont réussi. Les recommandations sont des décisions de calibration pour ce banc et ses presets, avec frais modélisés et une courte fenêtre chronologique après sélection.
