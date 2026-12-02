---
statut: courant
sujet: Notifications (lot A) — modèle Event → Notification → Delivery, notification à la transition, flux user / admin, canal On App, cloche et menu du pseudo
vérifié_le: 2026-12-02
modifié_le: 2026-12-02
empreinte: 1b2ffba161
---
# Notifications

Décisions : [`../decisions/notifications.md`](../decisions/notifications.md). Reste à faire (Telegram, Mail, récap, heures calmes, seuil de persistance) : [`../known-gaps/notifications.md`](../known-gaps/notifications.md).

## Modèle
- `NotificationEvent` (record, non persisté) : flux, type, gravité, `dedupKey`, message, actif.
- `notification` (`Notification`) : une ligne par destinataire (`user_id`), `flow` USER / ADMIN, `type` (`NotificationType` : les 6 `AlertType`, `DOCTOR_ALARM`, `ASSET_TO_VALIDATE`), `severity` (INFO / WARNING / ERROR), `dedup_key`, `message` (≤ 500), `asset_symbol`, `created_at`, `read_at` (lu), `cleared_at` (condition disparue).
- `notification_delivery` : une ligne par notification et par canal (`ON_APP` / `MAIL` / `TELEGRAM`), `status` PENDING / SENT / FAILED / SKIPPED, `attempts`, `sent_at`, `error`. Lot A : ON_APP seul, `SENT` dès la création (la lecture se fait sur la notification elle-même).
- Migrations `V12__notifications.sql`, `V13__notification_actif_a_valider.sql` (valeur d'enum) ; FK `ON DELETE CASCADE` (user → notification → remises).

## Notifier à la transition
`NotificationService.publish` : si aucune notification n'est ouverte (`cleared_at` nul) pour `(destinataire, dedupKey)` → création + remise On App. Tant que la condition dure, rien de plus, **lue ou non**. Gravité en hausse → l'ancienne est clôturée et une nouvelle est créée ; gravité égale ou en baisse → rien. Condition disparue → `cleared_at` posé, la notification reste consultable ; réapparition → nouvelle notification.

## Deux flux séparés
Un admin est aussi un user : il reçoit le flux USER pour **ses propres** actifs et, en plus, le flux ADMIN. Un user ne voit jamais le flux d'un autre ; le flux ADMIN n'est créé que pour les admins actifs (`ROLE_ADMIN`, non archivés) et filtré côté serveur à la lecture.

- **USER** : `UserNotificationJob` (5 min, `tradeio.notifications.interval-ms`, premier passage `tradeio.notifications.initial-delay-ms` = 90 s) → `UserNotificationService.syncAll` : pour chaque user actif, `UserAlertService.alerts(user)` (dérivation en base, aucun appel exchange, types coupés par le user exclus) devient une liste d'événements, alignée sur les notifications ouvertes (`syncUserFlow`). `dedupKey` = type + lien (`bindingId`), sinon actif, sinon jour du plan. Les types coupés ne génèrent plus de notification (leurs notifications ouvertes sont clôturées).
- **ADMIN** : `AlarmService` appelle `AdminAlarmNotifier` à chaque ouverture / réouverture / mise à jour d'alarme et à sa résolution. Alarmes **SYSTEM** WARN (→ WARNING) et CRIT (→ ERROR), plus l'alarme STRATEGY **« actif à valider »** (`NEW_ASSET_PROPOSAL`, type `ASSET_TO_VALIDATE`, avec l'actif ; [`15m-pipeline-nouvel-actif.md`](15m-pipeline-nouvel-actif.md)) ; les autres STRATEGY et INFO ne notifient pas ([`12-doctor.md`](12-doctor.md)). `dedupKey` = `ALARM:<alarmKey>`. Résolution de l'alarme → notification clôturée ; l'acquittement ne la touche pas. Le `UserNotificationJob` rattrape aussi toutes les alarmes ouvertes (`syncOpenAlarms`, notamment « actif à valider » levé hors passe ou avant le déploiement). Transaction propre (`REQUIRES_NEW`) + best-effort : un échec est loggé et n'affecte jamais l'alarme.

`UserAlertService` reste le détecteur pur (état courant) : il alimente aussi les bannières de l'accueil.

## Canal On App (API)
`/api/user/notifications` (`UserNotificationController`, authentifié) : liste paginée (`?unread=&page=&size`, 100 max), `GET /unread-count` → `{user, admin, total}`, `POST /{id}/read` (404 si la notification n'est pas la sienne), `POST /read-all`. Détail : [`../api/rest-endpoints.md`](../api/rest-endpoints.md).

## Interface (`/app` et `/admin`)
Fragment `topbar` (`app/fragments.html`), inclus dans toutes les pages `/app` et la page Administration ; `js/notifications.js`.
- **PC (≥ 900 px)** : pas de barre du haut ni de cloche. Le **pseudo est en bas du menu latéral** (`#tio-me`) avec le compteur de non-lus ; il ouvre le menu (Réglages utilisateur, Notifications + compteur, Déconnexion) affiché à droite du menu latéral. « Notifications » ouvre le panneau.
- **Mobile** : barre collante en haut (logo, cloche avec badge, pseudo + menu).
- **Panneau** : liste, filtre « Non lues », « Tout marquer lu » ; clic = marque lu puis ouvre l'actif, ou, pour le flux admin, `/admin#doctor` (onglet Diagnostic, alarmes SYSTEM) / `/admin#assets` (onglet Actifs, actif à valider), avec bascule d'onglet directe si on est déjà sur `/admin`. Étiquette « Admin ». Poll 60 s. Mode démo (`?demo=1`) : jeu d'exemple local.
Réglages utilisateur : section « Notifications » (canal On App actif, bascule par type : remplace l'ancienne carte « Alertes dans l'application »).

## Purge
`JobRunPurgeJob` (quotidien, [`12-doctor.md`](12-doctor.md)) supprime les notifications clôturées depuis plus de 90 jours (et leurs remises). Une notification dont la condition dure n'est jamais purgée.
