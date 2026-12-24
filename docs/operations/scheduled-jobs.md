---
statut: courant
vérifié_le: 2026-12-14
modifié_le: 2026-12-16
empreinte: 045c00cf99
---
# Jobs planifiés

Vérifié le : 2026-12-14 (`service/scheduler/**`).

**Point le plus important de cette page : la moitié des jobs sont désactivés par défaut.** Ne jamais supposer qu'un comportement "devrait" se produire automatiquement sans vérifier la propriété de cron correspondante.

| Job | Propriété | Défaut | Actif par défaut ? | Déclenchement manuel |
|---|---|---|---|---|
| `HistoricalDataBackupJob` | `tradeio.backup.historical-cron` | `0 0 4 * * SUN` | **Oui** | — |
| `MediaWatchIngestionJob` | `tradeio.media-watch.poll-cron` | `0 30 9,15,21,3 * * *` | **Oui** | `POST /api/admin/media-watch/ingest` |
| `MediaWatchExtractionJob` | `tradeio.media-watch.extraction-cron` | `0 45 9,15,21,3 * * *` | **Oui** | `POST /api/admin/media-watch/extract` |
| `MacroHistorizationJob` | `tradeio.macro.historization-cron` | `0 30 */6 * * *` | **Oui** | — (relevé macro du jour, idempotent) |
| `MarketReportJob` | `tradeio.macro.report-cron` | `0 15 22 * * *` | **Oui** (LLM) | `POST /api/admin/macro/report` |
| `EtfFlowHistorizationJob` | `tradeio.etf-flow.historization-cron` | `0 0 7 * * *` | **Oui** | — (pas d'endpoint dédié ; `POST /api/admin/etf-flow/backfill` couvre le backfill historique, pas ce rafraîchissement quotidien) |
| `DailyRecapJob` | `tradeio.notifications.recap-cron` | `0 */15 * * * *` (zone `Europe/Paris`) | **Oui** (traite les users dont l'heure de récap est passée ; tracé `job_run`, attendu par le Docteur) | — |
| `DoctorJob` | `tradeio.doctor.interval-ms` | 5 min (1ʳᵉ passe à 1 min) | **Oui** | — |
| `UserNotificationJob` | `tradeio.notifications.interval-ms` | 5 min (1ʳᵉ passe à 90 s) | **Oui** | — |
| `MailDeliveryJob` | `tradeio.notifications.mail.interval-ms` | 30 s | **Oui** (sans effet sans relais SMTP) | — |
| `TelegramDeliveryJob` | `tradeio.notifications.telegram.interval-ms` | 30 s | **Oui** (sans effet sans bot) | — |
| `ProviderPendingKeyPurgeJob` | `tradeio.keypair.purge-interval-ms` | 1 h | **Oui** | — |
| `JobRunPurgeJob` | `tradeio.doctor.purge-cron` | `0 30 3 * * *` | **Oui** | — |
| `DecisionScenarioSnapshotJob` | `tradeio.decision.snapshot-cron` | `-` (`CRON_DISABLED`) | **Non** | `POST /api/admin/decision/snapshot` |
| `UserArchivalJob` | `tradeio.decision.archival-cron` | `-` (`CRON_DISABLED`) | **Non** | `POST /api/admin/decision/archive` |
| `DecisionOrchestratorJob` | `tradeio.decision.orchestrator-cron` | `-` (`CRON_DISABLED`) | **Non** | `POST /api/admin/decision/orchestrate` |
| `RainbowLivePass2355Job` | `tradeio.rainbow-live.pass-2355-cron` | `-` (`CRON_DISABLED`) | **Non** (cible `0 55 23 * * *`, **UTC**, bougie D1 ouverte du jour ; le run suivant rafraîchit J-1 ; puis évalue l'alerte [cash bas](../architecture/16-notifications.md#cash-bas)) | `POST /api/admin/rainbow-live/run[?day=YYYY-MM-DD]` |
| `ExecutionJob` | `tradeio.execution.run-cron` | `-` (`CRON_DISABLED`) | **Non** (UTC ; exécute les plans du run 23:55 ; sans effet hors mode `LIVE` déverrouillé, kill switch respecté ; cf. [`architecture/14-execution-reelle.md`](../architecture/14-execution-reelle.md)) | `POST /api/admin/execution/run?planId=` |
| `SwitchRemainderService` | `tradeio.execution.exit-retry-delay` (période) | `PT10M` | Oui (relance les sorties au switch incomplètes, alerte les admins ; aucun ordre hors `LIVE` ou kill switch engagé) | `POST /api/admin/execution/remainder?planId=` |
| `ExecutionPlanJob` | `tradeio.execution.plan-cron` | `-` (`CRON_DISABLED`) | **Non** (cible `0 58 23 * * *`, **UTC**, juste après le run 23:55 ; plan dry-run, rien n'est envoyé) | `POST /api/admin/execution/plan` |

**Ordre de résolution de la config** (le dernier écrase le précédent) : `application.properties` (dans le jar) → `application-prod.properties` (dans le jar, profil `prod` via `--spring.profiles.active=prod`) → `application-prod.properties` **externe** du VPS (`/home/oklm/TradeIO/`, répertoire de travail du service `tradeio`, prioritaire sur le classpath) → variables d'environnement de `/etc/tradeio/tradeio.env` (ne contient que `TRADEIO_MASTER_KEY`). `/var/param/*.properties` ne concerne pas TradeIO.

**Valeurs effectives en prod** (vérifiées le 2026-11-06, VPS) :

| Propriété | `application.properties` | `application-prod` local (repo) | `application-prod` VPS (effectif) |
|---|---|---|---|
| `tradeio.execution.mode` | `DRY_RUN` | `LIVE` | **`LIVE`** |
| `tradeio.execution.live-unlocked` | `false` | `true` | **`true`** |
| `tradeio.decision.orchestrator-cron` | `-` | `-` | **`-`** (fichier VPS aligné le 2026-11-16 ; actif au prochain redémarrage) |
| `tradeio.rainbow-live.pass-2355-cron` | `-` | absent | **`0 55 23 * * *`** (UTC) |
| `tradeio.execution.plan-cron` | `-` | absent | **`0 58 23 * * *`** (UTC) |
| `tradeio.execution.run-cron` | `-` | absent | **`0 59 23 * * *`** (UTC) |
| `snapshot-cron`, `archival-cron` | `-` | absents | absents → **désactivés** |

Le fichier du repo ne reflète donc pas la prod : la planification Rainbow → plan → exécution (23:55 / 23:58 / 23:59 UTC) n'existe que dans le fichier externe du VPS. Constat dans les logs du VPS (nuit du 05→06/11, soit 00:55 / 00:58 / 00:59 heure de Paris) : les trois jobs ont tourné (`errors=0`). `DecisionOrchestratorJob` tourne chaque jour à 06:00 ; une stack trace est présente dans `TradeIO5-error.2026-11-04.log` (déjà vue les 11 et 12/10), non analysée ici.

Les autres jobs (veille média, historisation ETF flow, backup hebdo) gardent leurs défauts du code.

`-` est la valeur spéciale Spring (`Scheduled.CRON_DISABLED`) qui désactive l'enregistrement de la tâche planifiée — vérifié empiriquement dans le projet (test dédié sur `DecisionScenarioSnapshotJob`), pas seulement supposé.

**Conséquence directe pour un agent qui répond à "l'app génère-t-elle des décisions en continu ?"** : non, par défaut. Le pipeline complet (orchestration → photo → archivage) ne tourne qu'à la demande via les endpoints admin, tant que ces 3 crons restent désactivés. Les jobs « Oui » du tableau tournent en continu par défaut.

Pour activer les jobs désactivés (test en conditions réelles), décommenter dans le profil actif :

```properties
tradeio.decision.snapshot-cron=0 0 6 * * *
tradeio.decision.archival-cron=0 0 6 * * *
tradeio.decision.orchestrator-cron=0 0 * * * *
tradeio.rainbow-live.pass-2355-cron=0 55 23 * * *
tradeio.execution.plan-cron=0 58 23 * * *
tradeio.execution.run-cron=-   # ne pas activer avant le déverrouillage LIVE (étape d)
```

`RainbowLivePass2355Job`, `ExecutionPlanJob` et `ExecutionJob` (cf. [`architecture/10-execution-plan.md`](../architecture/10-execution-plan.md)) déclarent `zone = "UTC"` explicitement (run Rainbow, cf. [`architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md)) ; ils ne suivent pas le fuseau JVM. Toutes les autres heures de cron sans `zone` explicite sur `@Scheduled` s'exécutent dans le fuseau horaire de la JVM (confirmé `Europe/Paris` en environnement de déploiement observé pour la veille média).

Isolation par élément (asset, source) répétée dans plusieurs jobs (`EtfFlowHistorizationJob` par asset, `MediaWatchIngestionJob` par source) : un échec sur un élément n'empêche jamais la tentative sur les autres au sein du même cycle.

## Journal d'exécution (`job_run`)

Vérifié le : 2026-11-06 (`service/doctor/**`, `service/scheduler/**`).

Chaque exécution d'un job planifié laisse une ligne `job_run` (table gérée par Flyway) : job, déclencheur (`CRON` / `MANUAL`), statut (`OK` / `PARTIAL` si des éléments isolés sont en erreur / `FAILED` si exception), début, durée, nombre d'erreurs, résumé, message d'exception. L'écriture est best-effort (`JobRunRecorder`) : un échec du journal ne casse jamais le job, et l'exception du job est relancée à l'identique.

Jobs tracés : `MacroHistorizationJob`, `RainbowLivePass2355Job`, `ExecutionPlanJob`, `ExecutionJob`, `HistoricalDataBackupJob`, `MediaWatchIngestionJob`, `MediaWatchExtractionJob`, `EtfFlowHistorizationJob`, `DecisionScenarioSnapshotJob`, `UserArchivalJob`. Les déclenchements manuels `POST /api/admin/rainbow-live/run` et du plan du jour (Console) sont tracés en `MANUAL`. `DecisionOrchestratorJob` n'est pas tracé (hors périmètre du Docteur pour l'instant).

Purge : `JobRunPurgeJob` (`tradeio.doctor.purge-cron`, défaut `0 30 3 * * *`, actif par défaut) supprime les traces de plus de 90 jours (`DoctorDefaults.JOB_RUN_RETENTION_DAYS`).

Ce journal alimente le Docteur et s'affiche dans l'onglet Admin « Diagnostic » ([`architecture/12-doctor.md`](../architecture/12-doctor.md)). Le purge supprime aussi les alarmes résolues de plus de 90 jours. Il purge aussi les jetons de vérification d'e-mail ([`architecture/07-security.md`](../architecture/07-security.md)).
