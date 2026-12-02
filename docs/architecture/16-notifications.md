---
statut: courant
sujet: Notifications (lots A, B, C) — modèle Event → Notification → Delivery, notification à la transition, flux user / admin, canaux On App, Telegram et Mail, cloche et menu du pseudo
vérifié_le: 2026-12-02
modifié_le: 2026-12-02
empreinte: d029cea11c
---
# Notifications

Décisions : [`../decisions/notifications.md`](../decisions/notifications.md). Reste à faire (récap, heures calmes, seuil de persistance, adresses e-mail, mot de passe) : [`../known-gaps/notifications.md`](../known-gaps/notifications.md).

## Modèle
- `NotificationEvent` (record, non persisté) : flux, type, gravité, `dedupKey`, message, actif.
- `notification` (`Notification`) : une ligne par destinataire (`user_id`), `flow` USER / ADMIN, `type` (`NotificationType` : les 6 `AlertType`, `DOCTOR_ALARM`, `ASSET_TO_VALIDATE`), `severity` (INFO / WARNING / ERROR), `dedup_key`, `message` (≤ 500), `asset_symbol`, `created_at`, `read_at` (lu), `cleared_at` (condition disparue).
- `notification_delivery` : une ligne par notification et par canal (`ON_APP` / `MAIL` / `TELEGRAM`), `status` PENDING / SENT / FAILED / SKIPPED, `attempts`, `sent_at`, `error`. ON_APP : `SENT` dès la création (la lecture se fait sur la notification elle-même). TELEGRAM et MAIL : `PENDING` à la création si éligible, `next_attempt_at` (prochain essai), unique `(notification_id, channel)` (anti-doublon).
- Migrations `V12__notifications.sql`, `V13__notification_actif_a_valider.sql` (valeur d'enum), `V14__telegram.sql` (liaisons, jetons, `next_attempt_at`, `user_trading_settings.telegram_types`), `V15__telegram_link_bot_id.sql`, `V16__mail.sql` (`user_trading_settings.mail_types`) ; FK `ON DELETE CASCADE` (user → notification → remises).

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

## Canal Telegram (lot B)
Lib `fr.ses10doigts:telegram-bots-mvc` (long polling : pas d'URL publique, compatible VPS derrière tunnel SSH). Accès uniquement via `TelegramBotsGateway` (`ObjectProvider` : `telegram.enabled` absent ⇒ canal désactivé proprement, rien ne plante). Propriétés : [`../operations/configuration.md`](../operations/configuration.md).

- **Deux bots** (`TelegramBotRole`) : `SYSTEM` (flux ADMIN, réservé aux admins) et `USER` (flux USER). Un token = un seul poller ⇒ tokens en prod seulement.
- **Liaison** (`TelegramLinkService`, tables `telegram_link` unique `(user, bot)` et `(chat_id, bot)`, `telegram_link_token`) : l'UI demande un lien `t.me/<bot>?start=<jeton>` ; jeton aléatoire (32 octets, base64url), **seul le SHA-256 est stocké**, usage unique, TTL 15 min, un seul jeton actif par user et bot. `/start <jeton>` (`TelegramLinkBotController`, **chat privé uniquement**) lie le chat ; jeton invalide, expiré, déjà utilisé, compte archivé ou chat déjà lié à un autre compte ⇒ refus. `/stop` ou « Délier » (UI) supprime la liaison. À la première liaison du bot user, types par défaut `CREDENTIAL_PROBLEM` + `PLAN_PROBLEM`.
- **Éligibilité** (`TelegramDeliveryService.enqueue`, appelé par `NotificationService` via `NotificationChannelEnqueuer`, best-effort) : ADMIN = alarme SYSTEM CRIT (`DOCTOR_ALARM`, ERROR) et `ASSET_TO_VALIDATE` ; USER = gravité ≥ WARNING, type choisi pour Telegram (`user_trading_settings.telegram_types`, `null` = jamais réglé, vide = aucun) et non coupé dans l'app. Destinataire non lié ou bot indisponible ⇒ pas de remise.
- **Remise** (`TelegramDeliveryJob`, 30 s → `deliverDue`, 20 par passe, une transaction par remise) : `SENT` ; échec retryable (limite de débit, Telegram indisponible) ⇒ retry à 1, 5 puis 15 min (ou `retry-after` s'il est plus long), `FAILED` au 4e échec ; échec terminal (token rejeté, requête invalide) ⇒ `FAILED` ; bot bloqué ou chat introuvable ⇒ `FAILED` **et liaison supprimée**. Notification clôturée, de plus d'1 h, compte délié ou bot indisponible ⇒ `SKIPPED`. Garantie « au moins une fois » (un arrêt entre l'envoi et l'écriture de `SENT` peut renvoyer un message). Lot par passe, nombre d'essais, backoff et péremption sont communs aux canaux différés : `DeliveryRetryPolicy`.
- **Contenu minimal** (`TelegramMessageFormatter`, textes partagés avec le mail : `NotificationTexts`) : gravité, libellé du type, actif, lien vers l'app ; jamais le `message` de la notification (montants, soldes, identifiants). Admin : identifiant du contrôle seulement.
- **Changement de token** : la liaison mémorise l'identité du bot (`getMe`, `telegram_link.bot_user_id`, V15). Si le token pointe vers un autre bot, la liaison est supprimée au prochain accès (état UI, envoi) ; identité inconnue (liaison antérieure) : adoptée ; Telegram injoignable : liaison conservée.
- **Panne du bot** : contrôle `TELEGRAM_BOT` du Docteur ([`12-doctor.md`](12-doctor.md)).
- **Interface** : Réglages utilisateur > carte « Telegram » (lier / délier par bot, lien et expiration, types envoyés), masquée si aucun bot n'est configuré ; API `/api/user/telegram` ([`../api/rest-endpoints.md`](../api/rest-endpoints.md)). Les jetons expirés ou utilisés sont purgés par `JobRunPurgeJob`.

## Canal Mail (lot C)
Accès SMTP uniquement via `MailGateway` (`ObjectProvider<JavaMailSender>` : `spring.mail.host` absent ⇒ pas de sender ⇒ canal désactivé proprement ; expéditeur `tradeio.mail.from` obligatoire). Relais interchangeable par propriétés (`spring.mail.*`), aucun code propre à un fournisseur. Propriétés : [`../operations/configuration.md`](../operations/configuration.md). Dev et recette : pas de `spring.mail.host` ⇒ aucun envoi.
- **Éligibilité** (`MailDeliveryService.enqueue`, même contrat que Telegram) : ADMIN = alarme SYSTEM CRIT (`DOCTOR_ALARM`, ERROR) et `ASSET_TO_VALIDATE`, si le type est coché ; USER = gravité ≥ WARNING, type coché pour le mail et non coupé dans l'app. Types stockés dans `user_trading_settings.mail_types` (noms de `NotificationType`) ; `null` = jamais réglé = défauts (`CREDENTIAL_PROBLEM` + `PLAN_PROBLEM`, plus les types admin pour un admin), vide = aucun (`MailPreferencesService`). Les types admin ne sont proposés qu'aux admins.
- **Destinataire** : `user.email`. Hypothèse du lot : toute adresse est correcte et vérifiée (restriction / vérification = TODO de [`../known-gaps/notifications.md`](../known-gaps/notifications.md)). Adresse vide ou placeholder `@tradeio.local` (`SshAccessService.EMAIL_DOMAIN`) ⇒ remise `SKIPPED` (jamais envoyée au relais). `tradeio.mail.redirect-to` (tests) réécrit tout destinataire vers une boîte unique, placeholder compris.
- **Remise** (`MailDeliveryJob`, 30 s → `deliverDue`) : `DeliveryRetryPolicy` comme Telegram. `SENT` ; relais injoignable ou erreur temporaire (`UNAVAILABLE`) ⇒ retry 1, 5, 15 min, `FAILED` au 4e échec ; identifiants refusés (`AUTH`) ou destinataire rejeté (`REJECTED`) ⇒ `FAILED` immédiat ; cause dans `notification_delivery.error` (sans contenu du mail). Notification clôturée, de plus d'1 h, relais retiré ou adresse non distribuable ⇒ `SKIPPED`.
- **Contenu minimal** (`MailMessageBuilder`, gabarit Thymeleaf `templates/mail/notification.html`, version texte + HTML) : gravité, libellé du type (`NotificationTexts`), actif, lien vers l'app ; jamais le `message` de la notification ni montant ni solde. Expéditeur `tradeio.mail.from-name` (défaut `TradeIO`).
- **Désinscription par type** (`MailUnsubscribeService`) : lien sans état `GET /api/auth/mail/unsubscribe?u=<userId>&t=<TYPE>&s=<signature>`, signature HMAC-SHA256 de `userId:TYPE` avec `tradeio.mail.unsubscribe-secret` (secret gitignoré). GET = page de confirmation (les scanners de liens ne désinscrivent personne), POST = désinscription (bouton, ou « one-click » RFC 8058 via les en-têtes `List-Unsubscribe` / `List-Unsubscribe-Post`). Désinscrire retire le seul type de `mail_types`. Secret ou `tradeio.mail.app-url` absents ⇒ pas de lien ni d'en-tête (désinscription par Réglages). Les liens ne sont joignables que si l'app l'est : derrière le tunnel SSH, `app-url` = URL locale du tunnel.
- **Panne du relais** : contrôle `MAIL_SMTP` du Docteur ([`12-doctor.md`](12-doctor.md)).
- **Interface** : Réglages utilisateur > carte « E-mail » (adresse en lecture seule, types par mail dont les types admin pour un admin, bouton « Tester l'envoi » en dev), masquée si aucun relais n'est configuré ; API `/api/user/mail` ([`../api/rest-endpoints.md`](../api/rest-endpoints.md)).
