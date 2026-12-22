---
statut: journal
sujet: SMA distinctes vers Bull et Bear, impact des mèches hautes et basses
modifié_le: 2026-12-22
---
# SMA Bull/Bear et mèches dans le Trend Mix

Étude hors ligne du 22 décembre 2026. **La SMA courte pour passer Bear explique une grande partie de la réduction du délai.** Avec deux périodes distinctes, le classement sur 2021–2023 retient 50 jours vers Bull et 30 jours vers Bear sur chacun des actifs, mais trois choix de prix différents. Une moyenne unique de 30 jours égale ou dépasse le nombre de détections précoces sur la période récente. L'intérêt des deux fenêtres est surtout de limiter certaines bascules supplémentaires.

## Comparaison principale avec le Mix du dépôt

Le témoin est le [Trend Mix Java par défaut](../architecture/09-trend.md), avec SMA 100 dans les deux sens, ATR 5, multiplicateur 1,25, clôture vers Bull et mèche basse vers Bear. La régression 14/30/60 conserve ses seuils et sa confirmation de 10 jours. L'essai principal modifie uniquement les périodes des moyennes et les prix utilisés pour les franchissements. Pas de changement du moteur live.

Le [protocole de datation externe](etude-timing-trend-externe.md) reste identique. Un signal précoce doit basculer entre J−7 et J+14 autour du pivot rétrospectif, tenir sept jours dans le bon sens et arriver au plus tard à mi-chemin de la variation nette. Un état déjà en place depuis longtemps est compté séparément. Un régime court est un segment de moins de 30 jours entre deux inversions, qui peut parfois correspondre à un vrai mouvement.

Les lignes 50/30 ci-dessous ont été choisies **par actif**, sur les mouvements confirmés fin 2023, parmi les paires de périodes différentes à largeur d'origine et confirmation SMA immédiate. La lecture porte sur les mouvements complets à partir de 2024. Les jours à contresens incluent aussi les rechutes après un signal initial correct.

| Actif | Périodes Bull/Bear et extrêmes utilisés | Précoces | Bascules | Régimes courts | Jours à contresens |
|---|---|---:|---:|---:|---:|
| BTC | Mix 100/100, mèche basse | 1/11 | 15 | 7 | 38,0 % |
| BTC | 50/30, mèche basse | 5/11 | 31 | 19 | 35,2 % |
| ETH | Mix 100/100, mèche basse | 0/9 | 15 | 7 | 46,1 % |
| ETH | 50/30, clôtures seules | 0/9 | 15 | 5 | 31,5 % |
| PAXG | Mix 100/100, mèche basse | 1/15 | 12 | 7 | 24,2 % |
| PAXG | 50/30, mèche haute | 5/15 | 22 | 13 | 30,0 % |

Au total, 10 détections précoces sur 35 contre 2, pour 37 régimes courts contre 21. Les nombres de détections sont identiques en remplaçant les pivots de Coin Metrics par ceux de Yahoo. Sur BTC, la baisse des jours à contresens disparaît avec Yahoo (33,85 % à 36,47 %). Sur ETH les jours à contresens passent de 45,10 % à 30,74 %, et sur PAXG de 24,27 % à 29,87 %.

### Délais et mouvement du prix

Médianes du délai et de la variation depuis le pivot externe. Entre parenthèses, nombre de nouvelles bascules durables sur le nombre de mouvements. Les régimes déjà en place et les mouvements manqués restent hors médianes. Les groupes peuvent donc différer.

| Actif et méthode | Vers Bull après un creux | Vers Bear après un sommet |
|---|---|---|
| BTC Mix | 16,5 j / +22,3 % (4/5) | 22 j / −10,1 % (5/6) |
| BTC 50/30 | 13 j / +17,4 % (4/5) | 8 j / −9,8 % (6/6) |
| ETH Mix | 25 j / +23,9 % (3/4) | 47 j / −20,1 % (5/5) |
| ETH 50/30 | 24 j / +25,5 % (4/4) | 22 j / −13,0 % (5/5) |
| PAXG Mix | 16 j / +7,4 % (2/7) | 18 j / −14,2 % (1/8) |
| PAXG 50/30 | 8 j / +4,6 % (5/7) | 10,5 j / −6,3 % (2/8) |

