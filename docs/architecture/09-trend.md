---
statut: courant
vérifié_le: 2026-12-23
modifié_le: 2026-12-22
empreinte: ddf70bf915
---
# Trend unifié (`service/tree/trend`)

Vérifié le : 2026-12-23 (`service/tree/trend/**`, `TrendConfirmationStrategy`, `RegressiveTrendStrategy`, `LinearRegressionIndicator`).

## Rôle

Point unique de vérité pour l'état de tendance d'un actif : `TrendRegime` = `UP` / `DOWN` / `RANGE` (neutre). Architecture à 2 couches : calculateurs purs (sans Spring, sans `IndicatorResult`) + adaptateurs fins (`Indicator`/`Strategy`).

## Algorithme (`TrendAnalyzer`)

1. 3 régressions linéaires OLS des clôtures (`LinearRegressionCalculator`) sur 7 / 14 / 30 bougies.
2. Score continu ∈ [-1,1] par bougie (`RegressiveTrendScoreCalculator`) : `tanh(pente normalisée × 400)` par fenêtre, pondéré par r², poids égaux, facteur d'alignement désactivé.
3. Hystérésis (`RegressionHysteresisCalculator`) : entrée UP/DOWN si `|score| > 1/6`, retour à `RANGE` quand le score repasse de l'autre côté de 0.

Sortie `TrendState` : `regime`, `score`, `force` (= `|score|`), `confidence` (= `min(1, durée de l'état / 10)`, **provisoire, non calibrée, non utilisée** dans les scores), `bosJustOccurred`, `bosTimestamp`. Minimum 60 bougies (`MIN_CANDLES`). `analyzeTimeline` renvoie un état par bougie (bench, visualisation).

Constantes par défaut : définies une seule fois dans `RegressiveTrendStrategy.DEFAULT_*` (réglages issus d'un walk-forward BTC D1 2017-2026, non recalibrés par actif). Détail du protocole et des résultats : [`etudes/spec-composition-trend-unifie.md`](../archive/etudes/spec-composition-trend-unifie.md) §10.

## Trend Mix (`TrendMixCalculator`)

Calculateur pur, portage Java de la méthode « Mix » de `tools/pine/rainbow_trend_dca_v1.pine` (source de vérité ; réglages par défaut = `Params.defaults()`). SMA et ATR sont fournies par l'appelant (mêmes séries que le Rainbow : `RainbowAtrDataset#sma/atr`).

- **Régression** : 3 fenêtres (14 / 30 / 60), échelle de pente 400, poids égaux, score borné [-1,1] ; hystérésis ENTER 0,30 / EXIT 0,10 en chaîne `else if` (pas de sortie + entrée sur la même bougie, contrairement à `RegressionHysteresisCalculator`), puis confirmation de 10 jours consécutifs.
- **Prix vs SMA ± k × ATR** : SMA 100, ATR 5, k 1,25 ; DOWN sur la mèche basse sous SMA − k×ATR, UP sur la clôture au-dessus de SMA + k×ATR ; état conservé entre deux franchissements. Bande basse SMA − `bearMultiplier` × ATR, bande haute SMA + `bullMultiplier` × ATR.
- **Types** (`Params.type`) : `SMA_ONLY` (verdict = signal SMA confirmé), `REGRESSION_ONLY` (verdict = régression ; en RANGE le régime confirmé est conservé), `MIX_ASYMMETRIC` (composition ci-dessous). L'ancien `MIX` (bande symétrique) est lu comme `MIX_ASYMMETRIC` à seuils égaux (empreinte moteur inchangée).
- **2 SMA** (`Params.dualSma`, option des types `SMA_ONLY` et `MIX_ASYMMETRIC`) : un jeu SMA complet par régime (période, ATR, seuils, mèches, confirmations SMA). Champs de base = jeu Bear ; `Params.bull` (colonne JSON `bull_sma`) = jeu Bull. Jeu actif = régime confirmé **de la veille** (Bear tant qu'aucun) ; la série de confirmation SMA repart à zéro au changement de jeu. Sans option, aucun traitement des transitions : le jeu entrant peut contredire aussitôt (allers-retours possibles, freinés par les confirmations). Option `agreeSma` (colonne `sma_agree`) : le jeu actif décide seul, son franchissement est ignoré si l'autre jeu est franchi à l'opposé le même jour (neutre = pas d'opposition). Chaque jeu ne règle que sa borne de sortie : la borne opposée (`bullMultiplier`/`wickUp` du jeu Bull, `bearMultiplier`/`wickDown` du jeu Bear) est masquée au formulaire et vaut son miroir (normalisé par `Params`). Elle reste utile en Mix ou avec confirmation finale > 1 : c’est elle qui remet l’avis SMA du côté du régime. Graphe : SMA et bandes du jeu actif en trait plein (`tSma`/`tUp`/`tDn`), autre jeu en pointillés légers (`t*Off`) ; une bande pleine franchie peut donc être bloquée par l'autre SMA. Même convention sur le graphe Rainbow à 2 jeux (`off*`, `AssetChartBuilder.addOffBands`). En `SMA_ONLY` (`trendParams.noRegression`) l'écran masque tout ce qui relève de la régression (panneaux, droites OLS, détail du jour).
- **Composition** : la régression UP/DOWN donne le régime ; en RANGE c'est le régime de la SMA. Le 1er des deux à changer de côté fait basculer (RANGE n'est pas un switch : la dernière direction décisive de la régression est mémorisée). Régime `null` avant `Params.warmup()` bougies (le sélecteur reste alors sur Bear).

