---
statut: archivé
sujet: notifications-lot-d
archivé_le: 2026-12-03
raison: Décision reprise dans architecture\/16-notifications.md, 12-doctor.md et decisions\/
cree_le: 2026-12-03
modifié_le: 2026-12-03
empreinte: 1dceda5bec
---
# Étude — Notifications lot D : récap quotidien, heures calmes, seuil de persistance

> ⚠ **ARCHIVÉ le 2026-12-03** — Décision reprise dans architecture\/16-notifications.md, 12-doctor.md et decisions\/. Ne jamais lire comme référence de l'état courant.

Étude courte, avant code. Décisions de départ : [`../decisions/notifications.md`](../../decisions/notifications.md). Reste à faire : [`../known-gaps/notifications.md`](../../known-gaps/notifications.md).

## 1. Récap quotidien
**Modèle.** Le récap est une `Notification` (flux USER, type `DAILY_RECAP`, gravité INFO, `dedupKey` = `DAILY_RECAP:<date locale>`). On App, remises Mail/Telegram, clôture et purge sont réutilisés ; l'unicité `(destinataire, dedupKey)` interdit le doublon. Aucune table de récap.
**Contenu** (calculé à l'envoi, lecture seule en base) sur la fenêtre `[dernier récap, maintenant)` :
- ordres réels exécutés (`RainbowLiveOrderStep` terminés dans la fenêtre : par actif et sens, nombre) ;
- notifications USER ouvertes dans la fenêtre (par type), plans en échec / partiels (déjà dans PLAN_PROBLEM).
Rien dans la fenêtre ⇒ aucune notification créée (le jalon avance quand même). Le récap n'entre pas dans son propre décompte.
**Heure et fuseau.** `user_trading_settings.recap_minute` (minutes depuis minuit, heure de Paris ; `null` = défaut). Fuseau **Europe/Paris fixe** (`ZoneId`, DST géré par `ZonedDateTime`), pas de fuseau par user. Jalon `last_recap_at` (UTC). Dû si : heure locale ≥ heure choisie du jour ET date locale du jalon < aujourd'hui. Robuste à un arrêt serveur : rattrapage au passage suivant, fenêtre = depuis le jalon.
**Job.** `DailyRecapJob`, cron `tradeio.notifications.recap-cron` (défaut `0 */15 * * * *`, zone Europe/Paris) → passe sur les users actifs dus, enveloppée par `JobRunRecorder` (nom `DailyRecapJob`). Ajouté à `JobScheduleCheck.SPECS` et à `expected-jobs` (défaut) ; `scheduled-jobs.md` mis à jour. Cadence 15 min = tolérance du récap (heure arrondie au quart d'heure).
**Éligibilité canaux.** `DAILY_RECAP` devient un type choisissable par canal (Mail / Telegram, `mail_types` / `telegram_types`), indépendant du seuil « gravité ≥ WARNING » (lève cette règle pour ce type) et de `alertsDisabled`. Défauts (`null` = jamais réglé) : Mail et Telegram incluent `DAILY_RECAP`. Les users ayant déjà un jeu explicite ne le reçoivent pas (opt-in).
**Contenu sur Mail/Telegram.** Règle actuelle : jamais de montant ni de `message`. Récap : nombre d'ordres, actifs, types de notifications — **sans montants** ; détail complet On App.
**UI.** Réglages utilisateur > Notifications : heure (sélecteur 15 min), case « Récap quotidien » par canal.

## 2. Heures calmes
**Modèle.** `user_trading_settings.quiet_start_min`, `quiet_end_min` (heure de Paris, plage pouvant franchir minuit ; `null` = aucune). Défaut : aucune.
**Différé.** À `enqueue` (Mail, Telegram) : si l'instant est dans la plage, la remise reste `PENDING` avec `next_attempt_at` = fin de plage. On App inchangé. Le `findDue` existant fait le reste.
**Péremption.** `STALE_AFTER` (1 h après création) tuerait toute remise différée. Ajout de `notification_delivery.defer_until` : la péremption se mesure depuis `max(createdAt, defer_until)`. Notification clôturée pendant la plage ⇒ `SKIPPED` (condition disparue : bien). Au réveil, les remises dues partent par lots de 20 / 30 s (pas de digest en lot D).
**Jamais différé.** Alarme SYSTEM CRIT (flux ADMIN `DOCTOR_ALARM`, ERROR). `ASSET_TO_VALIDATE` : différé (non urgent) — à confirmer. Flux USER ERROR (clé rejetée, plan en échec) : différé — à confirmer.
**Récap** tombant dans la plage : différé comme le reste.

## 3. Seuil de persistance STRATEGY
**Règle.** Alarme STRATEGY WARN sur lien actif ⇒ émise en **INFO** tant que le défaut n'a pas duré `tradeio.doctor.strategy-warn-after-days` (défaut proposé : **3 jours**), puis WARN. CRIT jamais retardé ; `NEW_ASSET_PROPOSAL` exclu.
**Où.** `AlarmService.upsert` : gravité effective = INFO si l'émetteur marque le résultat `persistenceGated` et que `now - firstSeen < N j`. Un indicateur explicite sur `CheckResult` (posé par l'émetteur, comme `category`), pas une liste de ids dans `AlarmService`. Le message porte « WARN à J+N ». INFO → WARN rouvre déjà une alarme acquittée (règle existante) ; `firstSeen` survit au flapping < 24 h (fenêtre de réouverture).
**Écueil.** `LINK_SUSPENDED` est clé par lien (stable) ⇒ `firstSeen` convient. `PLAN_STRATEGY` est clé par plan (`plan#id`) ⇒ chaque jour une nouvelle alarme, la durée repartirait à 0 : le « fonds insuffisants » ne passerait jamais WARN. Option : pour `PLAN_STRATEGY`, mesurer la série de jours consécutifs d'un même défaut par (user, actif) sur les plans (fenêtre à élargir de 3 j à N+1 j). **Proposition : lot D traite LINK_SUSPENDED et le cas « fonds » via cette série**; sinon LINK_SUSPENDED seul.
**Notification user.** Nouveau `NotificationType.USER LINK_SUSPENDED` (+ éligibilité Telegram/Mail : aujourd'hui `AlertType.valueOf` l'écarte). Dérivée de l'alarme WARN ouverte (acquittement admin sans effet) : colonne `doctor_alarm.owner_user_id` (nullable, posée par l'émetteur), intégrée à la liste d'événements de `UserNotificationService.sync` — `syncUserFlow` clôt tout ce qui n'est pas dans la liste, donc pas de publication hors synchro. Passage INFO → WARN = apparition de l'événement = notification. Retour OK = clôture.
**Doc.** `docteur-admin-ux.md` : retirer « passe directement en WARN » ; `12-doctor.md` (ligne `LINK_SUSPENDED`, INFO/WARN) ; `16-notifications.md`.

