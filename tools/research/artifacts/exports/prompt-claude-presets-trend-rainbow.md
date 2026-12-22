# Prompt à transmettre à Claude — Presets Trend typés et modulation du rachat Rainbow

Tu travailles dans le dépôt TradeIO-5. Implémente les types de presets Trend, la confirmation Bull/Bear et la modulation du seul rachat Rainbow au retour Bull. Le résultat doit être utilisable depuis l’Espace Expert, les simulations et le live via les Affectations existantes. Commence par lire `CLAUDE.md`, `docs/CODING_RULES.md`, `docs/etudes/etude-types-presets-trend.md` et les pages d’architecture pertinentes. Utilise les scripts de recherche comme référence de comportement et les classes de production comme point d’intégration.

Travaille dans le dépôt local, préserve les changements déjà présents et suis le workflow Flyway et les opérations de test ciblées documentées. Le périmètre couvre le code, les tests et la documentation. Le déploiement, l’activation d’Affectations réelles et l’envoi d’ordres sont hors du périmètre de cette intervention.

## 1. Types de Trend et contrat du preset

Dans **Espace Expert → Trend → Preset Trend**, ajouter le menu **Type de Trend** avec deux choix.

| Type | Champs spécifiques |
|---|---|
| Trend Mix | SMA, ATR et multiplicateur ATR commun aux deux bandes, comme aujourd’hui. |
| Trend Mix asymétrique | SMA et ATR en commun, avec deux multiplicateurs, **Seuil ATR vers Bear** et **Seuil ATR vers Bull**. |

Réutiliser les réglages existants de régression, d’hystérésis, de mèches et de RANGE. Le calcul du Mix conserve sa priorité actuelle entre SMA et changement de direction de la régression. Pour l’asymétrique, on teste la bande basse `SMA − kBear × ATR` et la bande haute `SMA + kBull × ATR`. Les critères de mèche ou clôture, la résolution d’un franchissement double et la mémoire du Mix suivent les conventions existantes. Avec deux multiplicateurs identiques et les mêmes options, on doit obtenir les mêmes dates que le Mix.

Implémenter un contrat de configuration type plus paramètres qui laisse de la place à d’autres types. Les deux modes peuvent réutiliser le même calcul. Lire les anciens presets et anciens brouillons comme Mix avec les valeurs actuelles. Persister le type et les champs utiles au type choisi. Valider côté serveur les nombres finis, les bornes déjà utilisées, la présence des deux bandes en mode asymétrique et les types autorisés. Réutiliser la création, la modification, la duplication, le contrôle de révision, les droits administrateur et l’aperçu d’impact des presets utilisés. Conserver les valeurs communes lors d’un changement de type dans le brouillon. Initialiser les deux multiplicateurs asymétriques à partir du multiplicateur commun lors du premier passage vers ce mode.

## 2. Confirmation indépendante du régime Trend

Ajouter un encart **Confirmation du régime Trend** après les réglages de la régression et des bandes SMA/ATR. Champs entiers visibles dans les deux types.

- **Clôtures consécutives pour passer Bull**. Défaut 1.
- **Clôtures consécutives pour passer Bear**. Défaut 1.

Appliquer le compteur après la composition SMA + régression. La confirmation actuelle de la régression continue d’agir en amont et reçoit un libellé explicite. Compter la première bougie du signal candidat. Si le jeu confirmé est Bear et que Bull est réglé à deux, le premier Bull ouvre une attente `1/2` et le suivant confirme le jeu Bull. La bascule est datée de la seconde bougie. Un signal opposé pendant l’attente annule le compteur. Une confirmation à 1 applique la direction dès la première bougie admissible. Repasser par Bear avant confirmation ne doit produire ni rachat Bull ni liquidation Bear supplémentaire.

Préserver les choix de RANGE et l’amorçage existants. Pour `KEEP_PREVIOUS`, RANGE laisse le jeu confirmé en place et interrompt une série de clôtures dans une même direction, sans ajouter de jour Bull ou Bear. Avec `TO_BEAR` et `TO_BULL`, utiliser la direction explicitement demandée par le mapping dans le compteur, après amorçage. Les 1 / 1 doivent reproduire exactement les jeux historiques. Construire les séries chronologiquement et exposer au minimum le signal composé brut, le jeu confirmé, la direction en attente, le nombre de clôtures acquises et requises et la date de confirmation. Une simulation peut aussi exposer la série après mapping si cela aide à expliquer RANGE.

