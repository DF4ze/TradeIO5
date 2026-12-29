---
statut: courant
sujet: aide utilisateur, Accueil
id: accueil
titre: Accueil
groupe: Pages
ordre: 4
résumé: Widgets de l'accueil et leur taille.
public: true
modifié_le: 2026-12-29
empreinte: 0faf733cc6
---
# Accueil

Votre tableau de bord : en un coup d'œil, combien vous avez, combien vous gagnez, et ce que TradeIO fait aujourd'hui. Les chiffres sont mis à jour en direct à partir de vos comptes.

## L'en-tête

En haut de chaque page, des pastilles indiquent l'état global :
- **Simulation** : rien n'est envoyé aux exchanges ;
- **Exécution réelle** : des ordres réels peuvent partir ;
- **Exécution suspendue (kill switch)** : l'administrateur a coupé tous les ordres ; plus rien ne part tant que ce n'est pas levé ;
- l'heure de la **prochaine passe** (le moment où TradeIO analyse et décide) ;
- **Mode démo** si vous consultez un compte de démonstration.

## Choisir ce que vous voyez

- **Sélecteur de portefeuille** : un exchange en particulier, ou **Tous les portefeuilles**. Avec « Tous », les chiffres sont additionnés ; certaines cartes ajoutent un détail par exchange.
- **Période** (7 j, 30 j, 90 j, 1 an, Tout) pour les profits.

## Les cartes

- **Patrimoine** : la valeur totale de vos comptes (soldes lus en direct) et sa courbe estimée.
- **Profits** : le *réalisé* (gains des ventes déjà faites sur la période), le *latent* (gain ou perte sur ce que vous détenez encore), le *total depuis le début* et les **frais cumulés**. L'icône « i » à côté du titre définit chaque terme ; une pastille orange signale une alerte (par exemple un historique incomplet).
- **Détail par actif** : soldes et valeur de chaque actif, regroupés entre exchanges, dépliables.
- **Exposition** : la part de vos comptes investie en cryptos (hors stablecoins) face à celle gardée en cash. Une piste montre vos limites Min et Max (votre bande, voir [Réglages](#reglages)) et un repère indique où vous êtes. Avec plusieurs exchanges, un dépli donne le détail pour chacun.
- **Zone libre** : la bande d'exposition en détail : les marges où TradeIO commence à réguler, et la zone libre entre elles où il ne corrige rien.
- **Cash et autonomie** : vos stablecoins disponibles et le **nombre de jours d'achats** qu'ils couvrent au rythme actuel. C'est votre jauge de carburant.
- **Prix moyen vs cours** : pour chaque actif, votre prix moyen d'achat face au cours du jour : vous voyez d'un coup d'œil si vous êtes en gain ou en perte. En petite taille, la carte affiche autant d'actifs que sa hauteur le permet ; **+ N autres actifs** les montre tous.
- **Transactions** : tous vos achats et ventes par exchange, manuels et TradeIO, avec l'origine, la quantité, le prix, le montant et les frais. Un bouton **Actualiser** relit l'exchange.
- **Frais** : le poids des frais face au capital investi, au volume échangé et aux gains, par exchange et par actif.
- **Décisions du jour** : ce que TradeIO fait aujourd'hui, actif par actif (un dépli par exchange si plusieurs).
- **Journal de décisions** : un calendrier des 30 derniers jours, une case par jour (voir ci-dessous).
- **Reporté (carry)** : les montants trop petits pour l'exchange, repoussés au lendemain ([Actifs gérés](#actifs-geres)).
- **Puissance** et **Biais** : vos deux curseurs de modulation, en lecture ([Réglages](#reglages)).
- **Macro**, **Météo du marché**, **À surveiller**, **Murs BTC**, **Dérivés BTC**, **Avis YouTube** : la lecture du contexte ([Macro](#macro)).

## Lire le calendrier du Journal

Chaque case est un jour, colorée selon la décision principale (priorité : vente, bloqué, renforcé, achat, reporté, sans action). Une case coupée en diagonale = un achat et une vente le même jour ; une case en pointillé = aucune décision. Cliquez sur une case pour le détail par lien, puis ouvrez le jour dans le [Journal](#journal). Seuls les actifs réellement actifs comptent ici : les liens en simulation ou désactivés n'y figurent pas, mais restent visibles dans le Journal.

## Personnaliser l'écran

Le bouton d'édition ouvre le **mode édition** :
- **déplacer** une carte (à la souris ou au clavier) ;
- **changer sa taille** : S (un tiers de la largeur), M (deux tiers) ou L (pleine largeur) ; le contenu s'adapte à la taille ;
- **retirer** une carte ;
- **ajouter** n'importe quelle carte depuis le catalogue ;
- **réinitialiser** pour revenir à l'écran de départ.

Sur téléphone et tablette, déplacez une carte en faisant glisser sa poignée **⋮⋮** (glisser ailleurs fait défiler la page). Une astuce le rappelle tant que vous n'avez pas touché **Compris**.

Votre disposition est enregistrée sur votre compte. Tant que vous n'avez rien enregistré, l'écran suit votre mode d'affichage : Simple (l'essentiel) ou Avancé (plus de cartes).

## Questions fréquentes

**Pourquoi mes profits sont-ils différents d'un autre outil ?** Ici, le gain est calculé par rapport à votre **prix moyen d'achat** et inclut les frais. Voir l'icône « i » de la carte Profits.

**Une valeur me paraît fausse, que faire ?** Cliquez sur **Actualiser** dans la carte Transactions pour relire l'exchange, puis vérifiez que la clé de lecture est valide dans [Exchanges](#exchanges).
