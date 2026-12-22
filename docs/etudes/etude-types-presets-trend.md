---
statut: journal
sujet: Types configurables de presets Trend dans l'Espace Expert
modifié_le: 2026-12-22
---
# Des types de presets Trend réutilisables dans TradeIO

## Proposition

Ajouter un menu **Type de Trend** dans **Espace Expert → Trend → Preset Trend**. Ce menu choisit la règle qui produit le régime Bull ou Bear. Le nom, l'actif, le provider de référence, les droits et la révision suivent le comportement actuel des presets. Les sections affichent les réglages du type sélectionné.

| Type proposé pour la première version | Paramétrage |
|---|---|
| **Trend Mix** | Régressions, SMA, ATR, multiplicateur commun et mèches actuels. Encart indépendant pour confirmer les passages Bull et Bear. |
| **Trend Mix asymétrique** | Les réglages communs du Mix, avec un seuil ATR vers Bear et un seuil ATR vers Bull. Même encart de confirmation Bull et Bear. |

Les deux types appartiennent à la même famille. Le moteur conserve la priorité existante entre la régression et la SMA. Une implémentation commune peut traiter la bande symétrique comme deux seuils égaux. Le type et ses paramètres constituent ensemble la configuration du preset. Une valeur de type inconnue doit être signalée. Un appel ancien sans type continue à représenter le Mix historique.

À la suite de **Régression linéaire** et **SMA et bandes ATR**, ajouter un encart **Confirmation du régime Trend**. Il contient deux valeurs, **Clôtures consécutives pour passer Bull** et **Clôtures consécutives pour passer Bear**. La valeur par défaut est 1 dans les deux sens. Le compteur s'applique à la sortie composée du Mix, quel que soit le déclencheur du signal brut. La confirmation propre à la régression reste en amont et garde son sens actuel. Pour le candidat BTC, les réglages sont 2 vers Bull et 1 vers Bear. Le premier jour du signal compte. Un signal qui contredit le changement en attente annule son compteur. La bascule est datée de la bougie qui la confirme. Lors d'un changement de type dans le brouillon, garder les valeurs communes. Au premier passage du Mix à l'asymétrique, partir du multiplicateur actuel pour initialiser les deux champs.

Le calcul partagé expose le verdict brut, le régime ou jeu confirmé et, pendant une attente, la direction candidate et son compteur. Les modes RANGE explicites utilisent leur direction configurée après l'amorçage. Avec `KEEP_PREVIOUS`, RANGE conserve le jeu confirmé et interrompt une série de signaux consécutifs. Les valeurs 1 / 1 préservent les jeux et dates existants, y compris au démarrage.

### Presets candidats prévus

| Actif | Preset et réglages |
|---|---|
| BTC | Mix, SMA 75, bande à 1,25 ATR(5), mèche basse, confirmation 2 Bull / 1 Bear. |
| ETH | Mix asymétrique, SMA 100, seuil de 1,25 ATR(5) vers Bear et 1,75 vers Bull, mèche basse, confirmation 1 Bull / 1 Bear. |

Les régressions et les autres réglages du benchmark sont conservés dans les presets candidats, sans imposer ces valeurs comme défaut global. Le **rachat modulé d'ETH entre 10 et 30 % du cash** est une règle de dimensionnement Rainbow utilisée dans le benchmark. Pour reproduire le candidat ETH complet, il faut la proposer comme option Rainbow et la brancher dans les mêmes chemins de simulation et de live. Le choix du type Trend à lui seul reproduit les dates, avec le montant de rachat défini par le Rainbow associé. Les variantes adaptatives de bande peuvent être ajoutées ensuite selon leur intérêt par actif. [Benchmark avec wallet investi](etude-rainbow-candidat-fige-wallet-investi.md)

## Utiliser le score de Trend dans Rainbow

La Trend rend un score directionnel signé de −1 à +1 en plus du régime. La direction confirmée pilote le choix du jeu. Le score renseigne sur le soutien haussier ou baissier à la date de la décision. Il peut être négatif à la confirmation d'un Bull et n'est pas une probabilité. Pour reproduire le candidat ETH, reprendre le calcul causal du benchmark, ancré au Mix standard de référence même lorsque le preset choisi utilise le Mix asymétrique. Le score combine soutien du régime, érosion et pression. Son calcul doit être partagé entre les consommateurs Java. [Calcul du score de recherche](../../tools/research/rainbow_economic_setup.py) · [Calcul de la résistance](../../tools/research/trend_decay.py)

