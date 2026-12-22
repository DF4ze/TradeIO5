---
statut: journal
sujet: Rejeu complet Rainbow, force de la Trend et coût économique des ventes Bull vers Bear
modifié_le: 2026-12-22
---
# Quel est le coût économique d'une mauvaise sortie Rainbow ?

Étude hors ligne du 22 décembre 2026. **Les sept sorties du wallet BTC + ETH suivies d'un retour Bull en moins de 30 jours laissent toutes le wallet en retrait à 60 jours sur la période récente.** La combinaison exploratoire BTC SMA 75 et ETH SMA 100 à bande élargie avec rachat modulé sur ETH réduit ces épisodes à trois, mais retarde deux détections de grande baisse sur ETH. La modulation des rachats seule préserve les dates du Mix et ne supprime aucun de ces sept épisodes.

Les pourcentages de gain sont cumulés, nets des coûts modélisés, sans annualisation. Le drawdown maximal est donné en amplitude positive. Tous les tableaux de la période récente vont du 1er janvier 2024 au 23 septembre 2026, sauf mention contraire. Aucun réglage appliqué en production.

## Le wallet BTC + ETH

Deux liens de base 1 USDC, capital initial de 2 000 USDC, BTC servi en premier. La colonne « sorties défavorables » compte les ventes de switch exécutées dont l'omission à elle seule augmente la valeur à J+60. La dernière colonne additionne les écarts négatifs en valeur absolue. Ces scénarios se chevauchent, leur somme est un indicateur de coût et ne représente pas un gain récupérable en supprimant toutes les ventes.

| Plateforme et scénario | Gain | Drawdown | Régimes courts | Sorties défavorables / exécutées | Coût brut à 60 j |
|---|---:|---:|---:|---:|---:|
| One Trading · Mix actuel | 35,86 % | 7,85 % | 15 | 9/16 | 189,97 USDC |
| Moduler les ordres ordinaires | 29,65 % | 9,78 % | 15 | 9/16 | 203,36 |
| Moduler les ventes de switch seules | 35,84 % | 8,33 % | 15 | 7/15 | 134,98 |
| Moduler les deux ordres de switch | 42,27 % | 8,70 % | 15 | 7/15 | 102,06 |
| Moduler le rachat seul | 43,02 % | 7,69 % | 15 | 9/16 | 146,34 |
| BTC 75 et ETH bande 1,75, rachat fixe | 41,60 % | 7,43 % | 8 | 6/14 | 130,01 |
| **BTC 75 et ETH bande 1,75, rachat modulé ETH** | **43,09 %** | **7,43 %** | **8** | **6/14** | **118,74** |
| Même combinaison, rachats modulés sur les deux actifs | 47,53 % | 8,20 % | 8 | 6/13 | 140,90 |
| Revolut X · Mix actuel | 36,22 % | 7,34 % | 15 | 9/16 | 193,01 |
| Moduler les ordres ordinaires | 29,70 % | 9,57 % | 15 | 9/16 | 197,40 |
| Moduler les ventes de switch seules | 35,62 % | 7,93 % | 15 | 8/16 | 144,54 |
| Moduler les deux ordres de switch | 42,44 % | 8,66 % | 15 | 8/16 | 111,71 |
| Moduler le rachat seul | 42,83 % | 7,70 % | 15 | 9/16 | 168,12 |
| BTC 75 et ETH bande 1,75, rachat fixe | 41,56 % | 7,18 % | 8 | 6/14 | 143,62 |
| **BTC 75 et ETH bande 1,75, rachat modulé ETH** | **43,42 %** | **7,18 %** | **8** | **6/14** | **130,96** |
| Même combinaison, rachats modulés sur les deux actifs | 47,57 % | 8,27 % | 8 | 6/13 | 152,34 |

Un régime court est un intervalle complet de moins de 30 jours entre deux inversions, Bull ou Bear, compté par actif. Les changements de jeu passent de 34 à 30 pour la combinaison en gras. L'exposition moyenne baisse de 13,29 % à 12,80 % sur One Trading et de 13,01 % à 12,57 % sur Revolut X. Sur One Trading, la valeur finale passe de 2 717,13 à environ 2 862 USDC. Le bag final contient néanmoins moins de BTC (0,000972 contre 0,001515) et plus d'ETH (0,1723 contre 0,1365).

### Quel prix pour les faux départs Bear ?

