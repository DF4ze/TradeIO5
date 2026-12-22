---
statut: journal
sujet: Retour Bull après liquidation, rachat Rainbow et coût économique par actif
modifié_le: 2026-12-22
---
# Solidité du retour Bull après une liquidation

Étude hors ligne du 22 décembre 2026. **Le rebond en ATR et le temps écoulé n'ont pas suffi pour distinguer les bonnes reprises des rechutes.** La réduction du rachat BTC atténue le drawdown sur la plupart des dates de départ, avec un coût de rendement et sans réduction du nombre de rechutes récentes. Le filtre qui combine confirmation, temps, force et pression a bloqué tous les rachats exceptionnels du wallet sur les deux fenêtres principales.

Deux références historiques encadrent l'étude. Le [benchmark économique initial](etude-rainbow-cout-economique-trend.md) avait retenu BTC en SMA 75 et ETH avec une bande fixe de 1,75 ATR et rachat modulé. Le [benchmark ATR](etude-rainbow-bande-atr-adaptative.md) avait aussi retenu une option stable, avec BTC inchangé et ETH à 1,25 ATR vers Bear et 1,75 ATR vers Bull, et une option plus réactive avec les deux bandes adaptatives. Ces trois références et le Trend Mix sont rejoués.

## Wallet BTC + ETH, 2 000 USDC du 01/01/2024 au 23/09/2026

Les couples dans les trois colonnes de droite sont des montants en USDC pour One Trading / Revolut X. Les coûts à 60 jours sont mesurés en omettant chaque ordre étudié isolément. L'avantage des bons rachats est la somme des seuls écarts positifs. Les rechutes correspondent à une nouvelle période Bear dans les 14 jours suivant un rachat qui fait suite à une vente exécutée.

| Wallet et règle | Gain | Drawdown | Rechutes à 14 j | Coût des rachats | Avantage des rachats | Coût des ventes |
|---|---:|---:|---:|---:|---:|---:|
| Trend Mix | 35,86 / 36,22 % | 7,85 / 7,34 % | 6 / 6 | 167,30 / 169,17 | 393,54 / 381,09 | 189,97 / 193,01 |
| Benchmark économique | 43,09 / 43,42 % | 7,43 / 7,18 % | 4 / 4 | 138,82 / 145,09 | 439,39 / 425,17 | 118,74 / 130,96 |
| Bandes ATR adaptatives | 45,61 / 46,02 % | 7,03 / 6,78 % | 4 / 4 | 134,78 / 138,88 | 434,07 / 420,50 | 117,77 / 128,35 |
| Fixe asymétrique | 43,62 / 44,01 % | 7,43 / 7,18 % | 4 / 4 | 134,29 / 139,61 | 437,94 / 424,13 | 118,65 / 131,09 |
| Fixe asymétrique, trois clôtures Bull | 42,14 / 42,49 % | 5,71 / 5,21 % | 4 / 4 | 104,52 / 107,28 | 384,15 / 369,99 | 162,42 / 176,72 |
| Fixe asymétrique, rachat réduit selon le signal BTC seul | 40,15 / 41,21 % | 6,29 / 6,16 % | 4 / 4 | 109,07 / 108,51 | 356,55 / 353,19 | 151,91 / 156,75 |
| Fixe asymétrique, confirmation complète BTC et ETH | 24,74 / 26,09 % | 6,15 / 5,80 % | 0 / 0 | 0 / 0 | 0 / 0 | 278,80 / 278,55 |

Le coût négatif des rachats peut baisser alors que le coût des liquidations suivantes monte. Sur One Trading, attendre trois clôtures Bull ramène les rachats observés à 60 jours de 12 à 10 et les rachats défavorables de six à quatre. Les rechutes sous 14 jours restent quatre sur la période. Le nombre de bags reconstitués à 90 % en trois mois passe de 12 sur 14 à 11 sur 14. La réduction BTC garde les mêmes dates de rachat, et 13 bags sur 14 retrouvent 90 % sur cette fenêtre. Tous les coûts incluent les effets futurs de la quantité et du cash sur les autres ordres.

