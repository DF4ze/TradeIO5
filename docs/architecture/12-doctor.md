---
statut: courant
modifié_le: 2026-12-04
empreinte: d524d86168
---
# Docteur — diagnostic et alarmes (Admin)

Observateur : il lit l'état du système, déduit des verdicts et tient des alarmes. Il **n'agit jamais** (aucune correction, aucun relancement de job). Étude : [`etudes/etude-diagnostic-docteur-admin.md`](../etudes/etude-diagnostic-docteur-admin.md) ; reste à faire : [`known-gaps/doctor-diagnostic.md`](../known-gaps/doctor-diagnostic.md).

## Catégories : SYSTEM / STRATEGY
Toute alarme porte une `AlarmCategory`, posée par l'**émetteur** (jamais déduite du texte) : un contrôle = une catégorie (`DoctorCheck.category()`, sans défaut : un nouveau contrôle ne compile pas sans choisir ; table de référence figée dans `DoctorCategoriesTest`).
- **SYSTEM** : l'appli ne fait pas ce qu'elle doit (infra, code, provider, état moteur, issue d'ordre inconnue). Se corrige par une intervention technique. Onglet **Diagnostic**.
- **STRATEGY** : l'appli fait ce qu'elle doit, mais le résultat diffère du voulu (solde, plafond, plan partiel, lien suspendu, actif à valider). Se corrige par une décision, un réglage ou du capital. Onglet **Stratégie**.
- Dans le doute : SYSTEM. Position de Clem : [`decisions/docteur-admin-ux.md`](../decisions/docteur-admin-ux.md).
- **Sévérité `INFO`** (`DoctorStatus.INFO`, rang 0) : alarme créée et visible, **jamais comptée** (pastilles, `menuCount`, `worst`). Posée pour un défaut de stratégie qui n'empêche rien de réel : lien en simulation ou désactivé, plan dont le reste non exécuté est en simulation.
- Un plan peut produire deux alarmes (une par catégorie) sous deux clés : `PLAN_PROBLEMS:plan#46` (SYSTEM) et `PLAN_STRATEGY:plan#46` (STRATEGY).
- `ExecutionBlockReason.category()` classe chaque motif de blocage (SYSTEM : mode, clé maître, kill switch, port, identifiants, pas de lien ; STRATEGY : plafonds, simulation / actif à valider, lien suspendu ou désactivé, plan expiré, non tradable, base manquante) ; `categoryOf(texte)` : STRATEGY seulement si le texte ne cite que des motifs STRATEGY, sinon SYSTEM.

## Journal des jobs (`job_run`)
`JobRunRecorder` enveloppe chaque job planifié (Rainbow 23:55, plan, exécution, backup historique, média ×2, ETF flow, snapshot, archivage, récap quotidien) et les déclenchements manuels (`RainbowLiveAdminController.run`, `AdminPlanTriggerService.plan`). Une ligne par exécution : `jobName`, `triggeredBy` (CRON/MANUAL), `status` (OK/PARTIAL/FAILED), `startedAt`, `durationMs`, `errors`, `summary`, `errorMessage`. Best-effort : un échec d'écriture est loggé en WARN et n'affecte jamais le job ; l'exception du job est toujours relancée. `DecisionOrchestratorJob` n'est pas journalisé (hors périmètre).

## Contrôles (`DoctorCheck`)
Un contrôle est une sonde pure qui renvoie un `CheckResult` (sujet, statut OK/UNKNOWN/WARN/CRIT, message) par sujet. Famille (PLANNING/DATA/EXECUTION/INFRA/LOGS) et impact (EXECUTION/QUALITY/INFO) portés par le contrôle.

| Id | Vérifie (catégorie SYSTEM sauf mention) |
|---|---|
| `JOB_SCHEDULE` | Pour chaque job attendu : cron présent et valide, dernier `job_run` présent, pas en retard (> 10 min après le dernier tir théorique + 60 s), pas PARTIAL (WARN) / FAILED (CRIT). Aucun run enregistré ⇒ UNKNOWN. Tir tombé avant la fin du démarrage de l'application, job de période ≤ 60 min ⇒ UNKNOWN jusqu'au tir suivant (un job quotidien manqué reste CRIT) |
| `EXECUTION_STATE` | Mode, clé maître, kill switch (levé = état normal en LIVE ; WARN « levé > N h » seulement si `tradeio.doctor.kill-switch-lifted-warn-hours` > 0, défaut 0 = désactivé) |
| `PLAN_PROBLEMS` | SYSTEM. Plans des 3 derniers jours : `FAILED` (CRIT, sauf motif de nature STRATEGY), `EXECUTING` bloqué > 35 min (CRIT), step `REJECTED` (WARN), step `UNKNOWN` = WARN pendant la réconciliation auto (≤ 35 min), CRIT au-delà ([`14-execution-reelle.md`](14-execution-reelle.md)). Évaluateur commun : `AbstractPlanCheck` |
| `PLAN_STRATEGY` | STRATEGY. Mêmes plans : `PARTIAL`, `EXPIRED`, ordre limité au plafond (`*_CLAMPED`), `FAILED` dont le motif est de nature STRATEGY. **INFO** si tout ce qui n'a pas été exécuté (ou l'actif plafonné) est en simulation (`RainbowLiveOrderPlanAsset.simulated`), WARN sinon, ce WARN restant INFO jusqu'au seuil de persistance (série de jours consécutifs en défaut du même user, § Alarmes) |
| `TRANSIT_STOCK` | Stocks de transit non résolus depuis > 12 h |
| `KEY_REJECTED` | Clés à paire générée (Revolut X) refusées par l'exchange : sonde réelle de chaque credential active (`ProviderKeyPairSupport.verify`) au plus toutes les 60 min (`KEY_PROBE_INTERVAL_MINUTES`) ; refus (401/403) ⇒ CRIT, exchange injoignable ⇒ verdict précédent conservé ; credential désactivée ou supprimée ⇒ alarme résolue |
| `MAIL_SMTP` | SYSTEM, famille INFRA, impact INFO. Relais SMTP configuré : connexion + authentification (`JavaMailSenderImpl.testConnection`, verdict mis en cache 10 min) ; identifiants refusés (mot de passe d'application révoqué ou erroné) ⇒ CRIT ; relais injoignable ⇒ inconnu (coupure réseau = `INTERNET_ACCESS`). Aucun relais configuré ⇒ aucun résultat. Détail : [`16-notifications.md`](16-notifications.md) |
| `MAIL_REDIRECT` | SYSTEM, famille INFRA, impact INFO. Relais et `tradeio.mail.redirect-to` configurés : redirection active ⇒ WARN (plus personne ne reçoit ses e-mails), décochée ⇒ OK. Sinon aucun résultat |
| `TELEGRAM_BOT` | SYSTEM, famille INFRA, impact INFO. Pour chaque bot Telegram configuré (system, user) : long polling arrêté (`TelegramBotStatus.isPollingDown`) ⇒ CRIT ; token rejeté (`getMe` 401) ⇒ CRIT ; Telegram injoignable ⇒ inconnu (coupure réseau = `INTERNET_ACCESS`). Aucun bot configuré ⇒ aucun résultat. Détail : [`16-notifications.md`](16-notifications.md) |
| `LINK_SUSPENDED` | STRATEGY, famille DATA, impact EXÉCUTION : une alarme par lien suspendu, **WARN (après le seuil de persistance, INFO avant) si le lien est actif, INFO s'il est en simulation ou désactivé** (`LinkStateService` : actif en liste noire, provider déconnecté ou clé supprimée, route d'achat retirée du catalogue). Sujet `lien#<id> <ACTIF> (user <id>)` : pas de doublon, acquittable, clôturée à la passe où la cause disparaît. Catalogue en base, aucun réseau. Alarme rattachée au user (`owner_user_id`) : le passage WARN notifie le user ([`16-notifications.md`](16-notifications.md)) |
| `DATABASE` | Requête de test, lenteur > 1 s |
| `DISK` | Espace libre < 15 % (WARN) / < 5 % (CRIT) |
| `INTERNET_ACCESS` | Deux sujets. `internet-ip` : TCP/443 vers `1.1.1.1` / `9.9.9.9` sans DNS, les deux en échec ⇒ CRIT. `dns` : résolution des hôtes d'exchanges (`api.kraken.com`, `www.okx.com`, `api.binance.com`) ; aucun résolu avec l'accès IP OK ⇒ CRIT « DNS en panne », une partie ⇒ WARN ; accès IP coupé ⇒ UNKNOWN (pas de double alarme). `dns` n'est en défaut qu'après 2 passes consécutives en échec (`DNS_CONFIRM_PASSES`), UNKNOWN à la première. Aucune requête vers un exchange, délai max 3 s par sonde (`DoctorDefaults.INTERNET_PROBE_*`) |
| `LOG_ERRORS` | ERROR ≥ 1 ou WARN ≥ 50 sur 24 h (`DoctorLogBuffer`, appender logback en mémoire, borné, vidé au redémarrage) |

