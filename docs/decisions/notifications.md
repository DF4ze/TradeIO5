---
statut: decision
sujet: notifications
cree_le: 2026-12-02
modifié_le: 2026-12-02
empreinte: 37f6446d79
---
# notifications

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Reste à faire : [`known-gaps/notifications.md`](../known-gaps/notifications.md).

- Deux flux séparés : **user** (événements métier du user) et **admin** (alarmes Docteur). Un admin reçoit les deux : il est aussi un user, notifié de **ses propres** actifs (flux user), jamais de ceux des autres.
- Trois canaux : **On App**, **Mail**, **Telegram**.
- Notifs admin = alarmes SYSTEM ; STRATEGY consultatif ([`docteur-admin-ux.md`](docteur-admin-ux.md)), **sauf « actif à valider »** (nouvelle proposition d'actif), notifié aux admins.
- Ce chantier porte le **seuil de persistance** avant INFO → WARN d'une alarme STRATEGY sur lien actif, et la notification user d'une paire retirée / provider déconnecté ([`actifs-dynamiques.md`](actifs-dynamiques.md)).
- **E-mail réel** requis pour le canal Mail (fin du placeholder `<login>@tradeio.local`).
- **Récap quotidien** : les ordres réels exécutés vont dans le récap, pas en notif unitaire. L'heure du récap est un paramètre de notification du user.
- GUI : **cloche** (badge non-lus) dans l'en-tête ; **menu sur le pseudo** (Réglages utilisateur, Notifications, Déconnexion) ; préférences de canaux dans une section « Notifications » de Réglages utilisateur.
- Découpage : **A** socle + On App + GUI + séparation user/admin ; **B** Telegram ; **C** Mail ; **D** récap quotidien, heures calmes, seuil de persistance.
