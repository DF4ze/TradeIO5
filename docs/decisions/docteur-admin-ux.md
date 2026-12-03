---
statut: decision
sujet: docteur-admin-ux
cree_le: 2026-11-10
origine: memoire-claude-migree
modifié_le: 2026-12-03
empreinte: 3fe58e15b2
---
# docteur-admin-ux

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Le "comment c'est fait" est dans architecture/.

- Docteur = observateur seul (aucune action). Alarmes admin ; pas de notification pour l'instant.
- Config en couches local/prod/VPS.
- Page admin exécution : kill switch, plafonds 30 USD/ordre, 100 USD/jour ; endpoints console en bulk.
- Alarmes scindées par catégorie **SYSTEM** (fonctionnement : internet, logs ERROR, jobs, DB…) / **STRATEGY** (déroulement de la stratégie : solde, plafonds, simulation, exposition). Le Diagnostic ne montre que SYSTEM ; un **nouvel onglet Stratégie** porte STRATEGY. Technique : [`etudes/etude-separation-alarmes-systeme-strategie.md`](../etudes/etude-separation-alarmes-systeme-strategie.md).
- STRATEGY sur binding en simulation (ou lien non actif) : alarme visible en sévérité `INFO`, **sans incrémenter** le compteur d'alertes. Un solde insuffisant n'est pas une panne : même traitement.
- Notifications : uniquement SYSTEM ; le tri des alarmes est fait avant. Chantier : [`notifications.md`](notifications.md).
- Classement tranché (2026-11-28) : `LINK_SUSPENDED` = STRATEGY ; `NEW_ASSET_PROPOSAL` (actif à valider) = STRATEGY en sévérité **CRIT** ; `TRANSIT_STOCK` = SYSTEM. Un défaut STRATEGY sur lien actif (lien suspendu, plan en défaut de fonds ou de plafond) reste **INFO tant qu'il n'a pas persisté 3 jours** (seuil `tradeio.doctor.strategy-warn-after-days`), puis passe WARN ; la notification user de ce défaut se déclenche au passage WARN. Les CRIT ne sont jamais retardés.
