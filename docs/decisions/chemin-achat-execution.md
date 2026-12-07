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
