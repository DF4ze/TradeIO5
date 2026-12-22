---
statut: journal
sujet: Mèches comme alertes et confirmation selon la force de la tendance
modifié_le: 2026-12-22
---
# Une mèche doit-elle donner l'alerte avant de changer de tendance ?

**Le délai adaptatif ne fait pas mieux qu'attendre une clôture supplémentaire.** Sur les 35 mouvements récents, il détecte 11 retournements précoces contre 12 avec une clôture supplémentaire, pour 48 régimes courts dans les deux cas. À paramètres identiques, la bascule immédiate sur mèche donne 13 détections et 52 régimes courts. L'attente réduit quelques allers-retours mais perd deux retournements précoces.

## Comment lire les résultats

Même [protocole externe](etude-timing-trend-externe.md) et mêmes données journalières du 1er janvier 2021 au 23 septembre 2026 que pour le [benchmark SMA](etude-sma-bull-bear-meches.md). Seuls les mouvements complets confirmés à partir de pivots de 2024 ou ultérieurs figurent dans les tableaux. Les pivots rétrospectifs sur les prix USD de Coin Metrics utilisent 20 % pour BTC, 25 % pour ETH et 6 % pour PAXG. Ces seuils définissent une échelle de mouvement parmi d'autres. Yahoo Finance sert de contrôle sur les prix. Les deux séries sont celles du test précédent, avec empreintes vérifiées.

- Une détection précoce exige une bascule entre J−7 et J+14 autour de l'extrême, sept jours consécutifs dans le bon sens sur le mouvement et au plus 50 % du trajet net déjà parcouru. Une tendance installée depuis longtemps ne compte pas comme un nouveau signal.
- Un régime court dure moins de 30 jours entre deux inversions. Ce compteur inclut de vrais mouvements brefs. Les jours à contresens comparent chaque jour aux mouvements retenus.
- Le Mix est le réglage Java du dépôt, SMA 100, mèche basse uniquement. Les seuils restent à 1,25 ATR 5 autour des SMA. La priorité et la confirmation de la régression restent intactes.
- « Précédent » reprend les choix 50/30 du précédent classement. « Immédiat » permet d'isoler le coût de la confirmation, avec les mêmes périodes et les mêmes mèches que l'alerte. Sur ETH, les deux mèches sont testées puisque le précédent choix les excluait. Sur PAXG, le 30/30 vient de la comparaison complémentaire du dernier essai.

## Comparaison par actif

| Actif | Méthode | Précoces | Bascules | Régimes courts | Jours à contresens | Délai Bull / Bear |
|---|---|---:|---:|---:|---:|---:|
| BTC | Mix | 1/11 | 15 | 7 | 38,02 % | 16,5 / 22 j |
| BTC | Précédent et immédiat, 50/30 mèche basse | 5/11 | 31 | 19 | 35,16 % | 13 / 8 j |
| BTC | Délai adaptatif | 5/11 | 29 | 17 | 36,11 % | 13 / 11 j |
| BTC | Seuil de prix adaptatif | 5/11 | 29 | 17 | 35,16 % | 13 / 11 j |
| ETH | Mix | 0/9 | 15 | 7 | 46,14 % | 25 / 47 j |
| ETH | Précédent, 50/30 clôtures | 0/9 | 15 | 5 | 31,46 % | 24 / 22 j |
| ETH | Immédiat, 50/30 deux mèches | 1/9 | 29 | 19 | 32,31 % | 22 / 28 j |
| ETH | Délai adaptatif | 0/9 | 27 | 17 | 32,56 % | 22,5 / 22 j |
| ETH | Seuil de prix adaptatif | 1/9 | 25 | 15 | 32,19 % | 22,5 / 22 j |
| PAXG | Mix | 1/15 | 12 | 7 | 24,15 % | 16 / 18 j |
| PAXG | Précédent, 50/30 mèche haute | 5/15 | 22 | 13 | 29,99 % | 8 / 10,5 j |
| PAXG | Immédiat, 30/30 mèche haute | 7/15 | 22 | 14 | 29,75 % | 9 / 14 j |
| PAXG | Délai adaptatif | 6/15 | 22 | 14 | 32,21 % | 11 / 14 j |
| PAXG | Seuil de prix adaptatif | 6/15 | 22 | 14 | 32,32 % | 11 / 14 j |

Les délais sont les médianes des nouvelles bascules durables, en excluant les absences et les régimes déjà installés. Sur PAXG, seulement 1, 2 et 3 baisses sur 8 contribuent respectivement aux médianes Bear du Mix, du précédent et du 30/30 adaptatif.

### Ce que l'attente change

| Actif | Alertes | Annulées | Confirmées sur bande externe | Confirmées avant la bande | Bascules tenant 7 j | Bascules tenant 30 j |
|---|---:|---:|---:|---:|---:|---:|
| BTC | 12 | 2 | 1 | 9 | 9/10 | 6/10 |
| ETH | 19 | 1 | 8 | 10 | 9/18 | 6/17 |
| PAXG | 8 | 1 | 2 | 5 | 7/7 | 5/7 |

Tableau du délai adaptatif. Les 35 confirmations ont changé le Mix. Une bascule ETH manque de recul à 30 jours. Les alertes ne sont pas les pivots, plusieurs peuvent survenir dans la même tendance. Les confirmations internes utilisent la SMA seule, critère plus permissif que le franchissement de la bande externe utilisé dans l'étude précédente.

