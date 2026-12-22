---
statut: journal
sujet: Force de la tendance avant une attaque, dégradation et pression de retournement
modifié_le: 2026-12-22
---
# La force avant l'attaque aide-t-elle à dater les retournements ?

**Après la mèche, la mémoire ne change aucune des dates de première bascule durable sur les 35 mouvements récents.** Le seuil de prix du [benchmark précédent](etude-alertes-meches-trend.md) et celui qui combine force antérieure, dégradation et pression donnent tous deux 12 détections précoces et 46 régimes courts. Un essai complémentaire dès le franchissement de la SMA gagne une détection sur BTC par rapport au même essai sans mémoire. Ce gain dépend de l'échelle des pivots. Sur ETH, agir aussi tôt multiplie les régimes courts.

## Comparaison par actif

Chaque case donne les **détections précoces puis les régimes courts**. Plus de détections et moins de régimes courts sont préférables. Il y a 11 mouvements BTC, 9 ETH et 15 PAXG.

| Méthode | BTC | ETH | PAXG | Ensemble |
|---|---:|---:|---:|---:|
| Trend Mix Java par défaut | 1 / 7 | 0 / 7 | 1 / 7 | 2 / 21 |
| [SMA 50/30 du premier essai](etude-sma-bull-bear-meches.md) | 5 / 19 | 0 / 5 | 5 / 13 | 10 / 37 |
| Mèche immédiate aux périodes retenues | 5 / 19 | 1 / 19 | 7 / 14 | 13 / 52 |
| Délai adaptatif précédent R5 | 5 / 17 | 0 / 17 | 6 / 14 | 11 / 48 |
| Seuil adaptatif précédent D5 | 5 / 17 | 1 / 15 | 6 / 14 | 12 / 46 |
| Demi-bande fixe après mèche | 5 / 17 | 1 / 11 | 6 / 14 | 12 / 42 |
| Trois composantes, délai à 10 jours d'historique | 5 / 17 | 0 / 17 | 6 / 14 | 11 / 48 |
| Trois composantes, seuil à 10 jours d'historique | 5 / 17 | 1 / 15 | 6 / 14 | 12 / 46 |
| Trois composantes, règle sélectionnée par actif | 5 / 17 | 1 / 15 | 6 / 14 | 12 / 46 |
| Dès la SMA, force actuelle et pression | 5 / 20 | 1 / 35 | 7 / 17 | 13 / 72 |
| Dès la SMA, trois composantes | 6 / 20 | 1 / 37 | 7 / 17 | 14 / 74 |

Le Mix utilise la SMA 100 et la mèche basse. Le premier essai 50/30 utilisait la mèche basse sur BTC, les clôtures seules sur ETH et la mèche haute sur PAXG. Les essais suivants conservent les réglages du dernier benchmark, avec BTC 50/30 mèche basse, ETH 50/30 deux mèches et PAXG 30/30 mèche haute. L'ordre des périodes est Bull puis Bear. La régression et sa priorité restent identiques.

### Retard et temps à contresens

Médianes des délais en jours après le pivot, sur les nouvelles bascules durables uniquement. Les mouvements manqués et les directions installées depuis longtemps ne contribuent pas à ces médianes. Entre parenthèses figure le nombre de bascules retenues par sens.

| Actif | Méthode | Bull | Bear | Jours à contresens |
|---|---|---:|---:|---:|
| BTC | Mix | 16,5 (4) | 22 (5) | 38,02 % |
| BTC | D5 précédent | 13 (4) | 11 (6) | 35,16 % |
| BTC | Seuil avec mémoire | 13 (4) | 11 (6) | 35,04 % |
| BTC | Dès la SMA avec mémoire | 13 (4) | 6 (6) | 34,80 % |
| ETH | Mix | 25 (3) | 47 (5) | 46,14 % |
| ETH | D5 précédent | 22,5 (4) | 22 (5) | 32,19 % |
| ETH | Seuil avec mémoire | 22,5 (4) | 22 (5) | 32,19 % |
| ETH | Dès la SMA avec mémoire | 19 (4) | 24 (5) | 31,95 % |
| PAXG | Mix | 16 (2) | 18 (1) | 24,15 % |
| PAXG | D5 précédent | 11 (5) | 14 (3) | 32,32 % |
| PAXG | Seuil avec mémoire | 11 (5) | 14 (3) | 32,32 % |
| PAXG | Dès la SMA avec mémoire | 8,5 (6) | 14 (3) | 26,49 % |