On distingue le retour Bull rapide, la vente qui coûte à 60 jours et la protection contre une baisse transitoire. Une vente peut coûter à 60 jours mais avoir réduit le drawdown en cours de route.

| Mesure | One Trading Mix → combinaison en gras | Revolut X Mix → combinaison en gras |
|---|---:|---:|
| Ventes suivies d'un retour Bull sous 30 j | 7 → 3 | 7 → 3 |
| Coût de ces seuls épisodes à J+60 | 172,36 → 76,04 USDC | 175,69 → 84,18 USDC |
| Ventes défavorables à J+30 / J+60 / J+90 | 7 / 9 / 9 → 5 / 6 / 6 | 7 / 9 / 9 → 5 / 6 / 6 |
| Coût brut des ventes défavorables à J+30 | 178,19 → 115,84 USDC | 179,80 → 120,16 USDC |
| Coût brut des ventes défavorables à J+90 | 187,27 → 121,16 USDC | 186,04 → 131,40 USDC |
| Somme des avantages positifs à J+60 | 334,86 → 322,12 USDC | 332,31 → 320,51 USDC |
| Ventes défavorables à 60 j avec moins de 1 point de drawdown évité | 8 → 5 | 8 → 4 |
| Retour à 90 % de la quantité initiale sous 90 j | 13/16 → 12/14 | 13/16 → 12/14 |

Trois exemples du **Mix actuel**, wallet One Trading partagé, montrent pourquoi il faut mesurer à la fois la valeur et la quantité.

- **BTC, 25 septembre 2025.** Produit net 482,68 USDC, retour Bull au bout de 6 jours et reconstitution de 90 % du bag le même jour. Le portefeuille reste pourtant inférieur de 57,29 USDC à J+60 au scénario sans cette vente. Avec la SMA 75, le jeu Bear est resté en place depuis le 29 août. Il n'y a pas de nouvelle liquidation le 25 septembre.
- **BTC, 10 octobre 2025.** Produit net 296,49 USDC, 194 jours en Bear. La vente protège 2,99 points de drawdown sur 60 jours et ajoute 52,75 USDC à J+60. Reconstitution à 90 % après 163 jours.
- **ETH, 12 octobre 2024.** Produit net 370,09 USDC. Retour Bull après 26 jours et 183 jours pour retrouver 90 % du bag. À J+60 la vente coûte 53,30 USDC malgré 1,04 point de drawdown évité. À l'inverse, celle du 27 janvier 2025 apporte 155,03 USDC à J+60 et protège 7,62 points.

## Actifs isolés

Chaque actif démarre ici avec 1 000 USDC. Le capital disponible et la bande d'exposition ne sont plus partagés. Ces lignes ne s'additionnent pas pour former le portefeuille.

| Actif et plateforme | Variante | Gain Mix → variante | Drawdown Mix → variante | Régimes courts | Sorties défavorables à 60 j |
|---|---|---:|---:|---:|---:|
| BTC One Trading | SMA 75, rachat actuel | 18,32 → 22,21 % | 6,44 → 6,41 % | 8 → 5 | 6/9 → 5/9 |
| BTC Revolut X | Idem | 20,05 → 23,71 % | 5,95 → 6,34 % | 8 → 5 | 6/9 → 5/9 |
| ETH One Trading | SMA 100, 1,75 ATR, rachat modulé | 36,21 → 44,42 % | 8,28 → 7,48 % | 7 → 3 | 3/7 → 1/5 |
| ETH Revolut X | Idem | 34,98 → 43,81 % | 8,39 → 7,53 % | 7 → 3 | 3/7 → 1/5 |
| PAXG Kraken | Modulation ordinaire seule | 10,33 → 12,09 % | 2,85 → 3,47 % | 8 → 8 | Aucune option de liquidation |
| PAXG Kraken | SMA 75 seule | 10,33 → 12,75 % | 2,85 → 3,03 % | 8 → 7 | Aucune option de liquidation |

Sur BTC isolé, le coût des sorties défavorables à J+60 baisse de 65,80 à 42,72 USDC sur One Trading et de 68,17 à 48,34 sur Revolut X. Sur ETH il baisse de 85,69 à 65,79 et de 83,63 à 66,72. Le seul épisode ETH défavorable restant pèse encore lourd. Sur PAXG, le coût du chemin estimé est important. La SMA 75 améliore le gain sur les huit dates de départ testées mais dégrade le drawdown sur sept.

