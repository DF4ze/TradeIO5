---
statut: journal
sujet: Confirmation adaptative du Trend Mix et de la SMA par actif
modifié_le: 2026-12-22
---
# Confirmation adaptative et moment des bascules

Étude du 22 décembre 2026, hors ligne, avec le Trend Mix par défaut du dépôt. Les deux objectifs sont de détecter les changements assez tôt dans le mouvement et de limiter les bascules rapidement annulées. Aucun changement de preset ou d’ordre. Aucune simulation de rendement.

**Résultat principal.** Réduire uniquement la confirmation des régressions laisse 2 détections précoces sur 35. En adaptant la confirmation directement sur la SMA et en sélectionnant aussi sa période et sa largeur par actif, on en obtient 8. Un délai fixe de deux jours sur ces mêmes bandes en obtient 9, avec 45 régimes courts contre 35 pour la version adaptative et 21 pour le Mix. La largeur et la période de la SMA comptent davantage pour le timing dans cet essai.

## D’où viennent les bascules ?

Sur les mouvements récents, la SMA déclenche directement 33 bascules sur 42 (78,6 %). Une autre vient du retour à son régime après neutralisation de la régression, sans nouveau franchissement. Un passage simultané où la régression a priorité est attribué à celle-ci.

| Actif | Franchissement SMA | Dont mèche seule | Repli sur la SMA | Régression | Total |
|---|---:|---:|---:|---:|---:|
| BTC | 13 | 5 | 0 | 2 | 15 |
| ETH | 9 | 4 | 1 | 5 | 15 |
| PAXG | 11 | 4 | 0 | 1 | 12 |
| Ensemble | 33 | 13 | 1 | 8 | 42 |

Sur toute la période 2021–2026, 65 franchissements directs, 3 replis et 20 bascules par régression donnent 88 changements. L’hypothèse des 80 % est donc un bon ordre de grandeur pour les deux mécanismes liés à la SMA. Les franchissements incluent les mèches basses qui passent sous la bande avant une clôture au-dessus de celle-ci.

## Comparaison par actif sur les mouvements complets à partir de 2024

Même [protocole externe, dates et définition des pivots](etude-timing-trend-externe.md) que dans le premier benchmark. Les candidats sont classés séparément sur 2021–2023. Sur chaque ligne ci-dessous, la sélection par actif est ensuite figée. Une détection précoce doit basculer entre J−7 et J+14, tenir sept jours dans le mouvement et intervenir au plus tard à la moitié du trajet net entre pivots. Un retour en moins de 30 jours compte comme régime court, y compris si un vrai mouvement a eu lieu. Les jours à contresens incluent aussi les rechutes après une bonne détection.

| Actif | Méthode | Précoces | Bascules | Régimes courts | Jours à contresens |
|---|---|---:|---:|---:|---:|
| BTC | Mix | 1/11 | 15 | 7 | 38,0 % |
| BTC | SMA 100, 0,5 ATR, asymétrique | 4/11 | 15 | 7 | 38,1 % |
| BTC | SMA 50, 0,5 ATR, adaptative 1–5 j | 5/11 | 25 | 14 | 34,0 % |
| BTC | Même SMA 50, fixe 2 j | 5/11 | 25 | 14 | 34,0 % |
| ETH | Mix | 0/9 | 15 | 7 | 46,1 % |
| ETH | SMA 100, 1,25 ATR, asymétrique | 0/9 | 13 | 5 | 47,3 % |
| ETH | SMA 75, 0,5 ATR, asymétrique | 0/9 | 21 | 11 | 39,3 % |
| ETH | Même SMA 75, fixe 2 j | 0/9 | 21 | 11 | 39,7 % |
| PAXG | Mix | 1/15 | 12 | 7 | 24,2 % |
| PAXG | SMA 100, 0,5 ATR, adaptative 1–10 j | 1/15 | 12 | 7 | 23,1 % |
| PAXG | SMA 50, 0,5 ATR, adaptative 1–5 j | 3/15 | 20 | 10 | 32,3 % |
| PAXG | Même SMA 50, fixe 2 j | 4/15 | 28 | 20 | 34,4 % |