**BTC.** Sur les 11 mouvements, le seuil après mèche avec mémoire ne modifie qu'un jour de régime par rapport à D5. En intervenant dès la SMA, le délai Bear passe de 7 à 6 jours par rapport au même déclencheur sans mémoire. La baisse médiane déjà subie passe de 10,66 % à 10,05 %. Les jours à contresens augmentent de 34,33 % à 34,80 %.

- Après le sommet du 28 juillet 2024, la force passe de 0,562 à 0,371. Le 2 août, la dégradation vaut 0,173 et la pression 0,401. La clôture dépasse la SMA de 0,498 ATR vers le bas pour un seuil de 0,454 ATR. Le signal arrive à J+5 après 46,5 % de la baisse. Sans mémoire, la bascule à J+6 a déjà laissé passer 52,2 % du mouvement. Ce jour explique l'unique détection gagnée.
- Après le creux du 5 février 2026, le premier retour Bull durable intervient à J+64 contre J+39 sans mémoire. La modification des sorties Bear peut donc aussi retarder une reprise Bull durable. Le délai médian Bull, identique dans les deux essais, masque cette différence.

**ETH.** À seuil adaptatif après mèche, retirer la dégradation tout en conservant la force antérieure et la pression donne toujours 1/9, avec 13 régimes courts au lieu de 15. Retirer la pression donne 0/9 et 11 régimes courts. La demi-bande fixe conserve 1/9 avec 11 régimes courts et 30,97 % des jours à contresens. Les clôtures seules donnent 0/9 avec 5 régimes courts et 31,46 % des jours à contresens.

**PAXG.** Le seuil après mèche produit exactement la même direction chaque jour avec ou sans mémoire. En intervenant dès la SMA, l'ajout de mémoire conserve 7/15 et 17 régimes courts et réduit les jours à contresens de 27,07 % à 26,49 %. La mèche immédiate donne 7/15 pour 14 régimes courts et 29,75 % de jours à contresens. Le Mix reste le moins souvent à contresens. Les délais Bear reposent sur très peu de signaux.

## Mesures et décisions

Une attaque commence avec la première clôture de la série consécutive du côté opposé de la SMA qui précède l'alerte, ou le jour de la mèche si elle arrive en premier. La force antérieure est figée pour l'alerte. La tendance protégée est le sous-régime SMA. Pour évaluer un passage Bear on utilise sa SMA Bear et réciproquement pour Bull.