## Grandes baisses et retard

Pivots rétrospectifs [Coin Metrics et Yahoo Finance du protocole externe](etude-timing-trend-externe.md). Seuil de 35 % sur BTC et 45 % sur ETH. Premier jeu Bear qui tient sept jours pendant la baisse. La première vente effectivement exécutée peut survenir avant ou après, selon le bag, les seuils et les inversions brèves.

| Sommet Coin Metrics | Baisse jusqu'au creux | Mix actuel | Variante par actif | Baisse restante Mix → variante |
|---|---:|---:|---:|---:|
| BTC 06/10/2025 | −53,1 % | J+4 | J+4 | 83,3 → 83,3 % |
| ETH 11/03/2024 | −45,5 % | J+47 | J+47 | 55,7 → 55,7 % |
| ETH 06/12/2024 | −63,3 % | J+52 | J+58 | 66,8 → 54,0 % |
| ETH 22/08/2025 | −67,6 % | J+49 | J+61 | 70,5 → 68,4 % |

Yahoo donne les mêmes délais sur les quatre mouvements. Sur la première baisse ETH, le portefeuille isolé démarre sans bag et n'a rien à vendre à J+47. Sur celle de décembre 2024, le Mix vend dès J+38, avec un retour Bull deux jours plus tard puis une nouvelle vente à J+52. La bande élargie attend J+58. Avec une SMA 75 sur ETH, les trois bascules Bear durables arrivent à J+33, J+38 et J+34 mais il reste sept régimes courts et trois ventes défavorables sur One Trading, contre trois et une avec la bande élargie. Sur BTC, une seule baisse majeure est disponible dans la période, ce qui ne suffit pas à valider la sécurité des sorties.

### Garder la rapidité du Mix sur ETH

En conservant les dates du Mix sur ETH et en modulant uniquement son rachat, avec BTC en SMA 75 (`S75:Rebuy`), le nombre de ventes suivies d'un retour Bull rapide passe de sept à cinq. Leur coût à J+60 tombe à 82,96 USDC sur One Trading et à 87,10 sur Revolut X. C'est proche des 76,04 et 84,18 obtenus avec la bande large. En revanche, le drawdown maximal monte à 8,46 % et 8,19 % pour des gains de 41,12 % et 41,64 %. Le choix de la bande ETH doit donc tenir compte du retard tolérable sur une grande baisse.

## Que vaut la force du signal ?

Le score n'est pas une probabilité. Sur BTC isolé One Trading, la règle de vente proportionnelle aurait vendu 99,98 % le 25 septembre 2025, puis seulement 48,87 % le 10 octobre. La force estimée peut donc être très élevée sur un faux départ et faible juste avant une baisse durable.

- Exiger une forte pression baissière pour liquider (`ExitOnlyStrong`) ramène les ventes défavorables de neuf à quatre, sur dix ventes exécutées. Le drawdown du portefeuille atteint 10,69 % et 10,60 % sur les deux plateformes. En supprimant les ventes de switch (`NoExit`), il monte à 19,37 % et 18,99 %.
- Moduler uniquement le rachat du Mix fait mieux en valeur finale que racheter systématiquement 30 % du cash sur les huit départs, sur les deux plateformes. Le rachat fixe de 30 % donne +41,41 % et +41,14 % sur la période récente. Avec le rachat modulé, les sept allers-retours rapides coûtent encore 141,41 et 163,16 USDC à 60 jours.
- Sur cette grille, la force est donc plus utile pour reconstituer le bag. La fréquence des fausses liquidations se traite en priorité dans la décision de bascule. Conserver la vente totale une fois le Bear confirmé reste la piste à privilégier pour la suite.

## Sélection et robustesse

La sélection initiale utilise uniquement 2021–2023. Par actif, en moyenne simple sur les places disponibles, elle exclut les méthodes qui augmentent les régimes courts, perdent plus d'un point de gain ou dégradent le drawdown de plus d'un point face au Mix. Elle minimise ensuite le coût brut à J+60, puis privilégie le gain et le drawdown.

Elle retient le Mix sur BTC, la modulation des deux ordres de switch sur ETH et la bande large avec modulation sur PAXG. Sur 2024–2026, la sélection BTC + ETH produit +38,13 % et +38,46 %, mais les drawdowns atteignent 8,88 % et 8,40 %. PAXG tombe à +6,45 % avec 3,38 % de drawdown. **Cette sélection ne valide donc pas une amélioration générale du risque.** Les combinaisons par actif et les tests de rachat complémentaires ont été étudiés après consultation de la période récente. Ils restent exploratoires.

