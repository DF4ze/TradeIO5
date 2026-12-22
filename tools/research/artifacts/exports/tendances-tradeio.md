# Détecter la tendance dans TradeIO

Étude exploratoire du 21 décembre 2026 · TradeIO-5, révision `863a1f77` · Bougies journalières UTC

**Je garderais Trend Mix comme référence et j’ajouterais Donchian 20 et Supertrend au simulateur.** Les deux apportent une lecture différente de la régression et de la moyenne mobile existantes. L’intérêt est particulièrement visible sur ETH. Sur BTC et PAXG, je commencerais par isoler les réglages actuels.

## 1. Quelle tendance mesurer ?

Un actif peut baisser depuis trois semaines tout en progressant sur six mois. Pour Rainbow, j’ai retenu deux horizons de lecture des bougies D1, les mouvements de plusieurs semaines et les grands cycles. Trois informations peuvent être affichées séparément.

- **Direction** — le prix monte, descend ou reste sans direction claire. L’horizon doit rester visible.
- **Qualité du mouvement** — à déplacement égal, dix hausses régulières et une alternance de fortes hausses et baisses racontent deux histoires différentes.
- **Rupture** — le marché vient de franchir un niveau important. Cet événement peut précéder un changement de régime durable ou n’être qu’une excursion.

Un état indécis peut être utile à l’écran même si Rainbow conserve le jeu de paramètres précédent. Le régime décrit le passé récent. Sa valeur pour les décisions futures demande une évaluation distincte.

## 2. Pratiques courantes et alternatives

Ce classement distingue les familles de méthodes documentées. Il ne mesure pas leur part de marché.

