---
statut: journal
sujet: État de fragilisation en parallèle du Trend Mix, avance et fausses alertes
modifié_le: 2026-12-22
---
# Combien de temps gagne-t-on avec un état de fragilisation ?

**Sur les 48 alertes récentes, 20 restent actives jusqu'à une bascule durable du Mix dans les 30 jours.** Leur avance médiane est de 6,5 jours. Les 28 autres comprennent 24 retours à la normale avant bascule, 3 bascules de moins de sept jours et un dépassement du délai. Les 42 bascules du Mix restent inchangées.

La question de la date de retournement du marché est distincte. Sur les 35 mouvements définis par les prix externes, 14 permettent de comparer une alerte maintenue et la première bascule durable du Mix sur le même mouvement. Sur 13 de ces 14 cas il restait davantage de mouvement à l'alerte. L'échantillon PAXG ne comprend que deux cas comparables.

## Avance sur le Trend Mix du dépôt

Le témoin est le Trend Mix Java par défaut, SMA 100, bandes à 1,25 ATR 5, clôture vers Bull, mèche basse vers Bear, régression 14/30/60 confirmée sur dix jours. Une direction Bull peut passer à Bull fragilisé puis revenir à Bull ou basculer Bear. La règle est symétrique en Bear. La fragilisation n'ajoute aucune bascule et ne déclenche aucun ordre.

| Actif | Alertes | Confirmées | Fausses au sens strict | Avance médiane si confirmée | Jours fragilisés |
|---|---:|---:|---:|---:|---:|
| BTC | 16 | 8 | 8 (50 %) | 5,5 j | 12,9 % |
| ETH | 20 | 7 | 13 (65 %) | 9 j | 25,2 % |
| PAXG | 12 | 5 | 7 (58,3 %) | 4 j | 7,9 % |

Une alerte se compte à l'entrée dans l'état. Elle est confirmée si le Mix bascule dans la direction annoncée au plus tard à J+30, sans retour préalable à l'état normal, et tient sept jours consécutifs. Le délai se mesure jusqu'au jour de la bascule, les sept jours servant à la vérifier rétrospectivement. Aucune alerte récente n'est censurée à 30 jours. L'avance exclut les alertes non confirmées.

- **BTC**. Huit retours à la normale. En tolérant une récupération avant la première bascule durable dans les 30 jours, 12 alertes sur 16 précèdent une telle bascule. Plusieurs alertes peuvent alors viser la même bascule.
- **ETH**. Dix retours à la normale, deux bascules trop brèves et une trop tardive. Le compteur passe à 9 sur 20 en tolérant la récupération.
- **PAXG**. Six retours à la normale et une bascule brève. En tolérant la récupération, 6 alertes sur 12 sont suivies d'une bascule durable.

| Actif | Bull fragilisé → Bear, confirmées / alertes | Avance | Bear fragilisé → Bull, confirmées / alertes | Avance |
|---|---:|---:|---:|---:|
| BTC | 3/8 | 12 j | 5/8 | 4 j |
| ETH | 4/11 | 7,5 j | 3/9 | 11 j |
| PAXG | 2/8 | 4 j | 3/4 | 5 j |

## Part du mouvement restant sur les mêmes retournements

On retient l'alerte encore active lors de la première bascule durable du Mix sur le mouvement, au plus tôt sept jours avant son pivot. Les régimes déjà installés, les bascules manquées et les alertes annulées ne permettent pas cette comparaison. La part restante est la variation nette entre le prix du signal et la fin du mouvement, divisée par la variation entre les deux pivots. Avant le pivot, elle vaut 100 % par convention. Elle mesure un trajet de prix et ne représente pas un rendement réalisable.

| Actif | Paires / nouvelles bascules durables / mouvements | Avance médiane | Restant à l'alerte | Restant au Mix | Gain médian par paire |
|---|---:|---:|---:|---:|---:|
| BTC | 7 / 9 / 11 | 4 j | 67,9 % | 59,6 % | +15,3 points |
| ETH | 5 / 8 / 9 | 9 j | 79,9 % | 66,8 % | +2,8 points |
| PAXG | 2 / 3 / 15 | 4,5 j | 57,9 % | 32,4 % | +25,5 points |

