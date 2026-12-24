---
statut: courant
sujet: aide utilisateur, Journal de décisions
id: journal
titre: Journal de décisions
groupe: Pages
ordre: 7
résumé: Calendrier des décisions, lecture des cases.
public: true
modifié_le: 2026-12-18
empreinte: a1271d9cb9
---
# Journal

Le journal de bord de TradeIO : **chaque jour, ce qu'il a décidé, pourquoi, et ce qui s'est réellement passé.** C'est la page à consulter dès que vous vous demandez « pourquoi cet achat ? » ou « pourquoi rien aujourd'hui ? ».

## Lire une journée

Une carte repliable par jour (la plus récente est ouverte). L'en-tête résume : nombre d'achats, de ventes, d'ordres bloqués, en attente, de jours « rien à faire » et d'alertes. Ces compteurs ne portent que sur le réel (achats en vert, ventes en rouge) ; la simulation tient dans une seule puce turquoise. Le statut du plan (partiel, expiré, échoué, annulé) n'apparaît que si un ordre réel a posé problème. Sur la même ligne, même carte repliée : **total acheté, vendu et frais** ($ et %), réel et simulation séparés ; les frais de simulation sont estimés (≈). Chaque exchange et chaque actif affichent aussi leurs frais. Les motifs sont écrits en phrases claires.

Chaque ligne = un lien (actif sur un exchange) :

| Décision | Ce que ça veut dire |
|---|---|
| **Achat** | TradeIO a acheté. |
| **Renforcé** | Achat plus gros que d'habitude, déclenché par un rebond favorable. |
| **Vente** | TradeIO a vendu une partie de la position. |
| **Reporté** | Le montant était trop petit pour l'exchange : il est ajouté au lendemain (carry). |
| **Bloqué** | L'ordre n'est pas parti (par exemple cash insuffisant, bande atteinte, lecture du marché impossible). La raison est indiquée. |
| **Sans action** | Rien à faire : le marché ne s'y prête pas, ou le lien est désactivé, ou le plan a expiré. C'est normal. |

Une puce **Simulation** signale un lien qui n'envoie pas d'ordres réels.

## Comprendre le montant

Chaque ligne affiche le montant **réellement dépensé**, et dessous, en gris :
- « X du jour + Y de carry = Z voulus » quand un report est repris ;
- la limite appliquée (« plafond de P atteint → S acheté ») ;
- le « report de R en carry » si une partie n'a pas pu être passée.

Deux pastilles signalent une limite : **Plafond atteint** ou **Exécuté en partie** (orange si un ordre est passé mais limité, rouge si l'ordre n'est pas passé).

L'icône **ⓘ** ouvre le détail : ordres, frais réels, slippage (écart entre le prix attendu et obtenu), carry, **« Pourquoi ce montant ? »** et audit du plan.

## L'état de la stratégie

Sous chaque ligne, l'état du moteur avec ses niveaux chiffrés : attente d'un rebond avant d'acheter ou d'un repli avant de vendre, pause après une vente, réserve protégée, surveillance… Ce sont ces états qui expliquent pourquoi le moteur « attend » certains jours.

## Filtrer

Filtres : **alertes seulement**, **masquer « Rien à faire »**, par actif, par exchange, par état et par période. Ouvrez un jour précis avec le lien venu de l'Accueil. Si besoin, la période s'étend jusqu'à 90 jours.

## Actions

- **Réinitialiser le carry** d'un lien depuis le détail de sa ligne ;
- ouvrir la [fiche de l'actif](#fiche-actif) en cliquant sur le symbole.

## Questions fréquentes

**Pourquoi « Plafond atteint » ?** Seuls les achats sont limités : par ordre (vos plafonds et celui du serveur) et par jour (les vôtres). Les ventes ne sont jamais limitées. Ce qui dépasse est repris le lendemain sous forme de carry quand c'est possible.

**Pourquoi « Bloqué » ?** Lisez la raison à côté : cash insuffisant (ajoutez des fonds), bande d'exposition atteinte (voir [Réglages](#reglages)), clé ou lecture impossible (voir [Exchanges](#exchanges)).

**Pourquoi la case est vide sur l'Accueil ?** Soit aucune décision ce jour-là, soit le lien était en simulation (il n'est pas compté dans le calendrier de l'Accueil).
