---
statut: decision
sujet: notifications
cree_le: 2026-12-02
modifié_le: 2026-12-02
empreinte: 33e4b628d9
---
# notifications

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Reste à faire : [`known-gaps/notifications.md`](../known-gaps/notifications.md).

- Deux flux séparés : **user** (événements métier du user) et **admin** (alarmes Docteur). Un admin reçoit les deux : il est aussi un user, notifié de **ses propres** actifs (flux user), jamais de ceux des autres.
- Trois canaux : **On App**, **Mail**, **Telegram**.
- Notifs admin = alarmes SYSTEM ; STRATEGY consultatif ([`docteur-admin-ux.md`](docteur-admin-ux.md)), **sauf « actif à valider »** (nouvelle proposition d'actif), notifié aux admins.
- Ce chantier porte le **seuil de persistance** avant INFO → WARN d'une alarme STRATEGY sur lien actif, et la notification user d'une paire retirée / provider déconnecté ([`actifs-dynamiques.md`](actifs-dynamiques.md)).
- Canal Mail : **e-mail réel** visé à terme (fin du placeholder `<login>@tradeio.local`). Le lot C ne traite ni la validité des adresses ni le mot de passe : toute adresse est admise correcte et vérifiée (phase de test : placeholder + « vérifié » par défaut). Restriction / vérification des adresses et gestion du mot de passe = TODO de [`known-gaps/notifications.md`](../known-gaps/notifications.md). L'obtention d'un serveur SMTP fait partie du lot C.
- Lot C, SMTP : relais externe via un **compte Gmail dédié** à TradeIO (mot de passe d'application) tant qu'il n'y a pas de domaine ; relais interchangeable par simples propriétés. **Envoi désactivé** dans les properties de dev et de recette. Pas d'anonymisation de dump dans le lot C (TODO).
- **Récap quotidien** : les ordres réels exécutés vont dans le récap, pas en notif unitaire. L'heure du récap est un paramètre de notification du user.
- GUI : **cloche** (badge non-lus) dans l'en-tête ; **menu sur le pseudo** (Réglages utilisateur, Notifications, Déconnexion) ; préférences de canaux dans une section « Notifications » de Réglages utilisateur.
- **Telegram** : deux bots, un **système** (alarmes Docteur SYSTEM CRIT et « actif à valider » aux admins liés) et un **user** (événements du compte). Types user par défaut sur Telegram : clé d'exchange et plan en difficulté, à ajuster à l'usage.
- Découpage : **A** socle + On App + GUI + séparation user/admin ; **B** Telegram ; **C** Mail ; **D** récap quotidien, heures calmes, seuil de persistance.
