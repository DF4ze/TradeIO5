# TradeIO-5 — Trois indicateurs pour le benchmark de tendance

Implémente dans mon dépôt TradeIO-5 les trois calculateurs Java décrits ci-dessous et leurs tests unitaires. Je veux ensuite confier à Codex le raccordement au benchmark, la mesure de la force des signaux et l’étude des risques de retournement et de flip-flop. Réponds en français.

## Objectif et périmètre

Le Trend Mix existant associe régression multi-fenêtres et bandes SMA/ATR. Je veux savoir si, lors d’un désaccord, une mesure de la force du mouvement permettrait d’écarter des bascules transitoires sans retarder les vrais retournements. Pour cela j’ai besoin de séries chronologiques de valeurs brutes, avec le même index que les bougies.

Lis `CLAUDE.md`, `docs/README.md`, `docs/CODING_RULES.md`, `docs/architecture/09-trend.md` et les sources utiles, notamment `LinearRegressionCalculator`, `TrendRegime`, `TrendMixCalculator`, `MarketData` et `RainbowAtrDataset#atr`. Respecte les conventions du dépôt et le travail en cours. Vérifie qu’aucun équivalent n’a été ajouté depuis la rédaction de ce prompt.

Pour ce lot, réalise seulement la couche de calcul pur, les tests ciblés et une brève documentation du contrat dans la documentation d’architecture pertinente. N’enregistre rien dans Spring ou IndicatorType. Laisse les adaptateurs Indicator, la composition de Trend, les scores de confiance, les seuils de décision, le benchmark, les presets, le Pine, l’interface et le live pour la suite. Aucun changement de DB, d’ordres ou de déploiement. Ne lance aucune optimisation. Ne commite et ne pousse rien.

## Contrat commun pour le raccordement

Java 21. Package `fr.ses10doigts.tradeIO5.service.tree.trend`. Une classe publique finale par calculateur, sans état partagé, avec son propre `public record Snapshot(...)` imbriqué et une méthode publique statique `computeTimeline`. Utilise le `TrendRegime` existant. Les signatures ci-dessous sont le contrat de raccordement. Si une contrainte du dépôt l’empêche, détaille l’écart dans ton retour.

- Entrée chronologique du plus ancien au plus récent. Calcul sur les seules bougies disponibles jusqu’à l’indice courant inclus. Aucun tri, aucune mutation des entrées, aucune consultation de données futures, aucune dépendance réseau, DB ou Spring.
- Retour de même taille et de même ordre que l’entrée. Mettre `null` avant la première valeur calculable. Historique vide ou court accepté. `RANGE` signifie que le calcul est disponible mais la direction indéterminée.
- Rejeter par `IllegalArgumentException` les arguments nuls, périodes non positives, paramètres non finis, bougies ou champs nécessaires manquants et séries ATR mal alignées. Vérifier les valeurs numériques nécessaires. Sur une fenêtre plate, définir les comportements ci-dessous sans division par zéro.
- Un seul passage chronologique si possible. Ne pas recalculer tous les préfixes à chaque date. Pas de nouvelle bibliothèque. Les paramètres du benchmark restent fournis par l’appelant.
- Aucun score probabiliste, seuil de confiance ou vote entre indicateurs. Les prix et distances restent en unités de prix. Je normaliserai les distances en ATR dans le benchmark.

## 1. DonchianCalculator

```java
public record Snapshot(double upper, double lower, double middle,
                       TrendRegime breakout, TrendRegime regime) {}
public static List<Snapshot> computeTimeline(List<MarketData> candles, int period)
```

