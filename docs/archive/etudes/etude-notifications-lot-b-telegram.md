---
statut: archivé
remplacé_par: claude
archivé_le: 2026-12-02
raison: décisions reprises dans architecture/16-notifications.md et decisions/notifications.md
modifié_le: 2026-12-02
empreinte: 7716dff778
---
# Étude — Notifications lot B (Telegram)

> ⚠ **ARCHIVÉ le 2026-12-02** — décisions reprises dans architecture/16-notifications.md et decisions/notifications.md. Remplacé par `claude`. Ne jamais lire comme référence de l'état courant.

Daté : 2026-12-02. Étude seulement, rien de codé. Décisions : [`../decisions/notifications.md`](../../decisions/notifications.md) ; socle : [`../architecture/16-notifications.md`](../../architecture/16-notifications.md) ; Docteur : [`../architecture/12-doctor.md`](../../architecture/12-doctor.md).

## 1. Constats (code lib `telegram-bots-mvc` 1.9.1 + lot A)
- Lib : `telegram.enabled=false` par défaut ; **enabled sans token ⇒ le démarrage plante** (`TelegramStartupValidator`). Beans `TelegramSender` / `SimpleTelegramSender` / polling créés seulement si `telegram.enabled=true`.
- Whitelist `security.allowed-user-ids` vide ⇒ tout le monde passe (nécessaire : un user non lié doit pouvoir envoyer `/start <token>`). L'accès réel se contrôle par le token de liaison.
- **Le sender avale les exceptions** : `sendMessage` log l'erreur et renvoie `null` (`sendSingleMessage`). Cause (403 bot bloqué, 401, réseau) perdue ⇒ impossible de tracer un échec précis dans `notification_delivery.error` ni de distinguer terminal / temporaire.
- Retry de la lib = bloquant (`Thread.sleep`), par appel, sans trace ⇒ à laisser **désactivé** ; les retries sont portés par `Delivery`.
- Enregistrement du polling : un échec n'est que loggé. Aucune API de santé (bot enregistré ? polling vivant ?).
- Lot A : `NotificationService.publish` crée la notification + remise ON_APP `SENT`. `notification_delivery` a déjà `channel=TELEGRAM`, `status` PENDING/SENT/FAILED/SKIPPED, `attempts`, `error`. Il manque `next_attempt_at` et une contrainte d'unicité `(notification_id, channel)`.
- Préférences user : `UserTradingSettings.alertsDisabled` (types coupés pour On App). Rien par canal.

## 2. Configuration et secret
- Dans `application-prod.properties` (gitignoré) : `telegram.enabled=true`, `telegram.bots[0].id=tradeio`, `telegram.bots[0].token=…`, `telegram.bots[0].retry.enabled=false`. **Propriété absente ⇒ lib inactive ⇒ aucun bean `SimpleTelegramSender`** ⇒ `TelegramChannel` désactivé proprement (ObjectProvider vide), UI « Telegram indisponible ».
- Non secret, côté TradeIO : `tradeio.telegram.bot-username` (deep link), `tradeio.telegram.app-url` (lien de détail).
- **Un seul poller par token** (sinon 409) : token en prod uniquement ; dev local = autre bot ou rien. Profil `recette` : pas de token.
- Dépendance `fr.ses10doigts:telegram-bots-mvc:1.9.1` = projet perso hors Central : `mvn install` de la lib dans le repo local de la machine (et du VPS/gateway si le build y passe) — à vérifier au démarrage du code.
- Le VPS doit sortir en HTTPS vers `api.telegram.org` (long polling sortant) : à vérifier avant de coder (via gateway).