Sur le Trend Mix, le filtre de pression seul fait passer les rechutes de six à cinq et le drawdown de 7,85 % à 6,68 % sur One Trading. Le gain baisse de 35,86 % à 34,95 %. Il reste en deçà des références du benchmark ATR.

## Par actif sur la période récente

BTC et ETH sont simulés séparément avec 1 000 USDC sur One Trading. Les coûts correspondent aux rachats exceptionnels défavorables à 60 jours. PAXG utilise la route Kraken simulée du benchmark précédent.

| Actif et règle | Gain | Drawdown | Rechutes à 14 j | Coût des rachats en USDC |
|---|---:|---:|---:|---:|
| BTC Trend Mix | 18,32 % | 6,44 % | 3 | 46,06 |
| BTC SMA 75 précédente | 22,21 % | 6,41 % | 3 | 53,78 |
| BTC bande adaptative large | 23,64 % | 6,10 % | 3 | 49,77 |
| BTC SMA 75, pression seule | 20,79 % | 5,13 % | 2 | 29,39 |
| BTC SMA 75, taille modulée | 18,04 % | 5,01 % | 3 | 37,77 |
| ETH Trend Mix | 36,21 % | 8,28 % | 3 | 49,66 |
| ETH bande fixe 1,75 | 44,42 % | 7,48 % | 1 | 17,37 |
| ETH bande adaptative rapide | 46,88 % | 6,69 % | 1 | 12,01 |
| ETH fixe asymétrique | 44,50 % | 6,72 % | 1 | 16,21 |
| ETH fixe asymétrique, taille modulée | 41,12 % | 6,60 % | 1 | 15,89 |
| PAXG Trend Mix | 10,33 % | 2,85 % | — | — |
| PAXG SMA 75 | 12,75 % | 3,03 % | — | — |
| PAXG adaptative protégée, avec ou sans filtre | 13,15 % | 3,01 % | — | — |

Sur Revolut X, BTC isolé avec pression seule passe de 23,71 % à 22,88 % de gain, de 6,34 % à 4,68 % de drawdown et de trois à deux rechutes. Le retour à 90 % du bag sous trois mois tombe néanmoins de neuf épisodes sur neuf à cinq sur huit sur les deux places. ETH isolé avec taille modulée perd 3,32 points de gain pour 0,12 point de drawdown en moins sur Revolut X. Le nombre de rechutes reste identique.

## Que prédisent le temps, le rebond et la pression ?

Sur le wallet One Trading de référence asymétrique, les huit rachats BTC récents après liquidation partent tous d'un rebond d'au moins 3 ATR. Trois sont suivis d'un Bear sous 14 jours. Ces trois rachats arrivent 30, 33 et 96 jours après la vente. Un délai de 10 jours ne change donc rien pour BTC sur la fenêtre récente. Tous les huit rachats BTC ont également une pression au-dessus de 0,35, ce qui empêche ce seuil de distinguer les épisodes au jour du signal. Sur ETH, le rachat du 1er octobre 2024 a une pression de 0,11 et une rechute après onze jours. Son apport à 60 jours est positif de 2,53 USDC. Rechute du régime et coût économique ne coïncident pas toujours.

- **BTC, 21 juillet 2024**. Le rachat intervient après 30 jours et un rebond de 4,80 ATR. Le retour Bear survient après 12 jours. Réduire le montant de 421,88 à 260,30 USDC diminue le manque à gagner à J+60 de 30,46 à 18,76 USDC.
- **BTC, 1er octobre 2025**. Attendre les trois clôtures décale l'ordre au 3 octobre et renchérit le prix de 3,07 %. Le manque à gagner à J+60 passe de 10,21 à 26,09 USDC. La rechute reste le 10 octobre.
- **ETH, 7 novembre 2024**. La pression de 0,67 s'accompagne d'un rachat favorable de 86,46 USDC à 60 jours. Attendre jusqu'au 9 novembre augmente le prix d'environ 8 % et ramène l'avantage du rachat à 31,84 USDC. Le filtre de pression seul attend le 17 novembre et donne 27,31 USDC.

