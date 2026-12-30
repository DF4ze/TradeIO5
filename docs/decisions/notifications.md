---
statut: decision
sujet: notifications
cree_le: 2026-12-02
modifié_le: 2026-12-30
empreinte: 62842feb0c
---
# notifications

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Reste à faire : [`known-gaps/notifications.md`](../known-gaps/notifications.md).

- Deux flux séparés : **user** (événements métier du user) et **admin** (alarmes Docteur). Un admin reçoit les deux : il est aussi un user, notifié de **ses propres** actifs (flux user), jamais de ceux des autres.
- **Condition résolue** (alarme résolue, condition user disparue, escalade) : la notification On App passe **lue** et reste consultable (inactive), jamais supprimée. Récap quotidien exclu.
- Trois canaux : **On App**, **Mail**, **Telegram**.
- Notifs admin = alarmes SYSTEM ; STRATEGY consultatif ([`docteur-admin-ux.md`](docteur-admin-ux.md)), **sauf « actif à valider »** (nouvelle proposition d'actif) et **« plafond d'achat dépassable »** (`BUY_CEILING` CRIT), notifiés aux admins.
- **Seuil de persistance** (lot D) : une alarme STRATEGY sur lien actif reste INFO **3 jours** (configurable) avant WARN ; elle s'applique au lien suspendu **et** au plan en défaut (fonds, plafond : série de jours consécutifs d'un même user). La notification user d'une paire retirée / provider déconnecté ([`actifs-dynamiques.md`](actifs-dynamiques.md)) se déclenche au passage WARN.
- Canal Mail : **e-mail réel et vérifié** par lien, obligatoire à la création de compte (admin et inscription publique). Adresses existantes hors placeholder : « non vérifiées » jusqu'au clic ; `System` n'est pas modifié. Le user peut se renvoyer le lien (immédiat, puis 5 min, puis 30 min, puis stop sur 24 h ; échec d'envoi non compté, signalé comme erreur technique) ; **aucune temporisation côté admin**.
- **Mot de passe oublié** : lien sur la page de connexion, saisie de l'**adresse e-mail** ; si elle existe, envoi d'un message de réinitialisation permettant de poser un nouveau mot de passe. Réinitialisation aussi accessible depuis Réglages utilisateur.
- **Redirection des e-mails** vers une boîte de test : activable / désactivable par case à cocher Admin, signalée par un WARN du Docteur tant qu'elle est active.
- Lot C, SMTP : relais externe via un **compte Gmail dédié** à TradeIO (mot de passe d'application) tant qu'il n'y a pas de domaine ; relais interchangeable par simples propriétés. **Dev : envoi actif avec redirection. Recette : envoi désactivé.** Pas d'anonymisation de dump dans le lot C (TODO).
- **Récap quotidien** : les ordres réels exécutés vont dans le récap, pas en notif unitaire. L'heure du récap est un paramètre de notification du user : défaut **10:00**, dans le fuseau du user. Récap actif par défaut sur On App, Mail et Telegram ; sur Mail et Telegram : comptes et actifs seulement, **sans montant**. Rien à dire = pas de récap.
- **Heures calmes** (lot D) : plage par user pendant laquelle les remises Telegram / Mail sont différées (On App inchangé), désactivées par défaut. Seule l'alarme SYSTEM CRIT du flux admin n'est jamais différée ; « actif à valider » et le flux user le sont.
- **Fuseau par user** (défaut Europe/Paris), rangé avec les réglages de notification, pour les heures calmes et le récap.
- **Carry** : un achat reporté sous le minimum du provider est notifié une fois par lien (pas de relance tant que le report dure, clôture quand l'achat passe) ; lignes en simulation ignorées ; événement informatif, sans montant hors de l'app.
- **Digest au réveil** : les remises différées sont regroupées en un message par canal (Telegram : un par bot ; Mail : un seul, flux user et admin réunis) ; une seule en attente = envoi tel quel ; éligibilité revérifiée au réveil.
- **Cash bas** : paliers d'autonomie 30 / 14 / 7 jours, réglés par l'**admin** (pas par user) ; une alerte à chaque palier plus urgent franchi ; évalué **une fois par jour** après la passe (pas de cron 5 min) ; un seul message regroupant les wallets concernés, citant le cash disponible ailleurs (virement manuel) ; rappel tous les **7 jours** tant que ça dure ; un wallet neuf pas encore crédité est alerté aussi. Important : App + Telegram + Récap.
- GUI : **cloche** (badge non-lus) dans l'en-tête ; **menu sur le pseudo** (Réglages utilisateur, Notifications, Déconnexion) ; préférences dans Réglages utilisateur, présentées en **tableau** événements × canaux (comme le tableau des défauts ci-dessous).
- **Telegram** : deux bots, un **système** (flux admin) et un **user** (événements du compte).
- Découpage : **A** socle + On App + GUI + séparation user/admin ; **B** Telegram ; **C** Mail ; **D** récap quotidien, heures calmes, seuil de persistance (faits).

## Matrice et défauts
- **Un seul modèle** : événement × canal (App, Telegram, E-mail, Récap) par user ; « récap seulement » = seule la case Récap. Pas de seuil de gravité caché.
- Règle des défauts : **critique** => tous canaux, On App **verrouillé** (même chez un compte qui l'avait coupé) ; **important** => App + Telegram + Récap ; **informatif** => App + Récap.
- Table creuse : une case jamais touchée suit les défauts du moment. Comptes existants : réglages repris et figés ; nouveaux événements en App + Récap seulement pour eux.
- Plan partiel / expiré = événement distinct (non verrouillé) du plan bloqué / échoué. Switch de régime notifié dans les deux sens. Pas de ligne par contrôle du Docteur.

Défauts (source dans le code : `NotificationCatalog`) :

| Événements | App | Telegram | E-mail | Récap |
|---|---|---|---|---|
| clé rejetée, plan bloqué / échoué, issue d'ordre inconnue | 🔒 | ✔ | ✔ | ✔ |
| plan partiel / expiré, lien suspendu, cash bas, achat bloqué, non tradable, transit, switch de régime | ✔ | ✔ | · | ✔ |
| données indisponibles, borne d'exposition, ordre limité, achat reporté (carry) | ✔ | · | · | ✔ |
| ordres exécutés | — | — | — | ✔ |
| récap quotidien | ✔ | ✔ | ✔ | — |
| admin : alarme système CRIT | 🔒 | ✔ | ✔ | — |
| admin : alarme système WARN | ✔ | · | · | — |
| admin : actif à valider | ✔ | ✔ | · | — |