## 3. Liaison user
- `telegram_link_token` : `user_id`, `token_hash` (SHA-256), `expires_at` (15 min), `used_at`. Token = 32 octets aléatoires base64url (≤ 64 car. imposé par Telegram), jamais stocké en clair, un seul actif par user (régénérer invalide l'ancien).
- `telegram_link` : `user_id` unique, `chat_id` unique, `linked_at`. Un chat = un compte.
- Flux : Réglages > Notifications > « Lier Telegram » → `POST /api/user/telegram/link-token` → `{url: https://t.me/<bot>?start=<token>, expiresAt}` → le user ouvre le lien → `/start <token>` reçu par `@Command("/start")` → vérifie : chat **privé** (`chatId == userId`), token existant, non expiré, non utilisé → pose `used_at`, crée `telegram_link`, répond « Compte lié ». Token invalide / expiré / déjà utilisé ⇒ réponse générique unique (pas d'oracle). `/start` sans argument : aide.
- Déliaison : `DELETE /api/user/telegram` (supprime le lien, message d'adieu best-effort) ; commande `/stop` côté bot (même effet). Compte archivé / supprimé ⇒ lien supprimé (FK cascade).
- Statut : `GET /api/user/telegram` → `{available, linked, linkedAt, types}`.

## 4. Remise (Delivery) : retries, anti-doublon
- À la création d'une notification, `NotificationService.publish` crée une remise TELEGRAM `PENDING` si : canal disponible, user lié, type activé pour Telegram (§5), gravité éligible. Sinon rien (pas de ligne SKIPPED bruyante).
- `TelegramDeliveryJob` (30 s, `tradeio.notifications.telegram.interval-ms`) : prend les `PENDING` dues (`next_attempt_at ≤ now`), au plus N par passage (≈ 20, pacing ~1 msg/s, limite Telegram 30/s global / 1/s par chat).
  - Notification déjà **clôturée** ou plus vieille que 1 h ⇒ `SKIPPED` (« périmée »).
  - Succès ⇒ `SENT`, `sent_at`. Échec temporaire ⇒ `attempts+1`, `next_attempt_at` en backoff (1, 5, 15 min), `FAILED` après 4 essais. Échec terminal (403 bot bloqué ⇒ **lien supprimé** + FAILED ; 400 chat introuvable) ⇒ `FAILED` direct. `error` = cause courte, jamais le token.
- Anti-doublon : (a) contrainte unique `(notification_id, channel)` ; (b) la dédup du lot A (une notification par condition) ; (c) un seul job, exécution non concurrente. Garantie = **au moins une fois** : un crash entre l'envoi et le `SENT` peut re-notifier une fois ; accepté (message idempotent, contenu minimal).
- Escalade (gravité en hausse) = nouvelle notification = nouveau message : voulu.
- **Prérequis lib** : exposer la cause d'échec. Option recommandée : ajouter à `TelegramSender` des variantes qui lèvent (`sendMessageOrThrow`) ou renvoient un résultat typé (1.9.2, ton projet). Sans cela : `null` ⇒ échec « inconnu » temporaire, jamais terminal (un user ayant bloqué le bot réessayerait 4 fois).

## 5. Flux et préférences
- **Admin d'abord** : alarmes Docteur **SYSTEM CRIT** (`NotificationType.DOCTOR_ALARM`, `ERROR`) poussées aux admins liés. WARN reste On App seul. Pas de réglage par type pour ce flux (toujours actif si lié).
- **User ensuite** : types `BUY_BLOCKED, DATA_UNAVAILABLE, NOT_TRADABLE, CREDENTIAL_PROBLEM, PLAN_PROBLEM, TRANSIT_STOCK`. Colonne `user_trading_settings.telegram_types` (types **activés**, opt-in par type ; défaut à la liaison : `CREDENTIAL_PROBLEM, PLAN_PROBLEM`). Distinct de `alertsDisabled` (qui coupe aussi On App) : un type coupé en On App ne notifie pas non plus Telegram.
- Réglages utilisateur > Notifications : carte Telegram (état, Lier / Délier, lien + compte à rebours) et une case Telegram par type (à côté de la case On App).
- Contenu minimal, **construit** (jamais le `message` de la notification, qui peut citer des montants) : `⚠ TradeIO — <libellé du type> (<actif>)` + `<app-url>/app#notifications` ; admin : `🔴 TradeIO — alarme SYSTEM CRIT : <checkId>` + `<app-url>/admin#doctor`. Pas de montant, solde, clé, id de lien.

## 6. Alarme Docteur « bot en panne »
Nouveau contrôle `TELEGRAM_BOT` (SYSTEM, famille INFRA, impact QUALITY), ajouté à `DoctorCategoriesTest` :
- Token absent ⇒ aucun résultat (canal désactivé, pas d'alarme).
- Sonde `getMe` (client de la lib, au plus toutes les 10 min) : 401 / 404 ⇒ **CRIT « token rejeté »** ; réseau KO ⇒ UNKNOWN (accès Internet déjà couvert par `INTERNET_ACCESS`).
- Polling KO : bot non enregistré au démarrage (aujourd'hui seulement loggé) ⇒ CRIT ; nécessite un indicateur de santé côté lib (`isRegistered(botId)`, 1.9.2).
- Échecs d'envoi : ≥ 3 remises FAILED consécutives sur 1 h ⇒ WARN.
- L'alarme ne peut pas se pousser par le bot en panne : On App (+ Mail au lot C).

## 7. Découpage, Flyway, tests
- Ordre : (1) lib 1.9.2 (si accord) ; (2) V14 + modèle + liaison + `/start` ; (3) canal + job + flux admin ; (4) flux user + préférences + GUI ; (5) contrôle Docteur ; (6) docs.
- **V14__telegram.sql** (idempotent) : `telegram_link`, `telegram_link_token`, `notification_delivery.next_attempt_at` + unique `(notification_id, channel)`, `user_trading_settings.telegram_types`. Appli JetBrains arrêtée via MCP avant l'écriture, relancée après. Recette : oui (modif DB).
- Tests : liaison (valide / expiré / réutilisé / chat de groupe / token d'un autre), déliaison, éligibilité par type et gravité, retries / terminal / périmée, pas de doublon, contenu sans montant, canal désactivé sans token, contrôle Docteur ; `SimpleTelegramSender` mocké, aucun réseau.
- Docs à mettre à jour : `architecture/16-notifications.md`, `architecture/12-doctor.md` (contrôle), `api/rest-endpoints.md`, `operations/configuration.md`, `known-gaps/notifications.md` (retrait du lot B, garder la matrice et « alarme canal » côté SMTP), `decisions/notifications.md`.

## 8. Points à trancher
1. **Lib** : OK pour modifier `TelegramBots` (1.9.2 : erreurs typées à l'envoi + santé du polling) ? Sinon échecs sans cause et « polling KO » non détectable.
2. Défaut Telegram user à la liaison : `CREDENTIAL_PROBLEM` + `PLAN_PROBLEM` seulement, OK ?
3. `ASSET_TO_VALIDATE` (STRATEGY CRIT) pushé aux admins liés, ou strictement SYSTEM CRIT comme demandé ?
4. Liaison d'un admin : même carte que les users (un seul chat pour ses deux flux), OK ?