Le moteur qui pilote les jeux, les marqueurs de bascule et les événements de switch consomme le jeu confirmé. Ne pas antidater une confirmation ou un marqueur. Tester un préfixe de données. Le résultat d’un jour donné ne doit pas changer quand on ajoute des données futures.

## 3. Score directionnel de la Trend

Exposer un score signé `s` entre −1 et +1. Un signe positif favorise le Bull et un signe négatif favorise le Bear. Un Bull confirmé peut coexister avec un score mitigé. Le score est un indicateur, sans interprétation en probabilité. Il n’intervient pas dans la confirmation de cette première version.

Porter en Java le score causal utilisé pour le benchmark. Éviter de substituer le score brut des régressions ou un seuil calibré sur les résultats. Les références sont `tools/research/rainbow_economic_setup.py`, `tools/research/trend_wick_alert.py`, `tools/research/trend_adaptive.py`, `tools/research/trend_decay.py` et l’export des entrées dans `TrendTimingExportTest.java`. L’étude économique décrit la formule et le rejeu figé en donne une seconde application.

### Repères pour le portage

- Le régime de référence est le **Mix standard de la veille**, même lorsque le preset choisi est asymétrique. Cette référence doit rester identifiable pour éviter de modifier le score ETH en changeant les bandes du preset.
- Le soutien combine à parts égales le score signé des régressions du Mix divisé par 0,6 et la distance signée à la SMA de soutien en ATR divisée par 2,5, chacun borné entre 0 et 1. Lisser ce soutien sur cinq observations. La référence de support est SMA 30 quand une attaque s’oppose au Bull, SMA 50 quand elle s’oppose au Bear pour BTC et ETH. PAXG utilise SMA 30 dans les deux sens dans la recherche.
- La pression combine la régression rapide opposée normalisée par 0,5 (40 %), le ratio d’efficacité de Kaufman signé à dix jours normalisé par 0,5 (35 %) et une cassure Donchian à vingt jours du côté opposé (25 %). Reprendre les séries et les conventions de signe des exports de référence.
- Pendant une attaque en clôture, calculer le soutien moyen avec le soutien antérieur à l’attaque sur au plus dix jours du régime de référence. Calculer le déclin ramené à cinq jours selon `Policy(10, "price")`. La résistance vaut `(0,5 + 0,5 × soutien) × (1 − déclin) × (1 − pression)`. Le score prend le signe opposé au régime précédent, avec une amplitude égale à `(1 − résistance)` multiplié par la distance opposée à la SMA en ATR, divisée par 1,25 et plafonnée à 1. En l’absence d’attaque, reprendre le signe du régime de référence et le soutien courant lissé.
- La référence Python tranche les détails de l’historique, du lissage, de la fenêtre avant l’attaque et des cas limites. Vérifier la parité numérique sur une fixture ETH extraite de l’étude avec l’historique nécessaire. Le code de production calcule le score à partir des bougies. Il ne dépend ni de fichiers `target/` ni d’une exécution Python. Si les entrées ne permettent pas un score fini, produire une valeur indisponible explicite.

## 4. Rattachement au preset Rainbow

Dans **Preset Rainbow → Bull → Rachat au retour Bull**, conserver le pourcentage de référence déjà existant, notamment le sens de 0 qui désactive le rachat. Ajouter les réglages ci-dessous.

| Champ | Comportement |
|---|---|
| Mode de rachat | **Fixe** par défaut ou **Modulé par la Trend** |
| Part du cash de référence | Pourcentage existant du cash restant |
| Variation maximale par rapport au rachat de référence | Visible en mode modulé. Pour l’exemple ETH, 50 %. Préciser qu’il s’agit d’un pourcentage du rachat de référence. |

En mode modulé, si `p` est le pourcentage de référence, `a` est la variation convertie en facteur entre 0 et 1 et `s` le score borné, calculer `pourcentageDemande = borner(p × (1 + a × s), 0, 100)`. En mode fixe, reprendre `p`. Pour `p=20` et `a=0,5`, les scores −1, 0, +0,5 et +1 donnent 10 %, 20 %, 25 % et 30 % du cash avant plafonds. Une variation à 0 donne le comportement fixe. Si le score manque, appliquer `p` et indiquer le repli dans les détails de la décision.