- **BTC**. Huit des dix bascules suivent l'alerte avant que le modèle sur clôtures seules rejoigne la même direction dans les 14 jours. Après le sommet du 10 mai 2026, le Mix passe Bear à J+22 après −13,3 %, la mèche immédiate à J+9 après −6,6 % et le délai adaptatif à J+10 après −5,9 %. Sur les six nouvelles bascules Bear du 50/30, la baisse médiane déjà passée évolue peu, de −9,77 % à −9,84 %.
- **ETH**. Après le sommet du 6 décembre 2024, la mèche donne l'alerte à J+13. La confirmation en prix ou l'attente fixe d'un jour passe Bear à J+14 après −13,5 %. Le délai adaptatif attend J+15 après −17,1 %, les clôtures seules J+16 et le Mix J+52. Le gain d'une détection dépend ici d'un seul jour.
- **PAXG**. Après le creux du 16 juillet 2026, la mèche à J+6 est annulée le lendemain. Le 30/30 adaptatif bascule à J+20, après 41,2 % du mouvement contre 20,4 % en immédiat. À périodes constantes de 50/30, l'attente conserve 5 détections et 13 régimes courts, avec un jour de retard Bull supplémentaire. Le gain apparent de 5 à 6 détections vient donc du changement de SMA.

## Règles et contrôles

Une clôture qui franchit la bande externe donne directement la direction SMA. Sinon, une mèche opposée au sous-régime SMA ouvre une seule alerte. À partir du lendemain, chaque clôture doit rester du côté proposé de la SMA concernée. Un retour à la moyenne ou au-delà annule l'alerte. Les mèches répétées ne remettent pas le compteur à zéro. Une clôture au-delà d'une bande externe continue de trancher immédiatement. Aucune bascule n'est antidatée.

La force F mesure le soutien de l'ancien régime. Elle moyenne sur cinq jours deux composantes bornées entre 0 et 1, le score de régression orienté selon le régime divisé par 0,6 et l'écart orienté de la clôture à la SMA divisé par 2,5 ATR. Le risque R utilise la [mesure précédente](etude-confirmation-adaptative-trend.md), avec 40 % de régression rapide opposée, 35 % d'efficacité directionnelle de Kaufman opposée et 25 % de cassure Donchian contraire. Ce score ne représente pas une probabilité.

- Le délai R5 est recalculé chaque jour, avec 1 + arrondi de 4 × F × (1 − R) clôtures supplémentaires. Dès l'alerte, 30 cas sur 39 demandent un seul jour, 7 en demandent deux et 2 en demandent trois. Sur 35 confirmations, 29 arrivent dès le lendemain. La force est souvent déjà faible au franchissement.
- La variante secondaire D5 teste plutôt la distance. Dans les cinq jours, une clôture doit franchir une fraction (0,5 + 0,5 × F) × (1 − R) de la bande de 1,25 ATR, mesurée depuis la SMA dans la direction de l'alerte. Le témoin C5 impose une demi-bande fixe, soit 0,625 ATR. Cette comparaison a été ajoutée après lecture des premiers résultats.
- Sur les 35 pivots, le délai fixe d'un jour donne 12 détections et 48 régimes courts. D5 en donne 12 et 46. C5 en donne 12 et 42, dont 1/9 et 11 régimes courts sur ETH. Avec Yahoo, C5 perd une détection BTC. Les nombres de détections du Mix, du précédent, de l'immédiat, de R5 et de D5 restent identiques par actif pour les deux sources.
- Le classement séparé par actif sur 2021–2023 teste aussi 18 variantes de durée, 3 choix de mèches × 3 plafonds (3, 5, 10) × force seule ou force et risque. Même F2 que précédemment, départage par moins de jours à contresens puis moins de bascules. Les périodes restent celles du plan par actif. Les choix sont les deux mèches R3 sur BTC, la mèche basse R3 sur ETH et les deux mèches avec force seule S5 sur PAXG. Ils donnent 11 détections et 57 régimes courts, contre 11 et 49 pour les délais fixes sélectionnés avec ces mêmes mèches.
- En faisant varier les seuils des pivots de ±20 % sur Coin Metrics, R5 conserve les mêmes nombres de détections que l'immédiat sur BTC et en perd toujours une sur ETH et une sur PAXG. Le classement 30/30 contre 50/30 sur PAXG dépend de l'échelle de mouvement choisie.
- En ajoutant uniquement R5 à la mèche basse du Mix 100/100, on reste à 2 détections sur 35. Les délais gagnés par rapport au Mix viennent surtout des autres réglages.

La période récente a déjà servi à la conception de ces essais. L'échantillon est limité et les résultats sont exploratoires. Les simulations utilisent les bougies journalières terminées, sans estimation de performance financière, de frais ni d'exécution à 23 h 55. Aucun réglage live modifié.

## Reproduction

Après le [benchmark SMA](etude-sma-bull-bear-meches.md), lancer `python -m tools.research.trend_wick_alert` puis `python -m unittest discover -s tools/research -p "test_trend*.py"`. Le [programme](../../tools/research/trend_wick_alert.py) contrôle la parité avec le Mix Java, les témoins du benchmark précédent, les clôtures seules et les signaux après retrait des 365 derniers jours. Les [tests synthétiques](../../tools/research/test_trend_wick_alert.py) vérifient les priorités, annulations, seuils et délais.

Les fichiers `target/trend-timing/wick-alert-*.csv` contiennent les scores complets, la comparaison par rôle, les alertes, les pivots côte à côte et la sensibilité aux seuils. Les rôles `Mix`, `previous`, `immediate`, `primary`, `distance`, `halfBand` et `fixed1` correspondent au témoin Java, au précédent 50/30, à la mèche immédiate aux périodes proposées, à R5, D5, C5 et au délai d'un jour. `held7` et `held30` sont des diagnostics a posteriori. Une case vide indique une absence de bascule ou de recul suffisant.
