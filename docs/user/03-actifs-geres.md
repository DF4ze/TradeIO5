---
statut: courant
sujet: aide utilisateur, Actifs gérés
id: actifs-geres
titre: Actifs gérés
groupe: Pages
ordre: 5
résumé: Liste des actifs suivis, PnL et liens.
public: true
modifié_le: 2026-12-18
empreinte: 858a416705
---
# Actifs gérés

La liste des cryptos que **TradeIO gère pour vous**. Ce n'est pas tout votre patrimoine : seulement ce que vous lui avez confié. Cette page est aussi l'endroit où vous réglez chaque lien : mode, montant, limites.

## Comment c'est organisé

Un groupe par exchange (avec le total du groupe). Dans chaque groupe, une ligne par **lien** : un lien = une crypto achetée sur un exchange (par exemple BTC sur Kraken). Chaque lien a ses propres réglages et son propre historique.

## Lire une ligne

Une ligne repliée affiche :
- la **quantité détenue** et sa **valeur** du moment ;
- votre **gain ou perte en %** et votre **prix moyen d'achat** ;
- la **dernière décision** de TradeIO (achat, vente, sans action…) ;
- l'**état de la stratégie**, en clair (même libellé que dans le Journal) : attente d'un rebond avant d'acheter, attente d'un repli avant de vendre, pause après une vente (« reprise dans N jours »), réserve protégée… avec les niveaux chiffrés quand il y en a ;
- une **puce d'exécution** : *Réel* (vert), *Réel · à confirmer* (orange), *Simulation* (cyan) ou *✕ Désactivé* (gris) ; un lien suspendu affiche « Suspendu : raison » ;
- des alertes : **frais élevés** (orange) ou **très élevés** (rouge) avec le coût en %, et la puce **Carry** quand un achat a été reporté.

L'icône graphique à côté du symbole ouvre la [fiche de l'actif](#fiche-actif).

## Le détail d'un lien (en dépliant)

- **Prix moyen, cours, latent, réalisé, total** (frais compris).
- **Chemin d'achat** : la route utilisée (par exemple achat direct en USDC, ou en passant par une autre crypto quand l'actif n'est pas directement coté), le **Fee Test** (le coût réel mesuré de cette route, en %, avec son niveau et sa date) et le bouton **Recalculer** pour le mettre à jour.
- **Affectation du lien** : le jeu de réglages de stratégie (Trend, Rainbow) qui pilote ce lien. Le menu liste d'abord les affectations du même exchange, puis celles du Système, puis les vôtres. Changer d'affectation demande une confirmation et **réinitialise le moteur** du lien (il repart de zéro). Pour comprendre ce qu'est une affectation : [Espace Expert](#expert).
- **Montant de base** : ce que TradeIO vise acheter lors d'une journée « normale ».
- **Mode d'exécution** : voir ci-dessous.
- **Retirer cet actif** : archive le lien (confirmation en ligne). L'historique reste consultable, mais plus aucun achat n'est fait.

## Les trois modes d'exécution

| Mode | Ce qui se passe |
|---|---|
| **Désactivé** | Rien n'est joué ni envoyé. |
| **Simulation** | Toute la chaîne est jouée et chiffrée (visible au Journal avec la puce « Simulation »), mais **aucun ordre n'est envoyé**. Idéal pour tester. |
| **Actif** | Des ordres réels peuvent partir sur votre exchange. |

Passer en **Actif** déclenche une validation en ligne : TradeIO calcule les frais si nécessaire puis vous demande de confirmer l'exchange, la route d'achat et le coût. Votre confirmation vaut aussi pour le premier ordre réel. Si l'exécution est activée mais pas encore confirmée (par exemple après un réarmement par l'administrateur), un bandeau vous le dit. Un lien peut être **suspendu** : la raison est affichée à la place de la puce, et le lien reprend quand la cause disparaît.

## Réglages avancés d'un lien (mode d'affichage Avancé)

- **Part vendable de la position** : le pourcentage de votre position que TradeIO a le droit de vendre (100 % par défaut). Mettez 0 % si vous voulez qu'il n'achète que, sans jamais vendre ; 50 % pour garder toujours la moitié à l'abri.
- **Achat minimum** : si un achat du jour est inférieur à ce montant, il n'est pas passé mais **reporté** au lendemain (voir Carry).

## Le carry (report)

Les exchanges imposent un montant minimum par ordre. Quand l'achat du jour est trop petit, TradeIO ne le perd pas : il le **reporte** (puce « Carry 8,00 $ ») et l'ajoute à l'achat suivant (« Carry 8 $ + achat du jour 8 $ = 16 $ »). Changer le montant de base ne remet pas le carry à zéro. Si vous voulez repartir de zéro, utilisez le bouton de remise à zéro du carry du lien (aussi sur la fiche et dans le Journal ; un reset global existe dans les Réglages utilisateur). Cela ne supprime pas l'historique.

## Ajouter un actif

Bouton d'ajout, en trois cartes :
1. **Actif** : recherchez par symbole ou choisissez parmi les plus échangés. Des badges informent : actif dont les réglages ont été éprouvés, actif *en attente de validation* (simulation seule, pas d'ordre réel possible), volume non vérifié, déjà géré. Si aucun exchange n'est connecté, un lien vous renvoie vers [Exchanges](#exchanges).
2. **Où acheter ?** : TradeIO compare les frais de **tous** vos exchanges pour 1 000 $ et affiche, pour chacun, sa meilleure route, son coût et le badge « Le moins cher ». Un exchange sans clé d'écriture est grisé. Le bouton **Valider les frais** chiffre précisément les routes. Si vous choisissez une route plus chère que la moins chère, un avertissement vous le signale (« Choisir la moins chère » ou « Confirmer mon choix »).
3. **Montant de base par jour** (10, 25, 50 ou 100 $).

Le bouton « Ajouter … sur … » crée le lien **sans activer l'exécution réelle**. Le profil que vous avez réglé s'applique tel quel.

## Questions fréquentes

**Pourquoi ma ligne dit « Simulation » alors que j'ai tout configuré ?** Le lien est en mode Simulation : passez-le en Actif (et confirmez) pour envoyer des ordres réels.

**Pourquoi un actif est « en attente de validation » ?** Les réglages de cet actif n'ont pas encore été validés : il reste en simulation tant que ce n'est pas fait.

**Puis-je avoir le même actif sur deux exchanges ?** Oui : ce sont deux liens indépendants, chacun avec son mode et ses limites.