- **Trend Strength.** La mesure journalière est la moyenne du score de régression orienté selon la tendance en place divisé par 0,6 et de l'écart de clôture à la SMA orienté dans le même sens divisé par 2,5 ATR. Chaque terme est borné entre 0 et 1. S est la moyenne sur 5 jours comme précédemment. B est la moyenne des n mesures journalières précédant l'attaque, dans la limite du régime SMA en place. Le soutien combiné F vaut (B + S) / 2.
- **Trend Decay.** D mesure la perte de force ramenée à cinq jours. D = borne entre 0 et 1 de 5 × (B − S) / (âge de l'attaque + (n + 1) / 2). L'âge vaut zéro au début de l'attaque. Cette normalisation utilise la distance du jour au centre de la fenêtre antérieure. Si aucune journée du régime ne précède l'attaque, F = S et D = 0. Cela concerne deux alertes ETH sur 18 dans l'essai principal.
- **Reversal Pressure.** P reprend le [score adverse](etude-confirmation-adaptative-trend.md), avec 40 % de régression rapide, 35 % d'efficacité directionnelle signée et 25 % de cassure Donchian contraire. Ce score ne représente pas une probabilité.
- La résistance résiduelle vaut (1 − D) × (1 − P). Le seuil en ATR vaut 1,25 × (0,5 + 0,5 F) × résistance. Le délai alternatif vaut 1 + arrondi de 4 × F × résistance. Les deux règles réévaluent le seuil ou le délai à chaque clôture. Sans force antérieure et avec D = 0, elles reproduisent D5 et R5 jour par jour.
- Après une mèche, la confirmation commence le lendemain. Retour à la SMA, expiration du seuil à cinq jours et priorité des clôtures au-delà de 1,25 ATR suivent l'essai précédent. Une variante rapide permet une confirmation le jour de la mèche si D + P atteint 1 et si la clôture franchit le seuil calculé.
- Le seuil à dix jours d'historique génère 39 alertes. Pour 34, la première clôture adverse précède déjà la mèche. Parmi les 33 bascules confirmées, 31 arrivent dès le lendemain. Sur BTC, 9/10 tiennent sept jours, sur ETH 8/16 et sur PAXG 7/7.
- L'essai complémentaire dès la SMA a été ajouté après observation des résultats sur mèches. Dans les seules directions activées par actif, il teste chaque clôture adverse sur le seuil intérieur sans exiger la mèche. Les autres directions gardent la bande externe habituelle. Les contrôles emploient le même déclenchement avec force actuelle seule et pression, ou avec une demi-bande fixe.

## Sélection et contrôles

Neuf variantes complètes par actif croisent 5, 10 ou 20 jours d'historique avec délai, seuil de prix ou confirmation rapide. Le [protocole externe](etude-timing-trend-externe.md) classe sur les mouvements confirmés fin 2023 par F2, puis par moins de jours à contresens et moins de bascules. BTC et PAXG retiennent le délai avec les trois horizons à égalité, départagés par l'ordre des libellés, soit 10 jours. ETH retient la règle rapide sur 5 jours. Les périodes et directions des mèches viennent d'études ayant déjà consulté les données récentes.

Sur les 35 mouvements complets récents, une détection précoce doit basculer entre J−7 et J+14 autour du pivot, tenir sept jours dans le mouvement et laisser au moins la moitié du trajet net disponible. Un régime court est un segment de moins de 30 jours entre deux inversions. Les données journalières du 1er janvier 2021 au 23 septembre 2026 et les deux sources externes sont celles du précédent benchmark. Les seuils de pivots Coin Metrics sont de 20 % sur BTC, 25 % sur ETH et 6 % sur PAXG.

- Yahoo Finance retrouve les mêmes nombres de détections pour les trois composantes après mèche et dès la SMA. Sur BTC, le délai Bear dès la SMA avec mémoire atteint 9,5 jours selon Yahoo contre 6 jours selon Coin Metrics.
- En déplaçant les seuils de pivots de ±20 %, sur BTC la règle dès la SMA avec ou sans mémoire donne dans les deux cas 5/13 à 16 % et 5/7 à 24 %. La détection supplémentaire au seuil de 20 % est fragile.
- Les scores indiquent une qualité de datation sur un échantillon limité déjà exploré. Aucun rendement, frais ou ordre simulé. Aucun changement de production.

## Reproduction

Après le [benchmark des alertes](etude-alertes-meches-trend.md), exécuter `python -m tools.research.trend_decay` puis `python -m unittest discover -s tools/research -p "test_trend*.py"`. Le [programme](../../tools/research/trend_decay.py) et les [tests](../../tools/research/test_trend_decay.py) contrôlent le Mix Java, les témoins, le repli sans historique, la priorité des franchissements et la stabilité des signaux en retirant 365 jours.

Fichiers `target/trend-timing/decay-*.csv`. `comparison` contient les comparaisons par rôle, `scores` toutes les variantes, `matched` les 35 pivots, `alerts` les alertes sur mèches, `early` les évaluations à la traversée de la SMA et `sensitivity` les seuils alternatifs. `primary` désigne R5, `distance` D5, `full` le nouveau seuil 10 jours, `time` le nouveau délai, `selected` le choix par actif et `early_full` l'essai dès la SMA. `noMemory` retire B du soutien F mais conserve D, tandis que `current` retire les deux effets du passé.