Un contrôle qui lève une exception produit un WARN sujet `_contrôle`. Seuils : constantes de `DoctorDefaults`. Jobs attendus : propriété `tradeio.doctor.expected-jobs` (défaut `RainbowLivePass2355Job,ExecutionPlanJob,ExecutionJob,DailyRecapJob`) ; le cron est lu dans l'environnement (valeur `-` = désactivé ⇒ CRIT pour un job attendu).

## Alarmes (`doctor_alarm`)
`AlarmService.reconcile` après chaque passe. Clé = `checkId:subject`. États ACTIVE / ACKED / RESOLVED.
- WARN/CRIT ⇒ crée ou met à jour (`lastSeen`, `occurrences`).
- OK, ou sujet disparu d'un contrôle évalué ⇒ RESOLVED. UNKNOWN ne crée ni ne résout.
- Défaut revenu < 24 h après sa résolution (`ALARM_REOPEN_WINDOW_HOURS`, ex. tampon de logs vidé au redémarrage) ⇒ **même alarme rouverte** (`occurrences` cumulées), pas de nouvelle ligne ; au-delà ⇒ nouvelle alarme.
- Alarme levée **hors passe** : `NEW_ASSET_PROPOSAL:<actif>` (« Actif à valider », **STRATEGY, CRIT**, DATA / QUALITY), ouverte par `AlarmService.raise` quand une proposition de nouvel actif est enregistrée, close par Valider / Refuser, lien `/admin#assets` ; aucun contrôle ne la réconcilie ([`15m-pipeline-nouvel-actif.md`](15m-pipeline-nouvel-actif.md)).
- Acquitter / reporter (1–720 h) masque sans résoudre ; réouverture si la gravité monte ou à l'échéance du report.
- Les alarmes résolues, les `job_run` et les notifications clôturées sont purgés après 90 jours (`JobRunPurgeJob`).
- **Notification des admins** : `AlarmService` appelle `AdminAlarmNotifier` (ouverture, réouverture, mise à jour, résolution) ; alarmes SYSTEM WARN / CRIT seulement ([`16-notifications.md`](16-notifications.md)).
- **Seuil de persistance** (STRATEGY sur lien actif) : un verdict WARN marqué `persistenceGated` par l'émetteur (`CheckResult.gated` : `LINK_SUSPENDED` et `PLAN_STRATEGY` WARN) est enregistré en **INFO** par `AlarmService` tant que le défaut n'a pas duré `tradeio.doctor.strategy-warn-after-days` (3 j), puis WARN. Début du défaut : celui que fournit l'émetteur (`persistingSince`), sinon la première vue de l'alarme (`firstSeen`, conservé par la réouverture < 24 h). `PLAN_STRATEGY` étant clé par plan, il fournit le début de la série de jours consécutifs du même user en défaut WARN (lecture élargie à N + 1 jours, alarmes limitées à la fenêtre habituelle). CRIT et verdicts non marqués : jamais retardés ; `NEW_ASSET_PROPOSAL` exclu. Le message INFO porte « suivi INFO : WARN si le défaut persiste N j ». INFO → WARN rouvre l'alarme acquittée (règle d'escalade).
- Escalade : rang INFO < WARN < CRIT. INFO → WARN rouvre une alarme acquittée ; WARN → INFO la laisse acquittée (sévérité mise à jour).

