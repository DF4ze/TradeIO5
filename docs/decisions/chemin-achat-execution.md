---
statut: decision
sujet: chemin-achat-execution
cree_le: 2026-11-10
origine: memoire-claude-migree
modifié_le: 2026-12-06
empreinte: 131265dfde
---
# chemin-achat-execution

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Le "comment c'est fait" est dans architecture/.

- Ordre limit IOC plafonné. Fee Test = somme des legs.
- Job plan dry-run après 23:55, expire 5 min.
- BELOW_MIN : on reporte (carry). Le report est **notifié** à l'utilisateur (événement de notification). Pas de carry sur manque de fonds (`INSUFFICIENT_FUNDS`, décision 2026-12-06) : il faudrait détecter le retour des fonds et prévenir qu'un carry va être joué, pour que l'utilisateur puisse l'annuler ; gardé en TODO ([`../known-gaps/rainbow-dca-chantiers-ouverts.md`](../known-gaps/rainbow-dca-chantiers-ouverts.md)).
- USDT abandonné (2026-10-12) => USDC uniquement (voir regles-transverses).

## Switch Trend (2026-12-24)

- La sortie au switch **et** la ré-entrée sont **immédiates** : jamais étalées. Vente sans plafond ; rachat réduit au plafond par ordre. Renvoi du reliquat et escalier pas encore appliqués : [étude](../etudes/etude-plafonds-ordres.md).

## Plafonds (2026-12-24)

Appliqué : achats seuls, plafond fixe admin, plafond calculé ([14](../architecture/14-execution-reelle.md), verrou 7), contrôle Docteur `BUY_CEILING` et valeur proposée ([12](../architecture/12-doctor.md)), avertissement utilisateur sur le rachat (Réglages). Pas encore : envoi du reliquat après validation admin, renvoi IOC, escalier.

- Les plafonds ne concernent que les **achats** ; **vente sans limite** (un bug qui bascule en cash est préférable à l'inverse).
- Un plafond **fixe et large**, réglé par l'admin.
- Surveillance (passes du Docteur, base seule) : si la configuration d'un utilisateur (wallet, preset, montant, % de rachat) peut dépasser ce plafond => rapport détaillé aux admins (Telegram + mail) et alerte erreur dans l'app.
- Pas de relèvement automatique du plafond : le rapport propose une valeur, l'admin la valide en un clic.
- Surveillance = contrôle Docteur : WARN au-delà de 80 % du plafond, erreur + Telegram / mail au-delà de 100 %.
- Ordre réel au-dessus du plafond malgré tout : DCA bloqué ; rachat au switch écrêté + alarme, reliquat envoyé après validation admin.
- Retour dans la bande : ses plafonds sont conservés (ils servent à étaler).
- Les plafonds réglés par l'utilisateur sont conservés, **à l'achat seulement** (comme ceux de l'admin) : aucune vente bloquée. Avertissement si son plafond limiterait un rachat au switch.
- **Règle directrice** : pour entrer, on a le temps ; sortir doit être immédiat. Mieux vaut manquer des gains que subir une grosse perte.
- Ordres de switch : reliquat d'un IOC partiel renvoyé aussitôt (sortie et ré-entrée). Seuil de coût élargi (2 % au lieu de 0,8 %) pour la **sortie** ; la ré-entrée garde 0,8 %.
- Sortie au switch **en escalier** : tolérance de prix 0,1 / 0,5 / 1 / 2 / 5 %, prix relu à chaque essai, pas de blocage Fee Test ; reliquat retenté ensuite avec alarme ; kill switch prioritaire. Remplace le seuil de sortie à 2 %.
- Détection (switchs, trailing stops) : **reste en D1**, pas d'intrajournalier ([mesure](../etudes/etude-plafonds-ordres.md)).