- Après le sommet BTC du 17 décembre 2024, le passage Bear intervient à J+6 contre J+63, mais après −10,7 % contre −10,1 %. Après le sommet du 10 mai 2026, les deux critères s'améliorent, J+9 à −6,6 % contre J+22 à −13,3 %.
- Après le sommet ETH du 27 mai 2024, le candidat passe Bear à J+22 à −10,5 % contre J+38 à −20,8 %. Le délai reste supérieur aux 14 jours retenus. Les cinq passages Bear ETH comparables sont plus rapides. Le retour Bull du 14 mai 2024 arrive à J+6, mais déjà après +27,1 %.
- Sur PAXG, quatre des cinq détections précoces du candidat concernent des retours Bull. Les deux seuls signaux Bear évaluables sur huit baisses empêchent de généraliser la médiane de 10,5 jours.

## Effet des mèches à périodes identiques

Chaque case contient le nombre de détections précoces puis le nombre de régimes courts. Seul le prix de déclenchement change. Les moyennes continuent d'être calculées sur les clôtures et l'ATR continue d'intégrer les hauts et bas dans tous les cas.

| 50/30 | Deux clôtures | Mèche basse seule | Mèche haute seule | Deux mèches |
|---|---:|---:|---:|---:|
| BTC | 5 / 15 | 5 / 19 | 5 / 18 | 5 / 27 |
| ETH | 0 / 5 | 1 / 17 | 0 / 9 | 1 / 19 |
| PAXG | 4 / 10 | 4 / 13 | 5 / 13 | 5 / 16 |

| 100/100 | Deux clôtures | Mèche basse seule, Mix | Mèche haute seule | Deux mèches |
|---|---:|---:|---:|---:|
| BTC | 1 / 7 | 1 / 7 | 2 / 8 | 2 / 7 |
| ETH | 0 / 5 | 0 / 7 | 0 / 5 | 0 / 7 |
| PAXG | 0 / 4 | 1 / 7 | 0 / 4 | 1 / 7 |

Un contrôle supplémentaire isole les bascules initiées par un extrême alors que la clôture ne franchit pas la bande et que la variante sur clôtures seules reste dans l'autre régime. On vérifie pendant 14 jours si la clôture dépasse la bande du jour dans le même sens avant que le signal ne s'inverse. Ce test n'implique pas que la transaction aurait été profitable.

| 50/30 | Mèche basse, confirmée / observée | Mèche haute, confirmée / observée |
|---|---:|---:|
| BTC | 10/12 | 7/8 |
| ETH | 4/10 | 3/5 |
| PAXG | 4/6 | 7/8 |

Sur BTC, les dix confirmations baissières obtenues arrivent avec quatre jours de décalage médian. Sur ETH, six alertes baissières sur dix sont annulées avant toute confirmation en clôture. Sur PAXG, une alerte haussière sur huit reste sans confirmation ni annulation à J+14.

## Que vaut la deuxième période ?

En gardant les mêmes mèches que pour le 50/30 choisi, voici les détections précoces et les régimes courts (même ordre que ci-dessus).

| Actif | 50/30 | 30/50 inversé | 50/50 | 30/30 |
|---|---:|---:|---:|---:|
| BTC | 5 / 19 | 4 / 17 | 4 / 14 | 5 / 23 |
| ETH | 0 / 5 | 0 / 10 | 0 / 6 | 0 / 5 |
| PAXG | 5 / 13 | 2 / 15 | 1 / 12 | 7 / 14 |