## Exécution
`DoctorJob` (premier passage 60 s après le démarrage, puis toutes les 5 min) appelle `DoctorService.runAll` (synchronisé). Propriétés : `tradeio.doctor.interval-ms`, `tradeio.doctor.kill-switch-lifted-warn-hours`, `tradeio.doctor.initial-delay-ms`, `tradeio.doctor.purge-cron`, `tradeio.doctor.expected-jobs`, `tradeio.doctor.strategy-warn-after-days`, `tradeio.doctor.internet-probe-hosts` (hôtes sondés par `INTERNET_ACCESS`, liste séparée par des virgules). Les profils sans crons (dev) doivent surcharger `expected-jobs`. **Profil `recette`** : `DoctorService` ignore, sans verdict ni alarme, `JOB_SCHEDULE` (crons coupés), `EXECUTION_STATE:master-key` (clé maître absente) et `LOG_ERRORS` (ERROR attendues : clé maître, 401 des smoke tests ; la recette surveille son journal elle-même) — `DoctorDefaults.RECETTE_IGNORED`. Les autres contrôles restent actifs.

## API et interface
Endpoints `/api/admin/doctor/*` : [`api/rest-endpoints.md`](../api/rest-endpoints.md). Ack et report journalisés (`AdminAction.DOCTOR`, cible `alarm:<id>`).
Onglet « Diagnostic » de `/admin` (`fragments/admin/doctor.html`, `js/admin/doctor.js`) : alarmes **SYSTEM** uniquement (`/alarms?category=SYSTEM`), statut global (`worst` = SYSTEM), contrôles SYSTEM par famille, bouton « Relancer », journal des jobs paginé. Pastille de l'onglet = alarmes SYSTEM ouvertes (CRIT rouge, sinon WARN), rafraîchie toutes les 60 s.
Onglet « Stratégie » (`fragments/admin/strategy.html`, `js/admin/strategy.js`) : alarmes **STRATEGY** (`/alarms?category=STRATEGY`, INFO comprises), compteurs CRIT / WARN / INFO, contrôles STRATEGY. Pastille = STRATEGY CRIT + WARN (INFO exclue), mise à jour par le polling de `doctor.js`. Rendu partagé des deux onglets : `js/admin/alarms.js` (`window.AdminAlarms`), styles `fragments/admin/alarmStyles.html`.
Un compteur (CRIT ⇒ rouge, sinon orange, masqué à 0) = alarmes SYSTEM **et** STRATEGY en WARN / CRIT (INFO jamais comptée), augmenté des propositions de nouvel actif à valider, apparaît sur l'entrée « Administration » du menu `/app` pour les admins : `app/fragments.html` (`#tio-admin-count`), `static/assets/app/js/admin-alarms.js` (poll `/api/admin/doctor` toutes les 60 s, lit `menuCount` ; mise à jour immédiate sur l'évènement `tio:alarms-changed` émis par `doctor.js` après acquittement / report), style `.tab-count` dans `tradeio.css`. `menuCount` = (CRIT + WARN SYSTEM + CRIT + WARN STRATEGY) ouvertes non acquittées − alarmes `NEW_ASSET_PROPOSAL` ouvertes + propositions `PROPOSE` (`pendingAssets`) : une proposition = 1 point, conservée après acquittement de son alarme ; les pastilles des onglets « Diagnostic » et « Stratégie » restent le compte de leurs alarmes.