- **Confirmation du régime** (`TrendConfirmation`, après la composition) : `confirmBull` / `confirmBear` clôtures consécutives (défaut 1 = immédiat). La 1re bougie du candidat compte, un signal opposé annule, la bascule est datée de la bougie qui confirme (jamais antidatée). Le premier signal décisif (amorçage) s'applique tout de suite. Distincte des `confirm` jours de la régression. La composition ne revient pas en `RANGE` après amorçage : le `RangeMapping` de l'Affectation n'agit qu'avant.

- **Confirmation SMA** (même règle, appliquée au seul signal SMA **avant** la composition) : `confirmSmaBull` / `confirmSmaBear` (défaut 1). Le compteur porte sur le prix : N bougies consécutives hors bande (haute pour UP, basse pour DOWN ; même prix que le déclenchement, clôture ou mèche) ; un retour dans la bande annule.

Sortie `Result` : `sma` (confirmé) / `rawSma` / `smaConfirmation`, `regime` (confirmé), `composed` (brut), `confirmation` (candidat en attente, compteur, requis, jour de confirmation), `regression`, `sma`, `source` (régression / SMA) par bougie. Utilisé par le rejeu comparatif (mode `TREND_MIX`) et par `RainbowTrendLiveService`.

## Score directionnel (`TrendScore`)

Score signé [−1 ; +1] par bougie, `NaN` = indisponible (historique insuffisant). Indicateur seul : n'entre pas dans la confirmation ; consommé par le rachat au retour Bull ([`08e`](08e-rainbow-switch.md)) et le graphique Trend. Calculé depuis les bougies D1, causal.

- Référence : régime du Trend Mix **standard** (`Params.defaults()`) de la veille, même si le preset joué diffère.
- Soutien : moyenne du score de régression signé / 0,6 et de la distance signée à la SMA de soutien en ATR / 2,5 (bornés 0..1), lissée sur 5 j. SMA de soutien : 30 contre un Bull, 50 contre un Bear (PAXG : 30 / 30).
- Pression : 40 % régression rapide opposée / 0,5 + 35 % efficiency ratio de Kaufman 10 signé / 0,5 + 25 % cassure Donchian 20 opposée.
- Attaque : résistance = (0,5 + 0,5 × soutien) × (1 − déclin) × (1 − pression) ; amplitude = (1 − résistance) × distance opposée en ATR / 1,25 (max 1), signe opposé à la référence. Sans attaque : signe de la référence × soutien lissé.
- Portage de `tools/research/` ; parité ETH figée dans `TrendPresetTypesTest` (`src/test/resources/trend-parity/`).

## Calculateurs en évaluation (Donchian, Supertrend, Efficiency Ratio)

Calculateurs purs statiques, **non branchés** (ni Spring, ni `IndicatorType`, ni composition de la Trend). `computeTimeline` : entrée chronologique, sortie de même taille et causale, `null` avant la 1re valeur, `IllegalArgumentException` sur argument ou bougie invalide. Prix et distances en unités de prix.

| Classe (`Snapshot`) | Appel | 1re valeur | Convention |
|---|---|---|---|
| `DonchianCalculator` (`upper, lower, middle, breakout, regime`) | `(candles, period)` | indice `period` | canal sur les `period` bougies précédentes ; cassure = clôture strictement hors canal ; `regime` = dernière cassure, `RANGE` avant |
| `SupertrendCalculator` (`upperBand, lowerBand, activeBand, regime`) | `(candles, atr, multiplier)` | 1er ATR non NaN | ATR fourni (`RainbowAtrDataset#atr`) ; amorçage `DOWN`, bande active haute ; inversion sur clôture strictement au-delà de la bande |
| `KaufmanEfficiencyRatioCalculator` (`efficiencyRatio, signedEfficiencyRatio, netChange, pathLength`) | `(candles, period)` | indice `period` | ER = abs(net) / chemin, signé = net / chemin ; fenêtre plate = 0 |

## Consommateurs