## Sensibilité aux dates de départ et aux budgets

| Wallet continu depuis le 01/01/2021 | Gain One Trading | Drawdown One Trading | Gain Revolut X | Drawdown Revolut X |
|---|---:|---:|---:|---:|
| Trend Mix | 61,32 % | 11,78 % | 63,41 % | 11,31 % |
| Benchmark économique | 75,09 % | 10,18 % | 74,98 % | 10,01 % |
| Bandes ATR adaptatives | 79,30 % | 12,46 % | 79,91 % | 12,40 % |
| Fixe asymétrique | 77,87 % | 10,01 % | 78,45 % | 9,94 % |
| Trois clôtures Bull sur les deux actifs | 65,10 % | 11,60 % | 66,25 % | 11,32 % |
| Taille modulée sur BTC seul | 73,16 % | 9,98 % | 73,87 % | 9,90 % |
| Confirmation complète sur les deux actifs | 43,20 % | 10,55 % | 46,07 % | 10,49 % |

Sur huit départs, la modulation BTC donne un drawdown égal ou inférieur à l'asymétrie fixe de référence dans huit cas sur One Trading et sept sur Revolut X. Le gain est supérieur ou égal dans deux cas sur chaque plateforme. Pour les trois budgets depuis 2024, le drawdown est égal ou inférieur dans deux cas sur One Trading et trois sur Revolut X, et le gain est supérieur ou égal dans un seul cas par plateforme. L'attente de trois clôtures Bull bat le gain du fixe asymétrique sur un seul des huit départs de chaque plateforme. La réduction du drawdown récent ne se retrouve pas sur le début de l'historique.

**Le fixe asymétrique reste la référence pour ta priorité de stabilité.** La modulation du montant BTC réduit parfois l'exposition au mauvais moment, avec un compromis explicite sur le gain. Les seuils de confirmation testés sur ETH ont trop souvent écarté ou renchéri des reprises utiles. L'étude porte sur le rachat en cash au switch. Une autre définition du retour Bull modifierait aussi le moment où le Rainbow change de jeu et demanderait une analyse distincte.

## Protocole

Le seuil de retour Bull vient du scénario de Trend de référence. Le rejeu fait varier le rachat exceptionnel sur le cash après une liquidation de switch effectivement exécutée sur le même actif. Le passage au jeu Bull, l'état virtuel du Rainbow et ses ordres ordinaires continuent selon la logique du moteur. Une vente ordinaire, une liquidation refusée pour minimum d'ordre et un signal Bull sans liquidation préalable ne déclenchent pas ce filtre. Les règles PAXG ne prévoient ni liquidation ni rachat au switch. La variante PAXG sert de contrôle de parité.

Le temps écoulé est mesuré depuis la vente exécutée. Le contrôle par ancienneté utilise 10 jours pour BTC et 30 pour ETH, comme les réglages de cooldown. Les témoins temporels exigent trois ou sept clôtures Bull à partir du signal, jour de bascule inclus. La composante de force demande une clôture au-dessus de la SMA de Trend, un rebond d'au moins 1,5 ATR(5) depuis la clôture la plus basse observée depuis la vente et un soutien haussier d'au moins 0,30. Le soutien est une moyenne sur cinq jours de la force calculée à partir du score de régression et de la distance à la SMA 100. Le risque de rechute exige une pression opposée inférieure ou égale à 0,35, calculée comme dans l'étude précédente avec régression rapide, efficacité directionnelle et cassure Donchian. Toutes les entrées sont disponibles à la clôture évaluée.

