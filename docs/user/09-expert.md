---
statut: courant
sujet: aide utilisateur, Espace Expert
id: expert
titre: Espace Expert
groupe: Pages
ordre: 11
résumé: Trend, Rainbow, affectations et simulateur : comprendre et régler finement la stratégie.
public: true
modifié_le: 2026-12-30
empreinte: 5279680940
---
# Espace Expert

L'espace pour comprendre, **simuler** et **régler finement** la stratégie. Il s'adresse aux utilisateurs qui veulent savoir comment les décisions sont construites, ou tester une idée avant de l'appliquer. **Vous n'en avez pas besoin pour utiliser TradeIO** : les profils et réglages standard suffisent.

## Comment y accéder

- Dans [Réglages](#reglages), onglet Utilisateur, passez le **mode d'affichage** sur **Expert**.
- L'entrée **Expert** apparaît alors dans le menu latéral (ordinateur uniquement ; sur téléphone, un bandeau signale une vue incomplète).
- Repassez en Simple ou Avancé : l'entrée disparaît, sans rien perdre de vos réglages.

## Le principe : trois briques

La stratégie de TradeIO repose sur trois briques que vous retrouvez ici :

1. **Trend** : détecte le **régime** du marché : **UP** (haussier, « Bull »), **DOWN** (baissier, « Bear ») ou **RANGE** (indécis). Il combine une régression sur plusieurs fenêtres de temps (courte, moyenne, longue) et une moyenne mobile avec des bandes de volatilité (ATR). Un régime n'est validé qu'après quelques jours de confirmation, pour éviter de changer d'avis à chaque secousse. Vous décidez aussi quoi faire d'un RANGE : garder le régime précédent, le traiter comme DOWN ou comme UP.
2. **Rainbow** : le moteur d'achat et de vente. Il dessine des **bandes** autour d'une moyenne (moyenne ± plusieurs fois la volatilité) et en déduit des **zones** : plus le cours est bas dans ses bandes, plus la zone est favorable à l'achat (zones « X0,5 », « X1 », « X2 » selon l'ampleur) ; plus il est haut, plus il vend. Deux jeux de réglages Rainbow existent : un pour le régime **UP**, un pour le régime **DOWN**.
3. **Affectation** : l'assemblage **Trend + Rainbow UP + Rainbow DOWN** pour un actif. C'est ce que votre lien utilise.

Vos liens peuvent utiliser une affectation **Système** (fournie par TradeIO, commune à tous) ou une des vôtres. Les jeux de réglages Système sont en lecture seule : on les **duplique** pour les personnaliser.

## Les quatre onglets

### Trend

Choisissez un **actif**, un **exchange** (qui fournit les bougies) et un jeu de réglages Trend. Vous voyez la liste des jeux (Système et les vôtres), le formulaire de réglages et le graphique avec le régime détecté.

Les réglages Trend :
- **Type de Trend** : SMA uniquement (prix contre les bandes, distances Bear et Bull séparées), Régression uniquement, ou Mix des 2 ;
- **Nombre de SMA** : une seule, ou deux avec chacune ses réglages : l'une suivie tant que la Trend est Bear, l'autre tant qu'elle est Bull (chacune ne montre que la distance de bande et les mèches qui servent à en sortir ; l'autre côté reprend les mêmes valeurs). Aucun amortisseur au changement : des allers-retours sont possibles, les jours de confirmation les limitent. L'option « les 2 SMA d'accord » les supprime : la moyenne du régime en cours décide toujours, mais sa bascule attend tant que l'autre dit l'inverse (elle peut alors être plus tardive) ;
- **Régression linéaire** : fenêtres courte, moyenne et longue, échelle de pente, niveau d'entrée et de sortie d'un régime, jours de confirmation ;
- **SMA et bandes ATR** : période de la moyenne et de la volatilité, distance du stop suiveur, prise en compte des mèches ;
- **Confirmation du régime Trend** : nombre de clôtures consécutives avant de basculer, soit sur le seul signal SMA (le prix doit rester hors de la bande ce nombre de jours, sinon pas de bascule), soit sur le verdict final (SMA et régression) ;
- **Composition** : que faire quand le Trend est indécis (RANGE).

### Rainbow