- Pour la bougie i, calculer upper = maximum des high et lower = minimum des low sur [i − period, i − 1]. Exclure impérativement la bougie i des bornes. middle = (upper + lower) / 2. Premier résultat à l’indice period.
- Si close[i] > upper, breakout = UP. Si close[i] < lower, breakout = DOWN. Sinon breakout = RANGE, égalités incluses. Une mèche seule ne déclenche aucune cassure.
- regime mémorise la dernière direction décisive. Il reste RANGE tant qu’aucune cassure n’a eu lieu. Deux clôtures successives dépassant chacune leur canal peuvent produire deux breakout = UP successifs. Le changement de régime sera déduit par l’appelant.
- Périodes prévues pour les essais ultérieurs 20 et 55. Référence [Price Channels](https://chartschool.stockcharts.com/table-of-contents/technical-indicators-and-overlays/technical-overlays/price-channels).

## 2. SupertrendCalculator

```java
public record Snapshot(double upperBand, double lowerBand, double activeBand,
                       TrendRegime regime) {}
public static List<Snapshot> computeTimeline(List<MarketData> candles,
                                             double[] atr, double multiplier)
```

Le benchmark fournira `RainbowAtrDataset.atr(period)` comme pour Trend Mix. N’introduis pas de deuxième calcul d’ATR dans cette classe. Valeurs initiales NaN autorisées tant que l’ATR est indisponible. Rejeter un NaN après amorçage, un ATR négatif ou infini, ou un multiplicateur non fini ou ≤ 0. Un ATR nul est valide.

- Milieu = (high + low) / 2. Bandes brutes = milieu ± multiplier × atr[i].
- Au premier ATR disponible, initialiser les bandes finales avec les bandes brutes, regime = DOWN et activeBand = upperBand. Documenter qu’il s’agit d’une convention d’amorçage.
- Ensuite upperBand prend la borne haute brute si elle est inférieure à la borne haute finale précédente ou si la clôture précédente dépasse cette dernière. Sinon conserver la borne haute finale précédente.
- lowerBand prend la borne basse brute si elle est supérieure à la borne basse finale précédente ou si la clôture précédente est inférieure à cette dernière. Sinon conserver la borne basse finale précédente.
- Depuis DOWN, passer à UP si la clôture courante dépasse strictement la borne haute finale courante. Depuis UP, passer à DOWN si elle passe strictement sous la borne basse finale courante. Sinon conserver le régime. Utiliser le régime précédent pour choisir la branche, y compris si les deux bandes sont égales.
- activeBand = lowerBand en UP, upperBand en DOWN. Exposer les deux bandes finales et la bande active. Réglage initial du futur benchmark ATR 10, multiplicateur 3. Référence [Supertrend de TradingView](https://www.tradingview.com/support/solutions/43000634738-supertrend/).

## 3. KaufmanEfficiencyRatioCalculator

```java
public record Snapshot(double efficiencyRatio, double signedEfficiencyRatio,
                       double netChange, double pathLength) {}
public static List<Snapshot> computeTimeline(List<MarketData> candles, int period)
```

- Premier résultat à l’indice period. Il faut period + 1 clôtures pour mesurer period déplacements.
- netChange = close[i] − close[i − period]. pathLength = somme des valeurs absolues des variations de clôture à clôture sur ces period déplacements.
- efficiencyRatio = abs(netChange) / pathLength, dans [0,1]. signedEfficiencyRatio = netChange / pathLength, dans [−1,1]. Si pathLength est nul, renvoyer zéro pour les deux ratios. Prévenir les dérives numériques des sommes glissantes, en particulier lors du retour à une fenêtre entièrement plate.
- Le ratio signé est une extension demandée pour l’analyse. L’ER classique est non signé. Aucune moyenne KAMA à coder. Périodes envisagées 10 et 20. Référence [Efficiency Ratio de Kaufman](https://chartschool.stockcharts.com/table-of-contents/technical-indicators-and-overlays/technical-overlays/kaufmans-adaptive-moving-average-kama).

## Critères d’acceptation

Écris les trois classes de tests JUnit dans le package miroir. Prévois des valeurs attendues calculées indépendamment de l’implémentation.

1. Pour chaque classe, valider le nombre d’éléments, le premier indice disponible, les historiques insuffisants, les erreurs de paramètres et les séries plates. Vérifier l’invariance des résultats passés quand on ajoute des bougies futures très différentes. Tronquer aussi le tableau ATR dans le test correspondant.
2. Donchian, période 2, deux premières bougies de hauts 10 et 12, bas 8 et 9. À la troisième bougie, un haut de 15 et une clôture à 13 doivent donner upper = 12, lower = 8, middle = 10, breakout = UP. Tester aussi la mèche sans cassure, l’égalité, la conservation de l’état et le passage DOWN.
3. Supertrend, tester l’amorçage et les deux inversions. Exemple manuel avec ATR fourni constant 1, multiplicateur 1, milieux 10, 12, 12, 10 et clôtures égales aux milieux. Les régimes attendus sont DOWN, UP, UP, DOWN et les bandes actives 11, 11, 11, 11. Ajouter un autre cas avec bandes mobiles pour vérifier les règles de maintien et de réinitialisation ainsi qu’une clôture égale à la bande. Tester aussi l’ATR nul et le préfixe NaN.
4. Kaufman, une progression monotone donne ER = 1 et signé = +1. Une baisse monotone donne ER = 1 et signé = −1. Avec les clôtures 100, 108, 97, 112, 102, 110 sur cinq déplacements, attendre netChange = 10, pathLength = 52 et ER = 10/52. Tester aussi un aller-retour à somme nette nulle et une fenêtre devenue plate.
5. Exécuter uniquement les tests ciblés suivant la procédure du projet. Si l’environnement empêche leur lancement, préciser le blocage et les tests non exécutés. Ne démarre pas le live.

## Retour attendu pour Codex

Donne la liste des fichiers modifiés, les signatures finales, un exemple minimal d’appel des trois calculateurs depuis une même liste de MarketData et une série ATR fournie, le résultat des tests, les conventions d’amorçage et les éventuels écarts. Arrête-toi là. Codex prendra en charge le raccordement et les comparaisons.