- `Half` engage la moitié du pourcentage demandé par la référence. `None` omet l'ordre exceptionnel après une liquidation.
- `Wait3`, `Wait7` et `Age` isolent l'effet des délais. `Strength` et `Risk` isolent les deux signaux. `Quality` exige les deux.
- `Confirm` exige les deux signaux, l'ancienneté minimale et au moins trois clôtures Bull. `Scale` module le pourcentage demandé de 25 à 100 % de sa valeur avec une moyenne à poids égaux de quatre termes bornés de zéro à un. Les termes sont l'âge rapporté au seuil, le soutien, le rebond rapporté à 3 ATR et un moins la pression. `Both` applique ce facteur à l'ordre une fois les conditions de `Confirm` réunies.
- Un ordre décalé reste éligible jusqu'à 21 clôtures Bull consécutives, et expire si le jeu revient Bear. Une tentative consomme la demande, même si les minimums empêchent son exécution. Le pourcentage de référence reste celui du jour de la bascule Bull. Le cash disponible pour l'achat est celui de la date effective.
- `S75:Asym125` désigne la référence stable du dernier benchmark, BTC en SMA 75 et ETH avec seuils de 1,25 ATR vers Bear et 1,75 vers Bull. `S75:SlowRebuy` désigne le benchmark économique précédent. `Wide:Fast` désigne les deux bandes adaptatives du dernier benchmark. Un suffixe après `@` indique une règle de rachat pour le lien. Dans le wallet partagé, BTC précède ETH.

Les références sont reprises aux mêmes frais modélisés et avec les mêmes six jeux Rainbow. Les actifs isolés démarrent en cash avec 1 000 USDC. Le wallet partagé démarre avec 2 000 USDC. Les reprises de robustesse réutilisent huit dates de départ et trois budgets selon le protocole précédent.

### Coût économique

Pour les comparaisons par opération, le moteur rejoue la même trajectoire jusqu'à l'exécution, puis omet uniquement l'ordre étudié. Pour un rachat, le montant demandé au switch est supprimé sans retenter cette demande ensuite. Pour une vente, la quantité vendable est nulle sur cet ordre, ce qui supprime aussi la condition de liquidation effectivement exécutée pour ce jour. La valeur de la stratégie avec l'ordre moins la valeur de la stratégie sans cet ordre donne son apport à chaque horizon. Les ordres ultérieurs peuvent différer car le cash et les quantités diffèrent. On contrôle l'identité du portefeuille la veille. Les comparaisons de rachat suivent J+7, J+30, J+60 et J+90. Une rechute correspond à une nouvelle entrée en Bear dans les 14 ou 30 jours suivant l'exécution. La baisse de prix de 5 % depuis le rachat dans les 14 jours fournit une mesure indépendante du changement de régime. La reconstruction est mesurée par le nombre de ventes dont le bag retrouve 90 % de sa quantité initiale dans les 90 jours.

Le coût brut additionne les écarts négatifs en valeur absolue. La somme des apports positifs indique ce que le filtre peut laisser passer. Les trajectoires se recouvrent, ces sommes illustrent la distribution des ordres et ne s'additionnent pas au rendement. Les absences de comparaison à une échéance sont signalées par le nombre d'événements observés.

### Reproduction

Le script de recherche réutilise les entrées des études précédentes dans `target/rainbow-bands` et `target/trend-timing`. Dans un dossier de résultats neuf, exécuter `python -m tools.research.rainbow_bull_reentry prepare`, puis la classe `RainbowBullReentryTest` via l'opération `test-class:tradeio-5`. Exécuter ensuite `python -m tools.research.rainbow_bull_reentry robustness` et rejouer la même classe. Les commandes `finish` et `clean` consolident les résultats et retirent les sources Java temporaires générées. Le gabarit de test observe les quantités exécutées par le moteur de simulation. [Script de recherche](../../tools/research/rainbow_bull_reentry.py) · [Gabarit Java](../../tools/research/RainbowBullReentry.java.in)

Les résultats restent exploratoires sur des clôtures journalières avec frais modélisés. Les fenêtres de départ se recouvrent. Les mêmes historiques ont servi aux recherches précédentes. Les chiffres mesurent le portefeuille simulé en cash au départ et non les positions réelles.

Au total, 1 192 scénarios distincts, dont 364 avec comparaisons par opération. Les deux passages Java ciblés et les 46 tests Python ont réussi. Les 271 références disponibles dans le dernier benchmark donnent les mêmes résultats. Les rejeux ont produit 1 958 comparaisons de rachat et 3 459 comparaisons de vente observables à 60 jours. Ces opérations sont répétées entre scénarios et ne sont pas des observations de marché indépendantes.