- `TrendConfirmationStrategy` (`DIRECTIONAL`, scope `LOCAL`, combinaison par défaut de `DefaultLocalOpinionParamsProvider`) : 3 indicateurs `LINEAR_REGRESSION` en entrée, le `type` du signal est dérivé du `regime` (jamais redérivé du score brut).
- `RegressiveTrendStrategy` : même score, sans hystérésis.
- Bench `RainbowAtrRegimeBench` (test) : régimes UP/DOWN/RANGE rejoués jour par jour.
- `RainbowSetSelector` + `RainbowAtrReplayMain` (rejeu comparatif au pine, cf. [`04-market-data.md`](04-market-data.md)) : Trend → jeu Bull/Bear, Trend Mix + variantes de Trend, `RANGE` = garder le jeu précédent. Outil de comparaison au pine (test), sans écriture en production. `tools/pine/trend_bull_bear_v3.pine` : banc d'essai TradingView de la Trend (score multi-fenêtres + hystérésis + confirmation, prix vs SMA ± k×ATR (bande adaptée à la volatilité de l'actif), 2 régressions, Mix régression + SMA/ATR ; fond Bull/Bear, 2 barres de régime régression/SMA, stats de switchs). `tools/pine/rainbow_trend_dca_v1.pine` : méga-indicateur TradingView = Trend (Mix) + Rainbow v4 ; la Trend choisit à chaque bougie le jeu Bear/Bull (auto par actif : BTC Perso Bear/Bull, ETH Perso Bear/Bull Tuned, PAXG Perso Bear/Bull ; menus de surcharge), bornes/tuning/ATH/moon du jeu actif par bougie, état de la machine conservé au changement de jeu. Réf. des réglages Trend utilisés : Mix, 14/30/60, échelle 400, ENTER 0,3, EXIT 0,1, confirm 10, SMA 100, ATR 5, mèche basse activée / haute désactivée, k 1,25.
- **Trend Mix consommée par les presets `TREND_MIX` du run Rainbow quotidien** ([`08`](08-rainbow-live.md)), avec une position virtuelle du moteur persistée (`RainbowLiveEngineState.positionQty`). Pas d'exposition MCP.

## Harnais de mesure du Trend Mix (`TrendMixBenchMain`, test)

Outil CLI de test (aucun service, endpoint, DB ni réseau ; aucune optimisation ni écriture en production) : `TrendMixBenchMain <dir> [BTC,ETH,PAXG]` depuis la racine du repo. Entrée `<dir>/d1_<ACTIF>.csv` (D1 UTC, historique complet) ; sorties `<dir>/<ACTIF>/rapport.md`, `kpi_candidats.csv`, `regimes_defaut.csv`. Définitions des KPI : [`etudes/etude-bench-auto-trend-mix-nouvel-actif.md`](../etudes/etude-bench-auto-trend-mix-nouvel-actif.md) §1.

- `TrendMixKpi` (pur) : K1-K7b, K19 (mêmes KPI sur régression seule / SMA seule / Mix), K20 (switchs dus à la SMA), K6 (`frontStability` entre deux candidats), K8-K11 (`rainbow`, rejeu `RainbowAtrReplay` + `RainbowSetSelector`, jeux Bull/Bear fixes, gain ramené à budget égal comme `RainbowAtrRegimeBench#budgetScale`). Direction effective = dernière direction décisive (RANGE n'est pas un switch).
- `ZigZag` (commun, utilisé aussi par `RainbowAtrTrendBenchMain`) : pivots sur clôtures, seuil adaptatif `c × ATR%(14) médian` (c = 4,5 « swing » ≈ 20 % et 8,0 « majeur » ≈ 35 % sur BTC).
- Candidats : défaut `Params.defaults()`, ses perturbations d'un cran (fenêtres, ENTER avec EXIT = ENTER/3, confirm, SMA, k, ATR), baselines Bull seul, Bear seul, `Perso Generic` fixe, Trend aléatoire de même fréquence de switch (200 tirages, graine fixe). Fenêtre mesurée commune = warmup maximal des candidats.
- Rapport : avertissements K17/K18 en tête (jamais un refus), KPI du défaut, σ des perturbations (marge de proposition = 2σ), pouvoir discriminant des vetos (alerte < 10 % ou > 90 % de candidats qui passent, seuil recalé proposé), baselines, ablation, flip-flops et fronts majeurs chiffrés. Les seuils des vetos non fixés par l'étude sont provisoires, validés par Clem.

## Hors de l'axe Trend

`SWING_STRUCTURE` (`SwingStructureCalculator`, pivots HH/HL/LH/LL, régime BULL/BEAR/WARNING_*) et ADX ont été retirés du calcul de la Trend ; `SWING_STRUCTURE` reste un `IndicatorType` autonome.

## Limites connues

- **Pas d'optimisation automatique des réglages du Trend Mix** : une grille complète (≈ 14 400 combinaisons) jugée sur le gain du Rainbow piloté, en walk-forward, ne bat pas le défaut de façon robuste (BTC, ETH) ; une Trend « oracle » (vision parfaite des pivots) ne fait guère mieux que le défaut. Une recherche automatique des jeux Bull/Bear, même sous garde-fous (ventes/an, exposition), fait moins bien hors échantillon que les jeux réglés à la main. Les réglages restent manuels ; le harnais ci-dessus sert à contrôler la qualité de la Trend (K1-K7b), pas à optimiser.

- Un seul calculateur : la Trend « globale lente + locale » est abandonnée (décision du 2026-10-09).
- Les constantes du Trend Mix sont réglées à la main sur BTC ; ETH et PAXG utilisent les mêmes par défaut. Validation par actif : [`known-gaps/rainbow-dca-chantiers-ouverts.md`](../known-gaps/rainbow-dca-chantiers-ouverts.md) §1-2.