**BTC** — La SMA 30 vers Bear donne le même délai médian de 8 jours avec une SMA Bull de 30 ou 50. La SMA Bull 50 économise quatre régimes courts. Si le nombre de bascules est prioritaire, le [test précédent](etude-confirmation-adaptative-trend.md) sur SMA 100, bande 0,5 ATR et confirmation asymétrique reste compétitif (4 détections précoces, 7 régimes courts).

**ETH** — Le choix des clôtures est plus convaincant que celui de la seconde période. 30/30 avec clôtures seules est plus réactif au retour Bull (16,5 contre 24 jours), mais passe 34,3 % des jours à contresens contre 31,5 % en 50/30. Aucune des deux variantes ne satisfait le critère précoce sur les neuf mouvements récents.

**PAXG** — Le 30/30 avec mèche haute seule mérite d'être suivi comme alerte (7 détections, 14 régimes courts et 29,8 % de jours à contresens). C'est un constat après comparaison. La sélection autonome des SMA égales sur 2021–2023 retenait 30/30 avec les deux mèches, qui donne aussi 7 détections mais 17 régimes courts. Le Mix reste moins souvent à contresens.

## Protocole, garde-fous et reproduction

- Les 320 configurations par actif croisent 4 périodes Bull et 4 Bear (30, 50, 75, 100), 4 traitements des mèches et 5 profils de bande/confirmation. Le classement principal garde k = 1,25 et l'activation SMA immédiate. Parmi ses 64 variantes, les 48 paires distinctes sont comparées aux 16 symétriques. Les autres profils utilisent k = 0,5 et une confirmation immédiate, fixe à deux jours, adaptative sur 1–5 jours ou asymétrique. Sur la branche adaptative, la force est mesurée par rapport à la moyenne à franchir.
- Le seuil haussier vaut SMA Bull + k × ATR 5, le seuil baissier SMA Bear − k × ATR 5. Franchissements stricts. Si les deux conditions sont réunies, la clôture par rapport au milieu des deux seuils départage. Lorsque les bandes sont inversées, une seconde simulation conserve l'état lors d'un double franchissement. Aucun cas de double franchissement avec bandes inversées sur les trois 50/30 retenus dans les fenêtres récentes. Avec 75/30 à 0,5 ATR en revanche, 43 jours sur BTC et 59 sur ETH sont concernés. La sélection adaptative à deux périodes donne 4, 0 et 4 détections précoces sur BTC, ETH et PAXG. Sur BTC, le maintien en cas de conflit abaisse ce résultat à 3.
- Sélection sur les mouvements entièrement confirmés avant fin 2023 par F2, départage par moins de jours à contresens puis moins de bascules. Les 50/30 choisis avaient respectivement 9/16, 4/15 et 4/9 détections sur cette période. La partie récente a déjà servi à la conception de ces études, elle ne constitue pas un test indépendant vierge. Les résultats décrivent des signaux journaliers à la clôture, sans simulation du portefeuille, des frais ou du run de 23 h 55.
- Après l'export Java actualisé `TrendTimingExportTest` et le téléchargement des deux séries de référence du [benchmark externe](etude-timing-trend-externe.md), lancer `python -m tools.research.trend_dual_sma` puis `python -m unittest tools.research.test_trend_dual_sma`. [Programme](../../tools/research/trend_dual_sma.py) et [tests](../../tools/research/test_trend_dual_sma.py). Parité avec Java vérifiée pour les 16 réglages symétriques par actif à 1,25 ATR, et invariance des signaux retenus lors du retrait des 365 derniers jours.
- Fichiers `target/trend-timing/dual-sma-*.csv`. `grid` donne tous les scores, `comparison` les sélections et variantes de contrôle, `matched` les 35 pivots récents côte à côte, `wicks` les confirmations d'extrêmes, `pivots` les événements des deux sources et `summary` les périodes entières. Dans le code de méthode, la première période et la première lettre concernent le Bull (C clôture, H haut), les secondes le Bear (C clôture, L bas). `F1` désigne le premier franchissement, sans délai supplémentaire.