## 4. Migration
`V17__notifications_lot_d.sql` (idempotente) : `user_trading_settings` (`recap_minute`, `quiet_start_min`, `quiet_end_min`, `last_recap_at`), `notification_delivery.defer_until`, `doctor_alarm.owner_user_id`, nouvelles valeurs d'enum `DAILY_RECAP`, `LINK_SUSPENDED`. Appli JetBrains arrêtée avant écriture, relancée après.

## 5. Tests
Récap : dû / pas dû (heure, jalon, DST, rattrapage), fenêtre vide, contenu sans montant, éligibilité par canal. Heures calmes : plage franchissant minuit, différé, péremption, CRIT admin non différé. Persistance : INFO → WARN à N jours, flapping, acquittement, notification user à la transition, `DoctorCategoriesTest`.

## Questions
1. CRIT SYSTEM jamais différé : confirmé ? `ASSET_TO_VALIDATE` et USER ERROR différés ?
2. Récap Mail/Telegram sans montants (comptes + actifs) ?
3. Défauts : récap **20:00 Paris**, inclus par défaut Mail + Telegram ; heures calmes **désactivées** ; N = **3 jours** ?
4. Persistance : LINK_SUSPENDED + « fonds » (série sur plans), ou LINK_SUSPENDED seul ?
5. Fuseau Europe/Paris fixe, pas par user ?