Dans **Preset Rainbow → Bull → Rachat au retour Bull**, conserver le pourcentage de référence et proposer deux modes.

| Paramètre | Valeur existante ou exemple de candidat |
|---|---|
| Mode | **Fixe** pour les presets existants ou **Modulé par la Trend** pour le candidat ETH |
| Rachat de référence | Pourcentage déjà enregistré, 20 % du cash dans le candidat ETH |
| Variation maximale | 50 % du rachat de référence dans le candidat ETH, champ visible en mode modulé |

Si `p` est le pourcentage de référence, `a` la variation maximale exprimée entre 0 et 1, et `s` le score signé, le pourcentage demandé est `borner(p × (1 + a × s), 0, 100)`. Avec 20 %, une variation maximale de 50 % donne 10 % du cash pour un score de −1, 20 % pour 0 et 30 % pour +1. Le pourcentage de référence à zéro désactive toujours le rachat. Si le score est indisponible au moment de la décision, utiliser le pourcentage fixe et signaler ce cas dans les détails. Ce comportement de repli est proposé pour la première version.

Appliquer le coefficient **une seule fois**, en aval du signal de switch Bear → Bull et avant le calcul du pourcentage du cash restant du wallet. L'ordre est ensuite soumis aux plafonds, à la réservation du cash et aux règles d'exécution existantes. Conserver le calcul d'état virtuel de référence du Rainbow. La modulation concerne la demande de rachat réelle ou simulée sur wallet. Les ordres ordinaires, la liquidation vers Bear, le plafond d'exposition et le plafond d'ordre suivent leurs règles actuelles. La modulation des ordres ordinaires et celle des liquidations restent hors du périmètre, compte tenu des résultats des rejeux. [Benchmark économique Rainbow](etude-rainbow-cout-economique-trend.md)

## Ce qui doit apparaître à l'écran

- **Preset Trend**. Menu du type, champs conditionnels du multiplicateur ATR, encart de confirmation indépendant et aperçu via le simulateur de brouillon. Afficher le type et les confirmations dans les résumés.
- **Graphique Trend**. Afficher les vraies bandes haute et basse, sauf si elles ne sont pas prêtes. Conserver la phase de fond pour le régime confirmé. Ajouter une série ou un repère optionnel pour le signal brut, et des marqueurs distincts pour le début d'attente et la bascule effective. Au survol, indiquer le verdict brut, le jeu confirmé, le nombre de clôtures acquises et requises et, s'il est disponible, le score directionnel. La courbe de score directionnel reste distincte du score de régression existant. Les métriques de bascule utilisent la confirmation effective.
- **Preset Rainbow et menus de réutilisation**. Afficher les options de rachat uniquement dans le jeu Bull. Montrer la plage du pourcentage demandé en mode modulé. Les menus Trend de Rainbow, Affectation et Simulateur réutilisent le même preset sauvegardé, avec son type dans le libellé ou les détails.
- **Simulateurs et historique live**. Le détail du rachat montre le régime confirmé, le mode, le score enregistré à la décision, le pourcentage de référence, le pourcentage demandé, le cash de calcul et le montant après plafonds et exécution. Distinguer une tentative plafonnée ou bloquée d'un ordre exécuté. Un jour sans switch conserve les détails de Trend sans inventer de rachat. Le live présente le détail de la décision enregistrée même si la bougie finale diffère ensuite.

## Portée dans le code

| Zone | Évolution proposée |
|---|---|
| **Formulaire et graphiques** | Réutiliser l'écran commun des presets. Afficher les champs selon le type, conserver le brouillon et les erreurs par champ. Tracer les vraies bandes haute et basse et distinguer le signal brut du jeu confirmé. |
| **Persistance et API** | Étendre `trend_preset` avec le type et les paramètres des deux types. Des colonnes explicites suffisent pour cette version. Réutiliser l'API existante, la validation, la duplication, le contrôle de révision, les droits et le journal admin. Une simulation emporte une copie des réglages et de la révision au lancement pour rester reproductible. |
| **Calcul commun** | Centraliser la résolution du type, le calcul du régime, le traitement de RANGE, la confirmation et les métadonnées du graphe. Fournir à chaque consommateur le même résultat à partir des mêmes bougies. |
| **Rainbow et simulations** | Réutiliser les sélecteurs de preset Trend et les affectations existantes. Brancher la simulation Trend, les simulations Rainbow et Affectation et le rejeu complet sur le calcul commun. Vérifier aussi les appels de l'optimiseur et du simulateur de bandes. |
| **Live** | Le lien continue de choisir une Affectation, qui référence un Trend et deux jeux Rainbow. Utiliser le jeu confirmé pour le cooldown, la liquidation et le rachat. Utiliser ce même calcul pour préparer le signal du jour, rafraîchir la bougie clôturée et réamorcer l'état du moteur. |