Le gain est calculé séparément pour chaque paire avant de prendre la médiane. Soustraire les deux médianes de parts restantes donne généralement un autre résultat. Les alertes comparables arrivent en médiane 13 jours après le pivot sur BTC, 16 sur ETH et 17 sur PAXG. Sur l'ensemble des 14 paires, l'avance médiane est de 6 jours et le gain médian de 16,8 points.

- Après le sommet BTC du 10 mai 2026, Bull fragilisé le 20 mai puis Bear le 1er juin. Il reste 79,6 % de la baisse à l'alerte et 54,0 % à la bascule. Les sept paires BTC ont un gain positif.
- Après le creux ETH du 6 septembre 2024, l'alerte du 22 septembre précède le retour Bull du 1er octobre de neuf jours. Entre-temps le prix se replie. La part restante passe de 79,9 % à 87,2 %. Anticiper dans le calendrier n'améliore donc pas toujours le prix.
- Après le sommet PAXG du 1er mars 2026, l'alerte arrive à J+14 avec 57,0 % de baisse restante. Le Mix passe Bear à J+18 avec 24,4 % restants.

## Les alertes arrivent-elles près des pivots externes ?

Même [protocole de marché](etude-timing-trend-externe.md) que précédemment. Pour chaque mouvement d'au moins sept jours, on cherche la première entrée en fragilisation dans la bonne direction entre J−7 et J+14, avant la fin du mouvement et avant la première bascule durable du Mix. Si le Mix était déjà bien orienté depuis plus de sept jours au pivot, il n'y a rien à anticiper. Une alerte précoce doit laisser au moins 50 % du mouvement disponible. Une seule alerte est retenue par pivot. Ce critère indépendant peut créditer une alerte ensuite annulée. Le Mix est évalué sur ses bascules durables selon le [benchmark initial](etude-timing-trend-externe.md).

| Actif | Mix précoce | Alerte précoce | Dont confirmées par le Mix | Au moins un des deux |
|---|---:|---:|---:|---:|
| BTC | 1/11 | 4/11 | 3/11 | 5/11 |
| ETH | 0/9 | 1/9 | 0/9 | 1/9 |
| PAXG | 1/15 | 1/15 | 1/15 | 2/15 |
| Ensemble | 2/35 | 6/35 | 4/35 | 8/35 |

Les huit mouvements signalés par l'un ou l'autre indicateur comprennent deux alertes récupérées avant bascule. Il ne s'agit pas de huit changements de régime exécutés. Le contrôle Yahoo retrouve 3, 1 et 1 alertes précoces, contre 4, 1 et 1 avec Coin Metrics. Les quatre précoces maintenues jusqu'à confirmation restent les mêmes. Les médianes de gain par paire passent à 14,9, 2,3 et 25,0 points avec Yahoo.

### Contrôle du prix à court terme

À partir de la clôture du signal, on fige une distance égale à l'ATR 5 de TradeIO exprimé en pourcentage du cours local. On observe quelle clôture externe dépasse d'abord cette distance en valeur absolue dans les 14 jours, dans le sens annoncé ou à l'opposé. Ce contrôle utilise tous les épisodes et toutes les bascules dans les fenêtres comparées. Les dates et les effectifs diffèrent entre les deux colonnes.

| Actif | Sens annoncé atteint en premier après alerte | Après bascule du Mix | Parmi les fausses alertes strictes |
|---|---:|---:|---:|
| BTC | 8/16 | 8/15 | 1/8 |
| ETH | 12/20 | 10/15 | 6/13 |
| PAXG | 5/12 | 5/12 | 1/7 |

Huit des 28 alertes non confirmées par le Mix annoncent un mouvement à court terme dans le bon sens. Pour les 20 autres, le prix atteint d'abord le seuil opposé. Sur les 48 alertes, une seule, sur BTC, n'atteint aucun des deux seuils. Les résultats des alertes sont identiques avec Yahoo. Cette mesure de prix diffère de la validation des grands retournements.

## Construction de l'état et contrôles