Appliquer le coefficient **une seule fois**, sur un rachat exceptionnel Bear → Bull effectivement demandé à la suite d’un changement de jeu confirmé. Il ajuste la demande avant le dimensionnement sur le cash restant du wallet. Garder la priorité de service, la réservation du cash, le plafond d’exposition, la route, les frais, les minimums et la logique de report en place. Conserver la séparation entre le calcul de l’état virtuel de référence du Rainbow et le dimensionnement de l’ordre sur le wallet. Le benchmark appliquait le coefficient dans le chemin de dimensionnement, après le calcul du signal. Le live et le rejeu complet doivent appliquer le même coefficient à la même étape.

La vente totale Bull → Bear, les ordres Rainbow ordinaires et les protections Moon suivent leur comportement actuel. Préserver la priorité à une vente lorsque la stratégie Rainbow écarte le rachat le jour du switch. Si le pourcentage ajusté tombe à zéro, aucun achat exceptionnel de remplacement ne doit apparaître. Un switch non confirmé, un achat ordinaire et le rattachement administratif d’un preset ne déclenchent pas de rachat modulé.

## 5. Rendre les presets réellement réutilisables

Suivre la chaîne **Preset Trend → Affectation → lien Rainbow → jeu Bull/Bear → signal Rainbow → dimensionnement de l’ordre**. L’Affectation garde la référence au preset Trend et à ses deux presets Rainbow. Garder le lien et le wallet existants. Le chantier ne nécessite ni doublon de lien actif sur le même wallet, ni changement de routage, ni comparatif A/B.

Utiliser le même calcul Trend pour l’aperçu du brouillon, les simulations Expert Trend, Rainbow et Affectation, le simulateur complet et son rejeu, et la passe live. Identifier aussi les consommateurs directs, dont le simulateur de bandes et l’optimiseur, pour éviter de perdre les nouveaux champs lors d’une résolution ou d’une copie. Le simulateur à jeu fixe garde ses règles. Là où une vue économique simule effectivement un rachat de switch, utiliser le mécanisme de rachat modulé en respectant le modèle de cash de la vue. Une vue qui sert seulement à prévisualiser le signal peut afficher le score et le pourcentage demandé sans le présenter comme un ordre exécuté. Reprendre le calcul et les métadonnées communs. Figer les réglages ou leur révision lors de la résolution d’un job asynchrone.

Une migration Flyway rétrocompatible doit conserver les identifiants, les réglages et les révisions existants. Les anciens presets Trend restent en Mix avec confirmation 1 / 1. Les anciens presets Rainbow restent en rachat fixe. Éviter un changement d’empreinte effective pour un preset historiquement équivalent. Quand les paramètres effectifs changent, l’empreinte doit refléter le changement et le réamorçage doit suivre le chemin du dépôt. Vérifier les exports et copies de configuration existants.

Le live calcule sur la bougie provisoire à 23 h 55 UTC. Les journées précédentes viennent des clôtures définitives. Utiliser la même règle de confirmation et de score sur cet état de données. Le rafraîchissement du lendemain recalcule ce qui doit suivre la bougie finale selon le contrat existant, sans réécrire la décision enregistrée. L’historique de l’ordre conserve le score et le dimensionnement observés au moment de la décision. La clôture D1 était la convention du benchmark. Le chantier ne change pas l’heure ou le type de données de la décision live.

## 6. Écrans, graphes et détails d’ordres