Aujourd'hui, le formulaire enregistre un objet de paramètres Mix. Le calcul du Mix est appelé directement par la simulation Expert, le rejeu complet et le live. L'Affectation référence déjà le preset par identifiant. Le changement porte donc surtout sur le **contrat de paramètres et le calcul partagé**, avec une migration ciblée. Le modèle d'ordres, le cash partagé et l'unicité d'un lien par actif et wallet restent dans leur périmètre actuel. [Formulaire](../../src/main/resources/static/assets/app/js/expert-common.js) · [Service des presets Trend](../../src/main/java/fr/ses10doigts/tradeIO5/service/expert/TrendPresetService.java) · [Résolveur d'Affectation](../../src/main/java/fr/ses10doigts/tradeIO5/service/dca/atr/bench/AffectationConfigResolver.java) · [Simulation](../../src/main/java/fr/ses10doigts/tradeIO5/service/expert/simulation/LinkSignalReplay.java) · [Live](../../src/main/java/fr/ses10doigts/tradeIO5/service/dca/atr/bench/RainbowTrendLiveService.java)

## Compatibilité et passage en live

1. **Migrer les presets existants vers le type Mix.** Conserver leurs seuils, leurs identifiants, leurs révisions et leur signature effective lorsque le comportement est identique. Le changement de format seul ne doit pas provoquer un réamorçage général.
2. **Tester les candidats via des copies.** Vérifier qu'un preset sauvegardé, rechargé ou dupliqué restitue son type et ses paramètres. Un brouillon doit être simulable via le même calcul. Les alertes actuelles d'impact restent pertinentes lorsqu'un preset est utilisé par une Affectation.
3. **Vérifier la parité avant rattachement réel.** Contrôler le jeu et les ordres pour les mêmes bougies côté simulateur et live. Le live regarde la bougie encore ouverte à 23 h 55 UTC. Le calcul de décision utilise les clôtures définitives précédentes et la bougie provisoire du jour. Le rafraîchissement du lendemain utilise la bougie définitive sans réécrire l'ordre déjà décidé. La règle RANGE doit être explicite. Avec `KEEP_PREVIOUS`, une bougie RANGE ne compte pas comme un nouveau Bull. Tester aussi les mappings explicites et leur interaction avec le compteur.
4. **Rattacher la nouvelle Affectation via le chemin existant.** Un réglage réellement différent entre dans l'empreinte effective et suit la procédure actuelle de réamorçage. Un changement de preset n'a pas valeur de switch à lui seul. Le cas d'un wallet investi dont le nouveau preset est déjà Bear au rattachement mérite un test dédié pour vérifier l'ordre de la première passe.

La cible d'acceptation est une timeline inchangée pour les anciens presets Mix, puis la reproduction jour par jour des signaux du benchmark BTC et ETH sur les mêmes données. Couvrir les retours Bull courts, la bascule Bear immédiate, la parité en clôture et sur bougie provisoire, la vente de switch et le réamorçage. Si l'option Rainbow de rachat ETH est livrée, vérifier également la parité des montants sur un scénario avec cash partagé. [Calcul Mix](../../src/main/java/fr/ses10doigts/tradeIO5/service/tree/trend/TrendMixCalculator.java) · [Gestion du live et réamorçage](../architecture/08-rainbow-live.md)

## Découpage proposé

- **Premier lot** — type, paramètres, moteur commun, migration, formulaire et simulations. Brancher aussi le chemin live et contrôler sa parité avec les presets existants. Créer les candidats en copie pour pouvoir les simuler.
- **Rachat ETH** — rendre la modulation du cash configurable dans Rainbow, porter le score du benchmark et le vérifier jusqu'au calcul d'ordre live. Ce point complète la reproduction économique du candidat.
- **Mise en service** — rattacher explicitement le candidat validé au lien choisi. Le comparatif A/B à deux portefeuilles simulés peut venir ensuite côté simulateur. Il réutilise les mêmes identifiants de preset et reste distinct du choix de l'Affectation qui sert aux ordres réels.

Cette étude propose un périmètre et une séquence de livraison. Elle s'appuie sur une lecture du dépôt et sur les rejeux précédents. Les modifications du moteur et de la base restent à implémenter et à vérifier.