Pour la combinaison `S75:SlowRebuy`, BTC garde le rachat fixe de 20 % et ETH module le sien. Les deux conservent la vente totale et les ordres Rainbow ordinaires.

- Sur les huit départs du 01/01/2021, 01/01/2022, 01/01/2023, 01/10/2023, 01/01/2024, 01/04/2024, 01/07/2024 et 01/01/2025, arrêtés au 23/09/2026, la valeur finale dépasse le Mix huit fois sur chaque place. Le drawdown est égal ou inférieur huit fois sur One Trading et six fois sur Revolut X. Les fenêtres se recouvrent.
- En continu depuis 2021, One Trading passe de +61,32 % à +75,09 % et de 11,78 % à 10,18 % de drawdown. Revolut X passe de +63,41 % à +74,98 % et de 11,31 % à 10,01 %.
- Pour les départs du 01/01/2024 avec 1 000, 2 000 et 4 000 USDC sur le wallet partagé, la valeur finale est supérieure et le drawdown inférieur sur les deux places. Le coût vente par vente est mesuré au budget central.

Avant tout changement réel, figer les candidats et vérifier les prochaines données inédites, en particulier le délai de sortie ETH, la profondeur des chutes manquées et la quantité conservée après un rebond. Le dernier jour commun disponible est le 23 septembre 2026.

## Protocole reproductible

### Réglages figés

Les six jeux proviennent d'une lecture locale de `rainbow_preset`. Le fichier `presets.csv` conserve les seuils, délais, multiplicateurs, règles ATH, Moon et réentrées. Les SMA de Trend sont indépendantes des SMA internes au Rainbow.

| Actif | Bull, SMA / ATR | Bear, SMA / ATR | Vente au switch et attente | Rachat Bull |
|---|---|---|---|---|
| BTC | 15 révision 2, 36 / 14 | 16 révision 3, 36 / 14 | Totale, 10 jours | 20 % |
| ETH | 17 révision 1, 26 / 14 | 18 révision 2, 26 / 14 | Totale, 30 jours | 20 % |
| PAXG | 5 révision 1, 40 / 30 | 6 révision 1, 24 / 14 | Désactivée | 0 % |

Les bougies journalières clôturées alimentent le moteur. Six mois préparent la machine de signaux, avec l'historique des indicateurs. Départ entièrement en cash sans apport ultérieur, base 1 USDC par lien, bag 100 %, exposition 0–30 %, puissance 1, biais 0, marge de 15 sur One Trading et Kraken, 25 sur Revolut X. Pas de surcouche macro supplémentaire. Le rejeu ne reproduit ni les soldes réels ni les exécutions de 23 h 55.

`OrderReplay` applique les routes, les minimums et les arrondis. Les coûts tout compris issus des mesures locales sont modélisés en frais fixes proportionnels par jambe. Sur One Trading, 0,035017 % pour BTC et 0,035241 % pour ETH, minimum de 10 USDC. Sur Revolut X, 0,186131 % et 0,158278 %, minimum de 0,10 USDC. Le lien PAXG isolé sur Kraken est simulé via BTC, avec conversion des prix journaliers et 0,863939 % par jambe, soit une approximation de 1,727878 % par trajet. Le risque d'écart aux prix réellement exécutables est particulièrement important sur ce lien.

### Variantes