Le calcul reprend [la force avant attaque, la dégradation et la pression opposée](etude-force-avant-attaque.md). La tendance protégée est cette fois la direction du Mix Java. La force antérieure est calculée sur un maximum de dix jours du régime avant la série de clôtures adverses. F est la moyenne de cette force et de la force actuelle lissée sur cinq jours. D est la perte de force ramenée à cinq jours, P la pression opposée combinant régression rapide, efficacité de Kaufman et Donchian. Sans antériorité disponible, F est la force actuelle et D vaut zéro.

Le score vaut 1 − (0,5 + 0,5 F) × (1 − D) × (1 − P). Il ne s'agit pas d'une probabilité. À la clôture, le prix doit être du côté contraire à la direction du Mix par rapport à la SMA de sortie et le score au moins égal au seuil pendant le nombre de jours requis. Deux jours consécutifs de récupération ferment l'alerte. Une journée de récupération signifie un retour du bon côté de la SMA ou un score inférieur au seuil d'entrée diminué de 0,20. Une bascule du Mix ferme immédiatement l'état et interdit une nouvelle alerte le même jour. Le plafond de 30 jours sert uniquement à l'évaluation.

| Actif | SMA vers Bull / vers Bear | Score minimal | Clôtures requises |
|---|---|---:|---:|
| BTC | 50 / 30 | 0,75 | 2 |
| ETH | 30 / 30 | 0,55 | 2 |
| PAXG | 50 / 30 | 0,75 | 1 |

Sélection par actif sur les mouvements confirmés fin 2023, parmi 24 règles (30/30, 50/30, 50/50, 100/100, seuils 0,55, 0,65 ou 0,75 et une ou deux clôtures). Pour pénaliser les alertes nombreuses, le score F1 vaut deux fois le nombre d'alertes précoces divisé par la somme des épisodes et des mouvements. Départage par taux de confirmation, nombre d'alertes puis ordre des paramètres. Les données de 2024 à septembre 2026 ont déjà servi aux études précédentes. Il s'agit d'une exploration sur des historiques connus.

- Sans filtre de score, avec les mêmes SMA et durées, BTC conserve quatre alertes précoces mais émet 27 alertes au lieu de 16. PAXG conserve une détection précoce et émet 36 alertes au lieu de 12. Sur ETH le franchissement seul repère cinq mouvements précoces au lieu d'un, avec 27 alertes dont 19 non confirmées, contre 20 dont 13. Le score élimine donc aussi des alertes utiles sur ETH.
- La règle de référence BTC à 0,65 et deux jours donne quatre alertes précoces, 10 confirmations sur 18 et huit jours d'avance médiane. C'est une comparaison après lecture de la période récente.
- À 14 ou 45 jours au lieu de 30, BTC et PAXG gardent les mêmes confirmations. ETH en obtient respectivement 6 et 8 sur 20. Si les seuils de pivots sont réduits ou augmentés de 20 %, les alertes précoces passent à 4 et 4 sur BTC, 2 et 2 sur ETH, 2 et 1 sur PAXG, sur des nombres de mouvements différents.
- Les fenêtres de comptage commencent sept jours avant le premier pivot retenu et s'arrêtent avant le dernier pivot de fin. Les confirmations peuvent être observées au-delà de cette fin, dans la limite de la coupure de chaque période. Le cache externe vérifié couvre les 2 092 clôtures de 2021 au 23 septembre 2026. Aucune simulation financière ni modification du live.

## Reproduction

Après l'export Java et la préparation des séries du [test précédent](etude-force-avant-attaque.md), lancer `python -m tools.research.trend_fragility` puis `python -m unittest discover -s tools/research -p "test_trend*.py"`. Le [programme](../../tools/research/trend_fragility.py) et les [tests](../../tools/research/test_trend_fragility.py) vérifient la parité avec le Mix, l'invariance de la direction, les historiques tronqués, les horizons et l'appariement.

Les fichiers `target/trend-timing/fragility-*.csv` donnent les états journaliers, les alertes, les pivots, le contrôle du prix, les scores, les comparaisons et les sensibilités. Le rôle `selected` est le choix sur 2021–2023. Dans les pivots, `alert` vise la première alerte proche du pivot et `pairedAlert` celle maintenue jusqu'au changement durable du Mix. Ces deux dates peuvent différer.