Les séries [Coin Metrics](https://community-api.coinmetrics.io/v4/timeseries/asset-metrics?assets=btc,eth,paxg&metrics=PriceUSD&frequency=1d&start_time=2020-01-01&page_size=10000&format=csv) servent à la datation principale. Sur Yahoo Finance, les nombres de détections précoces de ces douze lignes sont identiques. Les jours à contresens peuvent différer, par exemple pour BTC de 33,85 % avec le Mix à 34,09 % avec la SMA 50 adaptative. Les deux agrégateurs sont susceptibles d’utiliser des marchés communs.

### Délai et prix

Médianes du retard et de la variation de cours au signal. Les fractions donnent le nombre de nouveaux signaux évaluables sur les mouvements de chaque sens. Les signaux déjà en place depuis plus de sept jours et les mouvements manqués restent hors médianes.

| Actif et candidat | Retour Bull | Passage Bear |
|---|---|---|
| BTC Mix | 16,5 j / +22,3 % (4/5) | 22 j / −10,1 % (5/6) |
| BTC SMA 50 adaptative | 13 j / +18,3 % (4/5) | 12,5 j / −11,1 % (6/6) |
| ETH Mix | 25 j / +23,9 % (3/4) | 47 j / −20,1 % (5/5) |
| ETH SMA 75 adaptative | 26 j / +17,1 % (2/4) | 34 j / −19,8 % (5/5) |
| PAXG Mix | 16 j / +7,4 % (2/7) | 18 j / −14,2 % (1/8) |
| PAXG SMA 50 adaptative | 14,5 j / +4,3 % (4/7) | 13 j / −7,4 % (1/8) |

- **BTC.** Pour limiter les allers-retours, privilégier en observation la SMA 100 à 0,5 ATR asymétrique. Sur les 9 pivots où les deux approches donnent un signal comparable, elle arrive plus tôt sur 6. Elle ne corrige pas le retard de 63 jours après le 17 décembre 2024. La SMA 50 le ramène à 13 jours, mais le prix est alors à −12,8 % contre −10,1 % au signal du Mix. Après le 10 mai 2026, la SMA 50 améliore les deux mesures, 12 jours à −8,1 % contre 22 jours à −13,3 %.
- **ETH.** Le passage Bear est souvent avancé, mais les baisses sont déjà largement engagées. Après le 11 mars 2024, la SMA 75 gagne 13 jours mais intervient à −22,4 % contre −20,1 %. Aucun avantage solide sur le critère prioritaire.
- **PAXG.** Le filtre adaptatif sur SMA 50 réduit les régimes courts de 20 à 10 par rapport à deux jours fixes. Le Mix préserve mieux le sens dominant. Deux des trois succès de la SMA 50 sont des reprises où le Mix était déjà Bull depuis longtemps. Les deux méthodes manquent six mouvements chacune. Une seule nouvelle bascule Bear comparable rend la médiane fragile.

## Isoler le rôle de la confirmation

| Famille, choix par actif | Détections précoces / 35 | Régimes courts |
|---|---:|---:|
| Trend Mix 14/30/60, confirmation 10, SMA 100 ± 1,25 ATR 5 | 2 | 21 |
| Confirmation de régression seule adaptée, même SMA | 2 | 23 |
| Confirmation de la SMA seule adaptée, mêmes bandes | 2 | 19 |
| SMA 100, choix de la largeur et du délai adaptatif | 5 | 19 |
| SMA 50/75/100, choix de la largeur et du délai adaptatif | 8 | 35 |
| Même période et largeur que la ligne précédente, confirmation 2 jours | 9 | 45 |
| Signaux rapides avec confirmation adaptative | 11 | 52 |
| Mêmes signaux rapides, meilleur délai fixe sur 2021–2023 | 13 | 65 |

Les signaux rapides retenus sont Supertrend 10 × 2 pour BTC, régression rapide filtrée par Kaufman à la hausse et Supertrend 10 × 3 à la baisse pour ETH, régression rapide filtrée par Kaufman pour PAXG. La confirmation adaptative tempère leur fréquence au prix de deux détections précoces. Aucune de ces comparaisons ne justifie seule une modification du live.

## Calcul causal

Chaque jour, d vaut +1 en Bull et −1 en Bear pour la direction à protéger. Pour la branche SMA, d est son propre régime précédent. Pour la régression du Mix et les autres candidats, d est la dernière direction appliquée. La fonction b limite son entrée entre 0 et 1.

- **Force S** = moyenne de b(d × score régression 14/30/60 / 0,6) et de b(d × distance clôture–SMA en ATR / 2,5).
- **Indice de retournement R** = 40 % × b(−d × score 7/14/30 / 0,5) + 35 % × b(−d × ER signé 10 jours / 0,5) + 25 % si Donchian 20 casse contre d. C’est une heuristique sur [0,1], sans calibration probabiliste.
- **Durée requise** = 1 + arrondi de (plafond − 1) × (0,5 + 0,5 S) × (1 − R). Plafond de 5, de 10 ou asymétrique (5 pour passer Bear, 10 pour passer Bull). Les poids et échelles sont des hypothèses exploratoires. La durée est réévaluée à chaque bougie, sans antidatage.
- **SMA**. Exiger N clôtures journalières consécutives dont la mèche basse franchit la bande basse ou dont la clôture dépasse la bande haute selon le sens demandé. Un retour dans la bande remet le compteur à zéro. Premier état initialisé au premier franchissement. Les bandes gardent ATR 5. La régression garde sa confirmation d’origine. Une bande mobile de largeur (0,25 + S) × (1 − R) ATR a aussi été testée sur SMA 100.
- **Régression**. Le compteur d’origine progresse tant que l’état brut diffère de l’état appliqué, y compris lors d’un passage par RANGE. Les simulations à 1, 3, 5 et 10 jours correspondent aux séries du calculateur Java, bougie par bougie. Le témoin à deux jours sur la SMA a été ajouté après observation des durées réalisées, hors sélection.

## Reproduction et limites

Après l’export et le téléchargement du [benchmark initial](etude-timing-trend-externe.md), exécuter depuis la racine du dépôt les modules [confirmation](../../tools/research/trend_adaptive.py) et [SMA](../../tools/research/trend_sma_adaptive.py) avec `python -m tools.research.trend_adaptive` puis `python -m tools.research.trend_sma_adaptive`. Tests Python via `python -m unittest tools.research.test_trend_adaptive tools.research.test_trend_timing`. L’exporteur Java est `TrendTimingExportTest` via le playbook.

Dans `target/trend-timing`, préfixes `adaptive-` pour le Mix et les signaux rapides, `sma-` pour la SMA 100 et `sma-length-` pour les périodes 50/75/100. Les fichiers `comparison` résument les deux périodes, `pairs` permettent la lecture par pivot récent, `decisions` montrent le compteur et les indices, `scores` contiennent les variantes. Dans les deux études SMA, Original = largeur 1,25 ATR, HalfATR = 0,5 ATR, absence de suffixe numérique = SMA 100. F1 applique le premier franchissement sans attente, F2 le deuxième. Le témoin de référence est Original_F1 dans ces séries et Mix_F10 dans la première étude.

Les choix utilisent le même F2 de détection précoce que le benchmark initial. Parmi 2021–2023, seuls les mouvements entièrement confirmés avant la coupure servent au classement. Les résultats récents ont déjà été consultés pour définir le protocole et ses extensions. Un contrôle sur de nouvelles dates reste nécessaire. Les jeux Bull/Bear, frais et décisions à 23 h 55 ne sont pas simulés.
