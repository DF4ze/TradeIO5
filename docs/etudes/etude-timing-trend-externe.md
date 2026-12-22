---
statut: journal
sujet: Datation rétrospective des bascules de Trend par actif, comparaison avec le Mix par défaut
modifié_le: 2026-12-22
---
# TradeIO — Les bascules arrivent-elles assez tôt ?

Étude du 22 décembre 2026 · BTC, ETH, PAXG · 2 092 bougies journalières par actif du 1er janvier 2021 au 23 septembre 2026.

**Conclusion.** Sur la période récente, les candidats sélectionnés par actif repèrent 14 mouvements sur 35 près du pivot avant que plus de la moitié de la variation ne soit passée. Le [Trend Mix par défaut](../architecture/09-trend.md) en repère 2. Le coût augmente fortement, avec 75 régimes courts contre 21 sur les fenêtres comparées. Je conserverais le Mix dans Rainbow et testerais des alertes distinctes par actif en parallèle. Aucune option live n'a été modifiée.

## Comparaison finale au Trend Mix

Sélection séparée pour chaque actif sur 2021–2023, parmi 17 méthodes dont le Mix. Rejeu du choix figé sur les mouvements complets à partir de 2024. Référence principale [Coin Metrics, PriceUSD](https://community-api.coinmetrics.io/v4/timeseries/asset-metrics?assets=btc,eth,paxg&metrics=PriceUSD&frequency=1d&start_time=2020-01-01&page_size=10000&format=csv). Les données récentes étaient déjà connues pendant la conception du benchmark. Cette séparation chronologique reste exploratoire.

| Actif et méthode | Proches du pivot | Proches et ≤ 50 % du trajet | Bascules | Régimes < 30 j | Jours à contresens |
|---|---:|---:|---:|---:|---:|
| BTC · Mix | 3/11 | 1/11 | 15 | 7 | 38,0 % |
| BTC · Supertrend 10 × 2 | 7/11 | **6/11** | 39 | 29 | 32,5 % |
| ETH · Mix | 1/9 | 0/9 | 15 | 7 | 46,1 % |
| ETH · Régression rapide + ER à la hausse, Supertrend 10 × 3 à la baisse | 2/9 | **1/9** | 21 | 11 | 47,4 % |
| PAXG · Mix | 1/15 | 1/15 | 12 | 7 | 24,2 % |
| PAXG · Supertrend 10 × 2 | 11/15 | **7/15** | 44 | 35 | 34,7 % |

### Délais et variation du prix au premier signal durable

Médianes en jours et en variation depuis le pivot. Seuls les nouveaux signaux, même tardifs, entrent dans ces médianes. Entre parenthèses figure le nombre de nouveaux signaux sur le nombre de mouvements. Les absences et régimes déjà en place restent dans les dénominateurs du tableau précédent. La composition des échantillons diffère entre méthodes.

| Actif et méthode | Après un creux, vers Bull | Après un sommet, vers Bear |
|---|---|---|
| BTC · Mix | 16,5 j · +22,3 % (4/5) | 22 j · −10,1 % (5/6) |
| BTC · Supertrend 10 × 2 | 10 j · +13,4 % (4/5) | 5,5 j · −8,4 % (6/6) |
| ETH · Mix | 25 j · +23,9 % (3/4) | 47 j · −20,1 % (5/5) |
| ETH · Asymétrique | 21,5 j · +14,8 % (2/4) | 28 j · −14,5 % (5/5) |
| PAXG · Mix | 16 j · +7,4 % (2/7) | 18 j · −14,2 % (1/8) |
| PAXG · Supertrend 10 × 2 | 9 j · +5,6 % (7/7) | 5 j · −4,8 % (6/8) |

- **BTC.** Le multiplicateur 2 est réactif. Le multiplicateur 3 mérite un essai en parallèle pour limiter les allers-retours. Sur la partie récente, il obtient 5/11 détections proches et précoces pour 13 régimes courts. C'est une observation après comparaison, à confirmer sur de nouvelles dates.
- **ETH.** L'asymétrique passe de 8/15 détections proches et précoces sur la première partie à 1/9 sur la seconde. La réduction du délai Bear ne suffit pas à justifier son remplacement du Mix. Donchian 20 obtient aussi 1/9, avec 6 régimes courts et 34,2 % de jours à contresens sur la seconde partie.
- **PAXG.** Le candidat réagit aux corrections que le Mix traverse en conservant le même état. Il se trompe plus souvent sur la durée. Pour des alertes précoces, la régression rapide filtrée par Kaufman obtient également 7/15 avec 25 régimes courts et 30,9 % de jours à contresens. Pour un régime de fond, le Mix reste intéressant.

### Exemples datés

- [Glassnode, sommets BTC](https://studio.glassnode.com/charts/btc-price-performance-since-ath) identifie le 13 avril 2021 et le 6 octobre 2025, également repérés par les deux séries de prix. Après le 6 octobre 2025, Mix et Supertrend 10 × 2 passent Bear le 10 octobre, à −8,9 %. Après le sommet en clôture du 8 novembre 2021, Supertrend 10 × 2 bascule à J+8 (−10,7 %) et le Mix à J+26 (−27,2 %).
- Le [creux ETH du 18 juin 2022](https://studio.glassnode.com/charts/eth-price-performance-since-cycle-low?a=ETH) est commun à Glassnode et aux deux historiques externes. Le candidat asymétrique passe Bull le 9 juillet (+22,6 %), le Mix le 27 juillet (+64,4 %). [Les sommets ETH des 8 novembre 2021 et 22 août 2025](https://studio.glassnode.com/charts/eth-price-performance-since-cycle-ath?a=ETH) concordent aussi.
- **Un gain de temps peut être trompeur.** Après le sommet ETH du 11 mars 2024, le candidat passe Bear en 8 jours à −22,3 %. Le Mix attend 47 jours, mais la baisse à cette date est de −20,1 %. C'est pourquoi le benchmark compte simultanément les jours et le chemin parcouru.
- **La date dépend de la série.** Pour BTC, novembre 2022, Coin Metrics situe le creux journalier le 9, Yahoo le 21, [NYDIG](https://www.nydig.com/research/what-network-activity-says-about-the-cycle-as-btc-hits-a-new-high) le 21 sur son marché et [Glassnode](https://studio.glassnode.com/charts/btc-price-performance-since-cycle-low?a=BTC) le 22. Le Mix repasse Bull le 12 janvier 2023, soit 64 ou 52 jours après les deux repères de clôture. Les deux datations restent disponibles dans les résultats.
- Le [World Gold Council](https://www.gold.org/goldhub/research/gold-market-commentary-october-2025) donne un record de l'or le 20 octobre 2025. Les deux séries PAXG culminent le 16. L'or et son jeton ont des cotations distinctes. Seuls les cours PAXG servent au calcul.

## Méthode et contrôles

1. **Séparation des données.** Les candidats utilisent uniquement les bougies du dépôt, historique antérieur compris pour l'amorçage. Un export Java contrôle trois troncatures par actif. Les étiquettes sont construites ultérieurement avec des séries journalières externes USD, jamais injectées dans le signal. Vérification croisée avec Yahoo Finance [BTC](https://finance.yahoo.com/quote/BTC-USD/history/), [ETH](https://finance.yahoo.com/quote/ETH-USD/history/) et [PAXG](https://finance.yahoo.com/quote/PAXG-USD/history/). Ces agrégateurs peuvent partager des marchés sous-jacents. La datation Bull/Bear systématique est notre calcul, distinct des quelques repères publiés.
2. **Pivots rétrospectifs.** ZigZag sur les prix journaliers à partir du 1er septembre 2020, dernière observation le 23 septembre 2026. Confirmer un extrême après une variation inverse de 20 % sur BTC, 25 % sur ETH, 6 % sur PAXG. Ces seuils sont des arrondis inspirés des amplitudes du projet. La date de l'extrême et la date de confirmation sont conservées séparément. Du creux au sommet suivant, le sens cible est Bull, puis Bear jusqu'au prochain creux. Les deux extrêmes doivent être confirmés. Un mouvement encore ouvert reste hors du calcul.
3. **Proximité et tenue.** Dans chaque mouvement, rechercher le premier jour du bon sens suivi de six autres jours dans ce sens avant le pivot suivant. Retrouver la véritable date de bascule. De J−7 à J+14 inclus, la bascule est proche. Plus ancienne, elle est classée déjà en place. Plus tardive, elle est en retard. Sans série durable, le mouvement est manqué. Les sept jours sont un contrôle rétrospectif, le signal est daté de son apparition. Sur 82 mouvements swing complets Coin Metrics, 4 durent moins de sept jours, donc 78 sont évaluables. Un régime court de moins de 30 jours entre deux inversions peut correspondre à un vrai mouvement.
4. **Prix.** La part déjà passée est la variation nette entre le pivot et le premier jour durable dans la jambe, divisée par celle de la jambe entière. Si le signal est déjà en place, le déplacement depuis le pivot vaut zéro. Une absence vaut 100 % dans la moyenne pénalisée. La mesure ne donne ni rendement ni baisse maximale intermédiaire. Les jours à contresens sont comptés sur toute la jambe, début inclus, fin exclue.
5. **Choix par actif.** Parmi les 17 séries, maximiser F2 = 5 × détections proches et avant ou à mi-chemin / (4 × mouvements + bascules), ce qui privilégie la couverture tout en pénalisant les bascules supplémentaires. Départage par moins de jours à contresens, puis moins de bascules. Ces choix de mesure sont exploratoires. Seules les jambes dont le second pivot était confirmé fin 2023 déterminent le choix. Le contrôle utilise les jambes commençant en 2024 ou après. Pour chaque bloc, les bascules sont comptées du premier pivot moins sept jours à la veille du dernier pivot. Fenêtres récentes entre pivots du 13/03/2024 au 30/06/2026 sur BTC, du 11/03/2024 au 06/06/2026 sur ETH et du 13/04/2024 au 24/08/2026 sur PAXG. Les mouvements à cheval sur la coupure ne sont pas inclus dans ces deux blocs.
6. **Sensibilité.** Sur Yahoo, les résultats récents proches et avant ou à mi-chemin passent de 1 à 5 sur BTC, de 0 à 1 sur ETH et de 1 à 7 sur PAXG. Pour BTC l'avantage en jours à contresens disparaît (33,9 % Mix, 34,1 % candidat). Le CSV complet inclut des seuils ±20 % et une échelle majeure de 35/45/11 %. Les petites tailles d'échantillon et la corrélation BTC/ETH limitent la portée des conclusions.

## Ensemble de la période, contrôles et variantes

Avant la sélection par actif, les séries suivantes ont été mesurées sur la totalité des 78 mouvements swing Coin Metrics. Les bascules et régimes courts portent ici sur les 2 092 jours par actif. « Décalées » donne la moyenne des détections proches en décalant circulairement chaque séquence de 1 à 2 091 jours. Ce contrôle conserve le rythme et introduit un raccord aux extrémités. Il ne constitue pas un test de significativité.

| Méthode | Proches | Décalées | Proches et ≤ 50 % | Bascules | Régimes courts |
|---|---:|---:|---:|---:|---:|
| Mix | 8 | 10,4 | 4 | 88 | 31 |
| Mix avec veto fort | 8 | 9,7 | 4 | 82 | 27 |
| Supertrend 10 × 3 | 39 | 18,9 | 27 | 155 | 70 |
| Donchian 20 | 25 | 15,6 | 19 | 128 | 52 |
| Régression rapide filtrée par ER | 51 | 27,9 | 41 | 255 | 176 |

Le veto économise des allers-retours sans gain de détection. La régression rapide repère davantage de pivots mais produit de nombreux changements supplémentaires. Un repérage rapide peut servir d'alerte avant de piloter le changement de jeu Rainbow. Aucune performance de portefeuille ni décision à 23 h 55 UTC sur bougie ouverte n'a été simulée.

## Reproduction

- Lancer par le playbook `test-class:tradeio-5` avec `TrendTimingExportTest,DonchianCalculatorTest,SupertrendCalculatorTest,KaufmanEfficiencyRatioCalculatorTest,TrendMixCalculatorTest`. [L'exporteur](../../src/test/java/fr/ses10doigts/tradeIO5/service/dca/atr/TrendTimingExportTest.java) écrit les signaux dans `target/trend-timing`.
- Depuis la racine, `python tools/research/trend_timing.py --download` récupère les séries publiques et produit les CSV. Omettre `--download` pour réutiliser les données en cache. [Analyse](../../tools/research/trend_timing.py) et [tests](../../tools/research/test_trend_timing.py) avec `python -m unittest tools.research.test_trend_timing`. Les historiques en ligne peuvent être révisés.
- `selection.csv` donne les deux périodes et le candidat marqué selected. `pivots.csv` détaille les dates, le sens, la durée, la part du mouvement et les absences. `summary.csv` résume la période entière et les variantes de seuils. `sources.csv` indique les écarts aux cours locaux et les empreintes des séries.

**Clés des 17 méthodes.** Mix = défaut Java, SMA = branche SMA/ATR, MixClose = deux mèches désactivées, Veto = conserver le régime si l'autre composante soutient encore l'ancien sens au-delà de son seuil d'entrée, Supertrend/ST2/ST4 = ATR 10 × 3/2/4, Donchian20 = canal 20 jours, Fast = TrendAnalyzer 7/14/30 avec dernier sens conservé en RANGE. FastER exige un ER signé 10 jours d'au moins 0,25 dans le sens du signal rapide. FastST exige l'accord du Supertrend × 3 et du signal rapide. Majority = vote Mix, Donchian et Supertrend × 3. Impulse = accord Donchian et Supertrend × 3 soutenu par ER, sinon attendre une nouvelle bascule Mix. Les quatre variantes asymétriques (ERupSTdown, STupERdown, ERupMixDown, MixUpERdown) combinent les changements vers Bull du premier et vers Bear du second, ER désignant FastER et ST le multiplicateur 3. En cas de conflit simultané, conserver le sens précédent.