1. **Espace Expert → Trend → Preset Trend**. Placer le type en tête du panneau des réglages. Afficher le multiplicateur unique ou les deux seuils directionnels. Ajouter l’encart des deux confirmations. Garder les sections, leur état replié, les droits et les messages d’erreur existants. Aucun réglage masqué ne doit prendre la main sur le type choisi.
2. **Graphique Trend**. Tracer les vraies bandes haute et basse du type sélectionné. Conserver le fond de phase pour le régime ou jeu confirmé et permettre d’afficher le verdict brut. Mettre un repère discret en début d’attente et un repère différent sur la confirmation réelle. Exposer le compteur et le sens au survol. Ajouter une courbe ou un panneau optionnel de score directionnel, centré sur zéro, lisible entre −1 et +1 et clairement séparé du score de régression. Une valeur indisponible laisse un trou explicable sur le graphe. Les statistiques de bascule utilisent les dates confirmées.
3. **Preset Rainbow Bull**. Placer le sélecteur Fixe / Modulé dans l’encart de rachat existant. En mode modulé, afficher la variation maximale et la plage de pourcentage de cash résultante, plafonnée à 0–100 %. Garder le pourcentage de référence visible. Les presets Bear continuent de présenter les paramètres de liquidation correspondants.
4. **Rainbow, Affectation et Simulateur**. Réutiliser les sélecteurs existants par actif et leurs identifiants. Le type Trend et les deux confirmations doivent être lisibles dans les détails du preset sélectionné et dans les résultats. L’aperçu de brouillon et le preset enregistré doivent donner les mêmes résultats à réglages et données égaux. Montrer le régime confirmé dans les graphiques Rainbow et de simulation complète. Éviter un faux marqueur d’achat lors d’une tentative bloquée.
5. **Détail rachat simulé et détail live sur les vues qui montrent déjà les actions**. Réutiliser la zone de détail ou le journal de modulation existant. Afficher le score signé de la décision, le mode, la part de référence, la variation, la part demandée, le cash de calcul si connu, le montant demandé, le montant retenu après limites et l’état réel de l’ordre lorsqu’il existe. Indiquer un motif lorsque le score manque ou que le montant est plafonné, refusé ou en report. Conserver le détail historique du rachat indépendamment de la clôture définitive. Exemple de présentation **« Rachat de référence 20 % · score +0,50 · rachat demandé 25 % du cash »**. Les pages existantes doivent gérer les enregistrements historiques sans ces champs.

## 7. Cas d’acceptation et tests ciblés

- **Anciens presets**. Mix 1 / 1 et rachat fixe reprennent les mêmes régimes, dates, ordres et montants. Vérifier les fixtures d’Affectation et l’empreinte identique d’une config effective historique. Le passage à la migration ne doit pas réamorcer tous les moteurs.
- **Type et persistance**. Créer, enregistrer, recharger, dupliquer et simuler les deux types. Un seuil invalide, une confirmation à 0 ou un mode incohérent reçoit une erreur appropriée. Les usages par identifiant de Trend fonctionnent dans Rainbow, Affectation et Simulateur.
- **BTC candidat**. SMA 75, bande à 1,25 ATR(5), mèche basse et confirmations 2 Bull / 1 Bear. Cas Bear → Bull → Bear sans rachat, puis Bear → Bull → Bull avec rachat sur le second Bull seulement. Bear immédiat. Cas inversé avec confirmation Bear à 2. Cas RANGE et absence de données futures.
- **ETH candidat**. SMA 100, bandes 1,25 vers Bear et 1,75 vers Bull, ATR(5), mèche basse et confirmations 1 / 1. Vérifier la parité des bascules sur les données du rejeu figé. Avec rachat de référence 20 % et variation maximale 50 %, vérifier la parité du score signé et des pourcentages calculés. Tester score manquant, mode fixe, pourcentage de base nul, bornes du score et un rachat plafonné par l’exposition ou le cash.
- **Moteur et live**. Avec mêmes bougies, même portefeuille initial et même cash partagé, vérifier jeu confirmé, moment de switch, montant demandé et montant dimensionné. Tester aussi la bougie provisoire qui confirme à 23 h 55 et la bougie finale qui change de verdict. Vérifier l’idempotence des événements, la première passe après rattachement d’un preset et l’absence d’effet sur un ordre de vente ou un achat ordinaire.
- **Interface**. Vérifier qu’un aller-retour du sélecteur de type et un enregistrement conservent les bons champs, que le graphe distingue l’attente du switch effectif, que le score est correctement nommé et que le détail d’ordre reste lisible pour un ancien run et pour un rachat bloqué.

Mettre à jour la documentation d’architecture, d’API et de l’Espace Expert utile à l’implémentation. En fin de tâche, indiquer les fichiers et flux modifiés, la migration proposée, les tests ciblés exécutés, les comparaisons de parité réalisées et les cas qui restent à vérifier.

