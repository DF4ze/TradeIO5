---
statut: courant
sujet: Notifications — modèle Event → Notification → Delivery, catalogue et matrice événement × canal par user, notification à la transition, flux user / admin, On App, Telegram, Mail, récap, heures calmes, fuseau, cloche
vérifié_le: 2026-12-02
modifié_le: 2026-12-07
empreinte: 629a540ed1
---
# Notifications

Décisions (dont défauts et verrous) : [`../decisions/notifications.md`](../decisions/notifications.md). Reste à faire : [`../known-gaps/notifications.md`](../known-gaps/notifications.md). Canaux Telegram et Mail : [`16a-notifications-canaux-externes.md`](16a-notifications-canaux-externes.md).

## Modèle
- `NotificationEvent` (record, non persisté) : flux, type, gravité, `dedupKey`, message, actif.
- `notification` (`Notification`) : une ligne par destinataire (`user_id`), `flow` USER / ADMIN, `type` (`NotificationType` : les `AlertType`, `REGIME_SWITCH`, `BAND_LIMIT`, `ORDER_CLAMPED`, `CARRY`, `DAILY_RECAP`, `DOCTOR_ALARM`, `ASSET_TO_VALIDATE`), `severity` (INFO / WARNING / ERROR), `dedup_key`, `message` (≤ 500), `asset_symbol`, `created_at`, `read_at` (lu), `cleared_at` (condition disparue).
- `notification_delivery` : une ligne par notification et par canal (`ON_APP` / `MAIL` / `TELEGRAM`), `status` PENDING / SENT / FAILED / SKIPPED, `attempts`, `sent_at`, `error`. ON_APP : créée `SENT` si la case App est cochée ; **sans elle la notification n'apparaît ni dans la cloche, ni dans la liste, ni dans les compteurs**. TELEGRAM et MAIL : `PENDING` si éligible, `next_attempt_at` (prochain essai), `defer_until` (fin des heures calmes), unique `(notification_id, channel)`.
- `notification_preference` : écarts au défaut, une ligne par `(user_id, event_code, channel)` avec `enabled`.
- Migrations `V12` à `V17`, `V19` (voir [`07-security.md`](07-security.md)), `V21` (fuseau), `V22__notification_preference.sql` (table, enum), `V28__notification_carry.sql` (valeur `CARRY` de l'enum `notification.type`), `V31__notification_retour_bande.sql` (valeurs `RETURN_DONE`, `RETURN_CANCELLED`, `RETURN_SIGNAL_OPPOSITE`), `V23__notification_preference_reprise.sql` (reprise des anciens réglages en lignes explicites pour les comptes existants) ; FK `ON DELETE CASCADE`.

## Catalogue et préférences
- **`NotificationCatalog`** : source unique des événements (flux, thème, gravité C / I / N, libellé, aide, canaux proposés, défauts, verrous) ; son ordre est celui de l'écran. Canaux de préférence (`PreferenceChannel`) : `ON_APP`, `TELEGRAM`, `MAIL`, `RECAP`. Un événement = un `NotificationType`, sauf `DOCTOR_ALARM` scindé en `SYSTEM_CRIT` (ERROR) / `SYSTEM_WARN`.
- Thèmes : Exécution (`PLAN_PROBLEM`, `ORDER_UNKNOWN`, `PLAN_INCOMPLETE`, `TRANSIT_STOCK`, `ORDER_CLAMPED`), Clés et exchanges (`CREDENTIAL_PROBLEM`, `DATA_UNAVAILABLE`), Liens et actifs (`LINK_SUSPENDED`, `BUY_BLOCKED`, `NOT_TRADABLE`, `BAND_LIMIT`), Stratégie (`REGIME_SWITCH`, `CARRY`, `RETURN_DONE`, `RETURN_CANCELLED`, `RETURN_SIGNAL_OPPOSITE`, `MACRO_EVENT` déclaré sans émetteur, donc masqué), Synthèse (`ORDERS_EXECUTED` : récap seul ; `DAILY_RECAP` : pas de case Récap), Administration (`SYSTEM_CRIT`, `SYSTEM_WARN`, `ASSET_TO_VALIDATE` : pas de case Récap, admins seuls).
- **`NotificationPreferenceService`** : valeur effective = verrou (On App des événements critiques) ?? ligne du user ?? défaut. Table creuse : une case jamais touchée suit le défaut. « Rétablir les défauts » supprime les lignes.
- Une notification n'est créée que si au moins une case de l'événement est cochée.
- API `/api/user/notifications/preferences` (`NotificationMatrixService`) : sections, colonnes (canal configuré ou motif), lignes et cases ; le front n'a aucune liste ni défaut en dur.

## Notifier à la transition
`NotificationService.publish` : si aucune notification n'est ouverte (`cleared_at` nul) pour `(destinataire, dedupKey)` → création + remise On App. Tant que la condition dure, rien de plus, **lue ou non**. Gravité en hausse → l'ancienne est clôturée et une nouvelle est créée ; gravité égale ou en baisse → rien. Condition disparue → `cleared_at` posé **et `read_at` aussi** (badge de la cloche = conditions actives seulement), la notification reste consultable (`active=false`) ; réapparition → nouvelle notification.

## Deux flux séparés
Un admin est aussi un user : il reçoit le flux USER pour **ses propres** actifs et, en plus, le flux ADMIN. Un user ne voit jamais le flux d'un autre ; le flux ADMIN n'est créé que pour les admins actifs (`ROLE_ADMIN`, non archivés) et filtré côté serveur à la lecture.

- **USER** : `UserNotificationJob` (5 min, `tradeio.notifications.interval-ms`, premier passage `tradeio.notifications.initial-delay-ms` = 90 s) → `UserNotificationService.syncAll` : pour chaque user actif, les événements dérivés en base (aucun appel exchange) sont alignés sur les notifications ouvertes (`syncUserFlow`). Un événement dont toutes les cases sont décochées ne génère rien (ses notifications ouvertes sont clôturées). `DAILY_RECAP` n'est jamais clos par l'alignement. Sources :
  - `UserAlertService.derive` (état courant ; `dedupKey` = type + lien, sinon actif, sinon jour du plan). Plan : `BLOCKED` / `FAILED` → `PLAN_PROBLEM` (ERROR) ; `PARTIAL` hors simulation seule, ou `EXPIRED` avec une étape réelle non exécutée → `PLAN_INCOMPLETE` (WARNING) ; étape `UNKNOWN`, ou `EXECUTING` au-delà de `DoctorDefaults.PLAN_STUCK_MINUTES` → `ORDER_UNKNOWN` (ERROR).
  - Alarme `KEY_REJECTED` CRIT ouverte au nom du user → `CREDENTIAL_PROBLEM` (`CREDENTIAL_PROBLEM:key:<code>/<portée>`).
  - `UserEventDetector` (INFO) : `ORDER_CLAMPED` (dernier plan limité au plafond, clé par jour) ; `BAND_LIMIT` (dernier blocage par la bande plus récent que le dernier achat / vente, sur `NotificationDefaults.BAND_LIMIT_WINDOW_DAYS`, clé par lien) ; `REGIME_SWITCH` (jeu actif différent entre deux jours consécutifs à config égale, les deux sens, clé affectation + jour). `RETURN_DONE` / `RETURN_CANCELLED` (retour dans la bande terminé, ou annulé automatiquement (bande modifiée, ou aucun lien éligible aux petits montants : le message porte le motif) ; l'annulation voulue ne notifie pas ; fenêtre `RETURN_END_WINDOW_DAYS`, clé par demande) et `RETURN_SIGNAL_OPPOSITE` (retour appliqué alors que le signal du jour allait à l'inverse, clé lien + jour) : [`08d`](08f-rainbow-retour-bande.md) ; le plafond de retour est signalé par `ORDER_CLAMPED`. `CARRY` (dernier plan : une ligne d'actif non simulée dont `carryOutUsd` > 0, clé `CARRY:<wallet>:<actif>`, sans appel exchange) : condition qui dure, ouverte au premier report, sans relance tant que le report dure, clôturée quand le carry retombe à 0 (achat passé) ; le montant du message est celui de l'ouverture, hors de l'app il ne sort jamais (texte générique). `REGIME_SWITCH` est **ponctuel** : non clos tant qu'il a moins de `ONE_SHOT_TTL_DAYS` jours et qu'aucun switch plus récent ne le remplace.
  - **Lien suspendu** (`LINK_SUSPENDED`) : `UserNotificationService.sync` ajoute aux événements une notification USER (WARNING) par alarme `LINK_SUSPENDED` **WARN** ouverte dont `doctor_alarm.owner_user_id` est le user (clé = `LINK_SUSPENDED:<lien>`). L'alarme n'est WARN qu'après le seuil de persistance ([`12-doctor.md`](12-doctor.md)) : la notification apparaît à ce passage, se clôt à la résolution de l'alarme ; l'acquittement admin n'y change rien ; lien en simulation ou désactivé (INFO) : jamais.
- **ADMIN** : `AlarmService` appelle `AdminAlarmNotifier` à chaque ouverture / réouverture / mise à jour d'alarme et à sa résolution. Alarmes **SYSTEM** WARN (→ WARNING) et CRIT (→ ERROR), plus l'alarme STRATEGY **« actif à valider »** (`NEW_ASSET_PROPOSAL`, type `ASSET_TO_VALIDATE`, avec l'actif ; [`15m-pipeline-nouvel-actif.md`](15m-pipeline-nouvel-actif.md)) ; les autres STRATEGY et INFO ne notifient pas ([`12-doctor.md`](12-doctor.md)). `dedupKey` = `ALARM:<alarmKey>`. Résolution de l'alarme → notification clôturée ; l'acquittement ne la touche pas. Le `UserNotificationJob` rattrape aussi toutes les alarmes ouvertes (`syncOpenAlarms`, notamment « actif à valider » levé hors passe ou avant le déploiement). Transaction propre (`REQUIRES_NEW`) + best-effort : un échec est loggé et n'affecte jamais l'alarme.

`UserAlertService.alerts` (mêmes alertes, filtrées sur la case App) alimente les bannières de l'accueil. Plan `PARTIAL` sans motif d'exécution dont tout le non-exécuté est en simulation (`RainbowLiveOrderPlan.unexecutedOnlySimulated`) : aucune alerte.

## Canal On App (API)
`/api/user/notifications` (`UserNotificationController`, authentifié) : liste paginée (`?unread=&page=&size`, 100 max), `GET /unread-count` → `{user, admin, total}`, `POST /{id}/read` (404 si la notification n'est pas la sienne), `POST /read-all`. Détail : [`../api/rest-endpoints.md`](../api/rest-endpoints.md).

## Récap quotidien (lot D)
`DailyRecapJob` (`tradeio.notifications.recap-cron`, défaut toutes les 15 min, cron planifié en Europe/Paris ; `JobRunRecorder`, nom `DailyRecapJob`, attendu par le Docteur : [`12-doctor.md`](12-doctor.md)) → `DailyRecapService.runDue`. Pour chaque user actif dont l'heure de récap (`user_trading_settings.recap_minute`, minutes depuis minuit dans son fuseau, défaut 10:00) est passée et dont le jalon `last_recap_at` n'est pas du jour de ce fuseau : fenêtre `[jalon, maintenant)` (rattrape un arrêt du serveur ; sans jalon : 24 h), jalon avancé, récap précédent clos. Contenu : ordres réels exécutés (`RainbowLiveOrderStep` `FILLED`/`PARTIAL` envoyés dans la fenêtre, par actif et sens) et notifications USER créées dans la fenêtre (par type). Les ordres n'y figurent que si `ORDERS_EXECUTED` × Récap est coché, les autres événements s'ils ont la case Récap. **Rien à dire ⇒ aucune notification** ; ligne `DAILY_RECAP` entièrement décochée ⇒ jalon avancé seulement.
Le récap est une `Notification` USER `DAILY_RECAP`, INFO, `dedupKey` = `DAILY_RECAP:<date locale du user>` : On App, remises et purge communes. Son message ne contient que des comptes et des actifs (aucun montant ni solde) : c'est le seul `message` qui sort sur Mail et Telegram (`NotificationTexts.body`). Canaux : ligne `DAILY_RECAP` de la matrice (aucun seuil de gravité) ; Telegram exige le bot user lié, Mail une adresse distribuable.

## Fuseau par user
`user_trading_settings.time_zone` : identifiant de région IANA (ou `UTC`), jamais un offset fixe ; nul = Europe/Paris (`NotificationDefaults.DEFAULT_ZONE`), valeur devenue inconnue = défaut + WARN. Utilisé par les heures calmes et le récap. Passage heure locale → instant (`LocalTimes`) : heure inexistante (heure d'été) = instant du saut ; heure doublée (heure d'hiver) = 1re occurrence, 2e si la 1re est passée. Les remises déjà différées gardent leur `defer_until` si le fuseau ou la plage change.

## Heures calmes (lot D)
Plage par user `quiet_start_min` / `quiet_end_min` (fuseau du user, peut franchir minuit ; vide ou égale = aucune, défaut). À `enqueue` (Mail, Telegram), si l'instant est dans la plage, la remise reste `PENDING` avec `next_attempt_at` = `defer_until` = fin de plage (`NotificationSettingsService.deferUntil`) ; On App est inchangé. La péremption d'une remise différée se mesure depuis `defer_until` (`DeliveryRetryPolicy.isObsolete(n, deferUntil, now)`). **Jamais différée** : l'alarme SYSTEM CRIT du flux admin (`DOCTOR_ALARM`, ERROR) ; l'actif à valider, le flux user et le récap le sont.

### Digest au réveil
Les jobs de remise traitent à part les remises différées dues (`findDueDeferred`, sans limite de lignes ; 20 groupes par passe, `DeferredGroups`) : un groupe par destinataire et bot sur Telegram, par destinataire sur Mail (flux USER et ADMIN réunis). Aucune table ni identifiant de digest : chaque remise garde sa ligne.
- À l'envoi : notification clôturée ou périmée, ou plus éligible (case décochée, désinscription) ⇒ `SKIPPED`. Il en reste une ⇒ message unitaire ; deux ou plus ⇒ digest.
- Contenu (`NotificationDigest`, minimal) : nombre, une ligne par type avec compte et actifs (5 max puis `+n`), récap différé repris avec son texte, gravité la plus haute, lien `/app?notifications=1` (ouvre le panneau) ou `/admin#assets` / `/admin#doctor`. Mail : gabarit `templates/mail/digest.html`, section Administration, un lien de désinscription par événement, pas d'en-tête `List-Unsubscribe`.
- Issue commune au groupe : `SENT`, `FAILED` ou même échéance de retry (le groupe reste uni, `defer_until` conservé) ; bot bloqué ⇒ liaison supprimée.

Aucun contrôle du Docteur ne porte sur les remises `PENDING` : une remise différée n'alarme pas.

## Interface (`/app` et `/admin`)
Fragment `topbar` (`app/fragments.html`), inclus dans toutes les pages `/app` et la page Administration ; `js/notifications.js`.
- **PC (≥ 900 px)** : pas de barre du haut ni de cloche. Le **pseudo est en bas du menu latéral** (`#tio-me`) avec le compteur de non-lus ; il ouvre le menu (Réglages utilisateur, Notifications + compteur, Déconnexion) affiché à droite du menu latéral. « Notifications » ouvre le panneau.
- **Mobile** : barre collante en haut (logo, cloche avec badge, pseudo + menu).
- **Panneau** : liste, filtre « Non lues », « Tout marquer lu » ; clic = marque lu puis ouvre l'actif, ou, pour le flux admin, `/admin#doctor` (onglet Diagnostic, alarmes SYSTEM) / `/admin#assets` (onglet Actifs, actif à valider), avec bascule d'onglet directe si on est déjà sur `/admin`. Étiquette « Admin ». Poll 60 s. Mode démo (`?demo=1`) : jeu d'exemple local.
Réglages utilisateur (`page-settings-user.js`), sur 2 colonnes : Mode d'affichage + Compte, puis E-mail + Telegram (si un bot est configuré). Ensuite :
- **Matrice** « Notifications » (et « Notifications : administration » pour un admin) : lignes = événements groupés par thème, colonnes App / Telegram / E-mail / Récap ; ✔ / · cliquable (enregistré à la case), 🔒 verrou, — non proposé ; canal non configuré = colonne grisée avec motif sous le tableau, valeurs conservées ; « Rétablir les défauts » (second clic de confirmation). Tient sur mobile sans défilement horizontal.
- Carte « Récap quotidien et heures calmes » : fuseau, heure du récap (pas de 15 min), plage d'heures calmes (API `/api/user/notifications/settings`).

## Purge
`JobRunPurgeJob` (quotidien, [`12-doctor.md`](12-doctor.md)) supprime les notifications clôturées depuis plus de 90 jours (et leurs remises). Une notification dont la condition dure n'est jamais purgée.