| Méthode | Lecture et limite | Usage dans TradeIO |
|---|---|---|
| [Sommets et creux, Schwab](https://international.schwab.com/story/how-to-read-stock-charts-and-trading-patterns) | Sommets **et** creux ascendants indiquent une hausse. Inverser les deux pour une baisse. S’ils divergent, la structure est incertaine. Un pivot exige confirmation. | Réutiliser `SwingStructureCalculator`. Dater le signal à la confirmation du pivot. |
| [Moyennes mobiles, StockCharts](https://chartschool.stockcharts.com/table-of-contents/trading-strategies-and-models/trading-strategies/moving-average-trading-strategies/how-to-trade-price-to-moving-average-crossovers) et [MACD](https://chartschool.stockcharts.com/table-of-contents/technical-indicators-and-overlays/technical-indicators/macd-moving-average-convergence-divergence-oscillator) | Prix au-dessus d’une moyenne, ou moyenne rapide au-dessus de la lente. Le MACD au-dessus de zéro revient à EMA 12 > EMA 26 avec le réglage usuel. Retard et croisements répétés en marché latéral. | SMA, EMA et MACD existent. Éviter de compter deux fois le même croisement. |
| [Régression linéaire, Fidelity](https://www.fidelity.com/products/atp/content/wsFuncRef_US.pdf#page=241) | Le signe de la pente donne le sens et le R² mesure l’ajustement à une droite. Un R² élevé peut accompagner une hausse minime. | Cœur de la Trend de TradeIO. La pente est divisée par le prix moyen de la fenêtre. |
| [ADX et DMI, StockCharts](https://chartschool.stockcharts.com/table-of-contents/technical-indicators-and-overlays/technical-indicators/average-directional-index-adx) | ADX mesure la force. +DI et −DI donnent le sens dominant. Les repères 20 et 25 sont indicatifs. Une forte baisse peut avoir un ADX élevé. | `AdxIndicator` expose déjà les trois. D’abord afficher la force, puis vérifier sa valeur ajoutée sur le R². |
| [Canal de Donchian, StockCharts](https://chartschool.stockcharts.com/table-of-contents/technical-indicators-and-overlays/technical-overlays/price-channels) | Une clôture au-dessus du plus haut des N bougies précédentes fait passer en hausse. Sous le plus bas, en baisse. Entre les bornes, conserver l’état. Des cassures peuvent échouer. | Candidat simple. Exclure la bougie courante des deux bornes. Tester 20 et 55 jours. |
| [Supertrend, TradingView](https://www.tradingview.com/support/solutions/43000634738-supertrend/) | Bandes suiveuses autour du milieu haut-bas, espacées selon l’ATR, une mesure de l’amplitude des prix. Le franchissement de la bande active en clôture inverse le sens. | Candidat rapide. Réutiliser l’ATR de Wilder du moteur. La bande suit le mouvement différemment du canal SMA ± ATR actuel. |
| [Momentum temporel, Moskowitz, Ooi et Pedersen](https://www.aqr.com/insights/research/journal-article/time-series-momentum) | Le signe du rendement passé de l’actif donne le sens sur l’horizon choisi. Deux points suffisent, mais tout le chemin entre les deux disparaît. | Référence simple en D1. L’étude porte sur 58 contrats à terme et de gré à gré, avec des horizons plus longs que le swing crypto. |
| [Efficacité de Kaufman et KAMA, StockCharts](https://chartschool.stockcharts.com/table-of-contents/technical-indicators-and-overlays/technical-overlays/kaufmans-adaptive-moving-average-kama) | ER = déplacement absolu net / somme des déplacements absolus. De 100 à 110 avec 40 de chemin, ER vaut 0,25. Une baisse régulière donne aussi un ER élevé. KAMA adapte le lissage selon ce ratio. | Afficher ER comme qualité du trajet. L’essai ci-dessous utilise ER seul, sans KAMA. |
| [Pente de Theil–Sen, SciPy](https://docs.scipy.org/doc/scipy/reference/generated/scipy.stats.mstats.theilslopes.html) | Médiane des pentes entre toutes les paires de points, plus robuste aux prix isolés extrêmes. Une vraie rupture peut aussi être amortie. | Tester sur les mêmes fenêtres que la régression actuelle si quelques clôtures anormales expliquent des bascules. Remplacer la pente seule ne rend pas le R² robuste. |
| [CUSUM, NIST](https://itl.nist.gov/div898/handbook/pmc/section3/pmc323.htm) et [détection de ruptures en ligne, Wood et al.](https://arxiv.org/abs/2105.13727) | CUSUM accumule les écarts à une référence pour détecter un décalage persistant. Une rupture statistique ne garantit aucune nouvelle direction durable. | Piste de recherche pour alerter sur une modification de dérive des rendements normalisés par la volatilité passée. Mesurer les fausses alertes. L’article étudie une autre méthode de rupture. |

### Ce que montrent les publications sur le Bitcoin

[Gerritsen et al.](https://ideas.repec.org/a/eee/finlet/v34y2020ics1544612319303770.html) trouvent des résultats favorables aux cassures de canal sur les cours journaliers de juillet 2010 à janvier 2019, surtout en tendance forte. [Hudson et Urquhart](https://doi.org/10.1007/s10479-019-03357-1) examinent près de 15 000 règles et ne retrouvent pas de pouvoir prédictif hors échantillon pour le Bitcoin. Les protocoles diffèrent. Aucune des deux études ne valide les paramètres de Rainbow.

## 3. Ce que fait déjà le projet

- [TrendAnalyzer](D:/Documents/Spring/TradeIO-5/src/main/java/fr/ses10doigts/tradeIO5/service/tree/trend/TrendAnalyzer.java) utilise 7, 14 et 30 bougies avec hystérésis, donc des seuils distincts pour entrer et sortir. Sa confiance dépend de la durée du régime. Ce nombre ne représente pas une probabilité de réussite.
- [TrendMixCalculator](D:/Documents/Spring/TradeIO-5/src/main/java/fr/ses10doigts/tradeIO5/service/tree/trend/TrendMixCalculator.java) combine par défaut des régressions 14/30/60, un score tenant compte du R², des seuils 0,30 et 0,10, une confirmation réglée à 10 jours et des bandes SMA 100 ± 1,25 × ATR 5. La branche SMA réagit au plus bas en baisse et à la clôture en hausse. Elle peut faire basculer le Mix avant la confirmation de la régression.
- Le compteur de confirmation progresse tant que l’état brut diffère de l’état appliqué. Si la régression passe de UP à RANGE puis DOWN, les jours RANGE peuvent compter pour la confirmation de DOWN. Auditer ce comportement avant de comparer une variante exigeant dix jours consécutifs du même nouvel état.
- [RainbowTrendLiveService](D:/Documents/Spring/TradeIO-5/src/main/java/fr/ses10doigts/tradeIO5/service/dca/atr/bench/RainbowTrendLiveService.java) utilise Trend Mix. Le choix du jeu de réglages et [les options de vente ou rachat au changement de régime](D:/Documents/Spring/TradeIO-5/docs/architecture/08e-rainbow-switch.md) sont distincts.
- [Une étude antérieure de TradeIO, §7](D:/Documents/Spring/TradeIO-5/docs/etudes/etude-bench-auto-trend-mix-nouvel-actif.md) a déjà testé environ 14 400 variantes du Mix sur BTC et ETH sans gain robuste hors échantillon. [Les essais précédents sur BTC, §10](D:/Documents/Spring/TradeIO-5/docs/archive/etudes/spec-composition-trend-unifie.md) montraient aussi que le classement varie selon l’échelle. Leurs seuils et périodes diffèrent de ceux retenus ici.

## 4. Comparaison sur les historiques du dépôt

Du **1er janvier 2021 au 23 septembre 2026** inclus, mêmes jours pour les trois actifs. Les historiques antérieurs servent à initialiser les états. J’ai exclu la dernière bougie commune par précaution. Les séries proviennent de `tools/rainbow-replay/data/d1_{BTC,ETH,PAXG}.csv`. Elles ne reproduisent pas nécessairement les cotations de chaque plateforme liée au portefeuille.

**Score d’accord K7** entre −1 et +1. Pour chaque sens, le calcul prend la fraction des jours en accord avec le mouvement de référence et soustrait la fraction à contresens. La moyenne donne autant de poids aux hausses qu’aux baisses. Zéro correspond à un bilan équilibré. Cet indicateur décrit le mouvement observé et ne mesure ni rendement ni probabilité de prévoir le lendemain.

Les pivots de référence sont déterminés après coup par [ZigZag](D:/Documents/Spring/TradeIO-5/src/test/java/fr/ses10doigts/tradeIO5/service/dca/atr/ZigZag.java). Ils restent exclus des signaux. Les seuils swing et majeur sont 4,5 et 8 fois l’ATR 14 médian en proportion du cours, calculé sur l’historique disponible par actif. Ils valent environ 19,7 et 35,1 % pour BTC, 26,7 et 47,4 % pour ETH, 6,2 et 11,1 % pour PAXG. Comparer les méthodes **au sein de chaque actif**. Seuls les mouvements complets sont évalués, ce qui exclut ceux à cheval sur une limite de période.

| Méthode | BTC K7 swing | BTC bascules | ETH K7 swing | ETH bascules | PAXG K7 swing | PAXG bascules |
|---|---:|---:|---:|---:|---:|---:|
| Trend Mix par défaut | 0,314 | 30 | 0,081 | 32 | 0,412 | 26 |
| Mix sur clôtures | 0,278 | 30 | 0,032 | 30 | 0,446 | 18 |
| Mix filtré par ER | 0,300 | 28 | 0,085 | 26 | 0,410 | 22 |
| Régression du Mix seule | 0,175 | 24 | 0,037 | 22 | 0,291 | 15 |
| SMA ± ATR du Mix seule | 0,350 | 24 | 0,065 | 28 | 0,408 | 26 |
| EMA 20/50 | 0,306 | 34 | 0,155 | 36 | 0,423 | 32 |
| Supertrend 10 × 3 | 0,359 | 54 | 0,363 | 48 | 0,275 | 53 |
| Donchian 20 | 0,339 | 48 | 0,271 | 40 | 0,307 | 40 |
| Donchian 55 | 0,278 | 20 | −0,011 | 18 | 0,377 | 11 |

Les bascules comptent les passages Bull ↔ Bear sur toute la période. RANGE garde le dernier sens décisif. Un aller-retour court désigne un régime complet de moins de 30 jours entre deux régimes opposés. Il peut correspondre à un vrai mouvement rapide. Les signaux se fondent exclusivement sur les données disponibles à la clôture du jour considéré.

### Résultats à vérifier en priorité

**ETH — arbitrage entre réactivité et stabilité.** Après quatre sommets majeurs, le délai moyen pour être en Bear est de 46 jours avec le Mix, 15 avec Supertrend et 14,25 avec Donchian 20. Sur l’ensemble de la période, le nombre de régimes courts est respectivement 10, 19 et 12. Supertrend suit mieux les swings, mais son K7 majeur est très proche du Mix (0,266 contre 0,267). Donchian 20 atteint 0,303 sur les grands mouvements. Les quatre sommets ne suffisent pas à établir un délai typique futur.

**BTC — isoler la contribution de la régression.** La branche SMA ± ATR seule obtient 0,350 sur les swings et 0,522 sur les grands mouvements, avec 24 bascules contre 30 pour le Mix. Après les quatre sommets majeurs, les deux mettent en moyenne 20 jours pour être en Bear. Supertrend réduit ce délai à 8 jours mais produit 24 régimes courts contre 10 pour le Mix.

**PAXG — commencer par le réglage existant.** Désactiver `wickDown` en maintenant `wickUp=false` réduit les régimes courts de 11 à 5 et les bascules de 26 à 18. Le délai moyen après sommet passe de 21,6 à 22,6 jours. Les deux approches manquent deux des neuf grands mouvements. Ce réglage n’améliore pas l’accord swing de BTC ou d’ETH.

**ER — utile à observer.** Pour cette variante exploratoire, le régime affiché ne suit le Mix que si ER sur 20 jours atteint 0,25, sinon il reste inchangé. Le seuil est une hypothèse. Sur ETH les régimes courts passent de 10 à 4, mais sur BTC le délai moyen après sommet passe de 20 à 24 jours. Un filtre appliqué sans distinction peut retarder une sortie.

### Contrôles de sensibilité

| Comparaison K7 swing, référence puis variante | 2021–2023 | 2024 au 23/09/2026 | Toute la période, signal décalé à J+1 |
|---|---:|---:|---:|
| BTC · Mix → SMA ± ATR | 0,264 → 0,307 | 0,339 → 0,353 | 0,298 → 0,332 |
| ETH · Mix → Supertrend | −0,077 → 0,323 | 0,101 → 0,343 | 0,062 → 0,338 |
| ETH · Mix → Donchian 20 | −0,077 → 0,106 | 0,101 → 0,354 | 0,062 → 0,248 |
| PAXG · Mix → clôtures | 0,296 → 0,337 | 0,315 → 0,331 | 0,400 → 0,433 |

Les écarts vont dans le même sens dans ces deux sous-périodes. Elles partagent les mêmes repères rétrospectifs et ont servi à l’analyse. Elles ne constituent donc pas une validation indépendante. À titre de contre-exemple, sur BTC Donchian 20 devance le Mix sur la première partie puis passe derrière sur la seconde. Un décalage d’un jour teste la sensibilité à un retard, sans simuler les ordres.

## 5. Mise en œuvre proposée

1. **Simulateur uniquement.** Ajouter des calculateurs purs `DonchianTrendCalculator` et `SupertrendCalculator` dans `service/tree/trend`. Exposer le régime, les seuils haut et bas et la date de bascule. Réutiliser `TrendMixCalculator.Result.sma()` comme témoin et le paramètre existant `wickDown`. Garder le Mix par défaut.
2. **Affichage Expert.** Superposer les dates de bascule et la cause du changement sur le graphique. Distinguer « Mix Bull, cassure baissière Donchian » d’un changement confirmé du jeu Rainbow. Une alerte ne déclenche aucun ordre.
3. **Tests.** Vérifier les cours constants, seuils touchés exactement, mèches isolées, retournement en V, historique insuffisant et stabilité des signaux quand de nouvelles bougies arrivent. Comparer Supertrend à une série de référence TradingView avant intégration.
4. **Validation économique.** Rejouer les jeux Bull/Bear figés à budget identique, avec les options de vente au changement de régime d’abord désactivées puis évaluées séparément. Comparer perte maximale depuis un sommet de portefeuille, frais, glissement, exposition et résultat net. Tester chronologiquement sans réajuster sur la période finale. Le [run réel de 23 h 55 UTC](D:/Documents/Spring/TradeIO-5/docs/architecture/08-rainbow-live.md) utilise une bougie encore ouverte. Comparer les valeurs provisoires à la clôture avant toute utilisation réelle.

## 6. Reproduction

Le [programme Java](TrendStudy.java) s’appuie sur les classes du projet et le [calculateur de KPI](D:/Documents/Spring/TradeIO-5/src/test/java/fr/ses10doigts/tradeIO5/service/dca/atr/TrendMixKpi.java). Il vérifie la continuité D1 et la stabilité de chaque série à trois dates de troncature de l’historique. Aucun accès au réseau, à la base, aux portefeuilles ou aux ordres. [Résultats détaillés](comparaison.csv) pour les neuf méthodes, trois actifs et trois périodes.

Depuis la racine du dépôt sous PowerShell, avec les classes du projet et des tests compilées, indiquer dans `$dir` le dossier contenant le programme.

```powershell
javac -encoding UTF-8 -proc:none -cp 'target/classes;target/test-classes' -d "$dir/classes" "$dir/TrendStudy.java"
java -cp "$dir/classes;target/classes;target/test-classes" fr.ses10doigts.tradeIO5.service.dca.atr.TrendStudy | Set-Content -Encoding utf8 "$dir/comparaison.csv"
```

Dans le CSV, `topLag` et `bottomLag` mesurent le délai moyen en jours depuis les pivots majeurs jusqu’au premier jour dans le bon sens. Il vaut zéro si le régime est déjà correct et la durée entière du mouvement si celui-ci est manqué. `missed` compte ces mouvements manqués. `NaN` signale une moyenne non disponible. `majorK7` applique la formule K7 aux pivots majeurs. Les colonnes `swingPct` et `majorPct` donnent les pourcentages de retournement du ZigZag. Aucun résultat de performance du portefeuille n’a été calculé.