- Mix de référence, régressions 14/30/60, échelle 400, hystérésis 0,30/0,10, confirmation 10 jours, SMA 100 et bande 1,25 ATR(5), mèche basse activée et haute désactivée. `Close` retire la mèche, `Slow`, `Fast` et `Early` règlent la bande à 1,75, 0,75 et 0,50 ATR. `S75` et `S50` modifient la période SMA de Trend. `Confirm5` réduit la confirmation à cinq jours.
- Le score signé s entre −1 et +1 garde le Mix original comme référence commune. La [force avant attaque](etude-force-avant-attaque.md) utilise jusqu'à dix jours du régime précédent. En cas d'attaque à la clôture sous la SMA 30 en Bull ou au-dessus de la SMA 50 en Bear (30 pour PAXG), la résistance vaut (0,5 + 0,5 × force moyenne) × (1 − déclin) × (1 − pression). Le score prend le signe opposé au régime précédent, avec une amplitude de (1 − résistance) multipliée par la distance à la SMA divisée par 1,25 ATR(5), ce dernier facteur plafonné à 1. Sinon, le régime précédent donne le signe de la force courante.
- `_Orders` multiplie les achats ordinaires par 1 + 0,5s et les ventes par 1 − 0,5s en préservant la réserve Moon et son stop. `Exit` module la part vendable à 40 % + 60 % × borne(−s / 0,75, 0, 1). `Rebuy` module les 20 % du cash par 1 + 0,5s, soit 10 à 30 % avant limites. `_Switch` combine vente et rachat modulés. `_Both` ajoute les ordres ordinaires. Dans les noms composés, BTC précède ETH.
- L'intégration proposée utilise la modulation du seul rachat de switch comme option Rainbow et garde la confirmation du régime dans le preset Trend. [Types de presets Trend et rattachement au Rainbow](etude-types-presets-trend.md)
- Témoins supplémentaires avec vente de 70 %, vente inversée, vente conditionnée à s ≤ −0,50, aucune vente de switch, rachat inversé et rachats fixes de 10, 15, 25 ou 30 %. Les contraintes habituelles de `SizingCore` restent appliquées.

### Coût économique d'une vente

À chaque vente de switch exécutée étudiée, un second rejeu annule uniquement la quantité vendable de cet ordre. Il garde l'état virtuel Rainbow, le changement de jeu, les délais et les règles de rachat. Les ordres futurs peuvent changer car le cash et les quantités diffèrent. On contrôle l'identité du portefeuille la veille et la quantité le jour de l'ordre supprimé.

À 30, 60 et 90 jours, l'avantage en USDC est la valeur du wallet avec la vente moins celle du wallet sans cette vente. Un chiffre négatif mesure le manque à gagner. Le drawdown évité est le drawdown sans vente moins celui avec vente sur la fenêtre, à partir de la valeur commune avant effet de la vente. Le délai de reconstitution s'arrête dès que la quantité retrouve 90 % de celle détenue juste avant la vente, quelle que soit sa valeur. Une case vide indique une observation indisponible. Dans `all-runs.csv`, ne lire les coûts à un horizon donné que si le nombre de comparaisons correspondant est positif.

### Exécution et contrôles

1. Préparer les exports de [l'étude de timing](etude-timing-trend-externe.md) sous `target/trend-timing`. Dans un répertoire `target/rainbow-economic` neuf, placer le cliché `presets.csv` dans l'ordre de la requête [SQL](../../tools/research/rainbow_economic_inputs.sql).
2. Depuis la racine, exécuter `python -m tools.research.rainbow_economic_setup`. Une copie temporaire de test de `MultiLinkReplayEngine` intercepte la demande juste avant le dimensionnement. Les classes de production restent intactes.
3. Pour chaque étape dans l'ordre `grid`, `detail`, `checks`, `rebuy`, `dates`, `wallet`, exécuter la classe `RainbowEconomicTest` via `test-class:tradeio-5`, puis `python -m tools.research.rainbow_economic <étape>`. Chaque étape prépare la suivante, la dernière consolide les exports.
4. Supprimer les deux sources de test générées avec `python -m tools.research.rainbow_economic_setup --clean`. Le [gabarit Java](../../tools/research/RainbowEconomicTest.java.in), la [préparation](../../tools/research/rainbow_economic_setup.py), l'[analyse](../../tools/research/rainbow_economic.py) et les [tests](../../tools/research/test_rainbow_economic.py) restent dans le dépôt.

Les six passages Java et les 42 tests Python ont réussi. Pour le Mix de référence, la comparaison avec le moteur original vérifie le cash, les quantités et la valeur du wallet chaque jour. Les lots redondants sont contrôlés puis dédupliqués. Au total, 1 185 scénarios distincts et 3 457 omissions de ventes observables à 30 jours, dont 3 449 à 60 jours. Ces observations répètent les mêmes marchés et n'ont pas valeur d'échantillons indépendants.

Les fichiers `synthese.csv` et `ventes.csv` présentent la période récente au budget central. `all-runs.csv` et `all-exits.csv` étendent la comparaison à l'ensemble des essais et ventes évaluées. `timing.csv` distingue le premier Bear durable et la première vente sur chaque baisse externe, avec la fraction de baisse restante calculée en points de prix entre sommet et creux.