Choisissez actif, exchange, **régime simulé** (UP, DOWN, 1 Rainbow ou 2 Rainbows) et un jeu de réglages Rainbow. Les familles de réglages :
- **Général** : fenêtre d'analyse, périodes de la moyenne et de la volatilité, montant de base ;
- **Bornes ATR** : l'écartement des bornes basses et hautes ;
- **Ré-entrée et stops** : comment on ré-arme un achat ou une vente (stop suiveur, immédiat, délai fixe) et les % de rebond/repli qui déclenchent ;
- **Rythme et règles** : délai après une vente, fraction vendue, achat interdit après une vente tant que le cours n'est pas repassé très bas ;
- **Switch de tendance** : à un passage Bull → Bear, vendre tout et/ou ne plus acheter pendant N jours ; à un passage Bear → Bull, racheter X % du cash ;
- **Modulation ATH** : ajuste les montants selon la distance au **plus haut historique** (acheter plus loin du sommet, vendre plus près) ;
- **Zones et coefficients** : le poids des achats selon la zone ;
- **To the moon** : une **réserve** de position protégée, avec ses propres stops, pour ne pas tout vendre dans une grande hausse.

### Affectation

Assemblez un Trend, un Rainbow UP et un Rainbow DOWN pour un actif : nommez-la, **Créer**, **Enregistrer** ou **Supprimer**. Avec **1 Rainbow**, le même jeu de réglages sert en hausse et en baisse : il faut un jeu de réglages dont le régime est « Unique ». Vous l'appliquez ensuite à un lien depuis [Actifs gérés](#actifs-geres). L'affectation Système est en lecture seule (seul l'administrateur la modifie).

### Simulateur

Le simulateur **rejoue la stratégie sur le passé** pour voir ce qu'elle aurait fait, **sans aucun effet sur vos ordres réels** :
- il rejoue **tous vos liens actifs d'un exchange** ensemble, avec un cash commun, comme en vrai ;
- départ tout en USDC, capital de départ modifiable (par défaut, la valeur de votre compte) ;
- plage par défaut : 24 mois, zoomable (le tableau se recalcule) ;
- **frais** pris en compte par défaut (estimation signalée) ;
- **mise minimale** : celle de l'exchange est appliquée avec les frais (quantité de crypto chez OKX et Kraken, donc variable en $ ; montant fixe chez Revolut X et One Trading ; Bitvavo les deux). Colonne **Mise min. ($)** par lien : si renseignée, un achat en dessous est reporté (carry) ; vide = exchange seul. Les minimums d'aujourd'hui valent pour tout l'historique ;
- il montre le **gain total**, l'**exposition**, les **épisodes** (phases actives/inactives) et la **répartition du gain** (part due à l'exposition, au timing et aux frais) ;
- il compare à un **DCA fixe** de même capital et mesure le **drawdown** (la pire baisse) face au repère de votre profil.

## Simuler un réglage (Trend ou Rainbow)

Dans chaque onglet, après avoir modifié le formulaire (même sans enregistrer : un **brouillon** suffit), lancez la **simulation** : progression affichée, puis le graphique et une **fenêtre de résultats** (investi, vendu, restant, gain, PnL réel/potentiel face au DCA fixe, effets de la modulation ATH, réserve moon…). **Comparer (onglet Rainbow)** : après une simulation, **📌 Mémoriser** garde les réglages et leurs résultats comme référence. Modifiez un réglage, relancez : le bandeau et la fenêtre de résultats montrent l'écart, et les réglages changés sont marqués ●. **↩ Restaurer** recharge les réglages mémorisés (sans les enregistrer). La référence ne vaut que pour le même actif, provider, Trend, régime et la même plage : sinon elle est effacée à la simulation suivante. Une seule simulation tourne à la fois par utilisateur et les résultats sont conservés quelques dizaines de minutes. Avec deux jeux (deux Rainbow, ou deux SMA), le graphique trace en **trait plein** celui qui décide ce jour-là et en **pointillés légers** l'autre. En Trend « SMA uniquement », les graphiques de régression sont masqués. Si les bougies viennent d'un autre exchange, un **avertissement orange** grise les jours concernés : ne concluez pas sur ces jours.

## Actions sur les jeux de réglages

- **Dupliquer** un jeu Système ou le vôtre ;
- **Enregistrer** / **Annuler les modifications** ; un jeu Rainbow est rattaché à un **régime** (UP ou DOWN) à l'enregistrement ;
- **Supprimer** (impossible tant qu'une affectation l'utilise ; un message indique où) ;
- **Créer** à partir de zéro.

## Précautions

- Modifier le jeu de réglages ou l'affectation d'un lien **réinitialise le moteur** de ce lien : il repart à froid.
- Une bonne simulation ne garantit rien : le passé n'annonce pas l'avenir. Utilisez-la pour **comprendre**, pas pour prédire.
- Si vous n'êtes pas sûr, gardez l'affectation Système et ajustez plutôt votre modulation dans [Réglages](#reglages).
