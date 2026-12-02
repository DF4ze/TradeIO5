---
statut: journal
modifié_le: 2026-11-28
empreinte: 4dcc5642a9
---
# Étude — Séparation des alarmes SYSTEM / STRATEGY (Diagnostic vs onglet Stratégie)

Daté : 2026-11-28. Étude seulement, rien de codé. Décisions de Clem : [`decisions/docteur-admin-ux.md`](../decisions/docteur-admin-ux.md). État courant du Docteur : [`architecture/12-doctor.md`](../architecture/12-doctor.md).

## 1. Problème
Le Diagnostic mélange incidents techniques et déroulement normal de la stratégie. Cas déclencheur : achat ETH sur Revolut X (compte peu fourni, lien en simulation) => alarme `PLAN_PROBLEMS` « plan partiel » qui ressemble à une panne alors que tout fonctionne.

## 2. Historique réel des alarmes (prod, `doctor_alarm`, 28 lignes au 2026-11-28)
| Contrôle | Lignes | Nature réelle | Catégorie |
|---|---|---|---|
| `LOG_ERRORS` | 13 | ERROR en log (Unauthorized JWT, doublons SQL…) | SYSTEM |
| `EXECUTION_STATE` (kill-switch levé) | 2 | bruit corrigé (défaut 0) | SYSTEM |
| `JOB_SCHEDULE` (run Rainbow partiel) | 2 | job en erreur | SYSTEM |
| `INTERNET_ACCESS` (DNS Kraken) | 1 | réseau | SYSTEM |
| `PLAN_PROBLEMS` CRIT (#28, #29, #30, #46) | 4 | bloqué EXECUTING, step UNKNOWN, échec | SYSTEM |
| `PLAN_PROBLEMS` WARN « partiel » (#31, #50, #51, #52) | 4 | un step FILLED (ETH réel), les autres PLANNED non joués (simulation / non financés) | **STRATEGY** |
| `PLAN_PROBLEMS` WARN `*_CLAMPED` (#47) | 1 | ordre limité au plafond par ordre | **STRATEGY** |
| `NEW_ASSET_PROPOSAL` | 1 | actif à valider (workflow admin) | STRATEGY |

=> 6 lignes STRATEGY sur 28, mais ~3 000 occurrences cumulées (#50 : 707, #51 : 419, #52 : 131, #47 : 872…) : c'est le bruit permanent constaté. Les 3 alarmes « partiel » encore ouvertes (ACKED) sont toutes STRATEGY.
Un plan peut mêler les deux (#46 : step UNKNOWN **et** plafond) : un sujet, deux catégories => deux alarmes.

## 3. Règle de scission
Test unique, posé sur **l'émetteur**, jamais sur le texte du message :
- **SYSTEM** : l'appli ne fait pas ce qu'elle doit (état inattendu du code, de l'infra, d'un provider, du moteur ; issue d'ordre inconnue). Se corrige par une intervention technique, indépendamment des réglages de stratégie.
- **STRATEGY** : l'appli fait exactement ce qu'elle doit, mais le résultat diffère de ce que veut la stratégie (solde, plafond, route chère, signal, simulation, actif non validé, lien suspendu). Se corrige par une décision, un réglage ou du capital.
- Doute => **SYSTEM** (mieux vaut un faux positif visible qu'un incident masqué). Issue inconnue côté exchange (`UNKNOWN`) => toujours SYSTEM.

## 4. Technique (pour tenir dans le temps)
1. `enum AlarmCategory { SYSTEM, STRATEGY }`. Méthode **abstraite** `category()` sur `DoctorCheck` (sans défaut : un nouveau contrôle ne compile pas sans choisir). Invariant : **un contrôle = une catégorie** ; pas de surcharge par résultat. Test unitaire qui parcourt tous les beans `DoctorCheck`.
2. Colonne `doctor_alarm.category` (Flyway `V<n>`, idempotent, défaut `SYSTEM`) ; rattrapage de l'historique par `check_id` (tableau §2), `PLAN_PROBLEMS` par message (`partiel` / `_CLAMPED` => STRATEGY). Pas de relecture manuelle.
3. Scinder `PlanProblemsCheck` : `PLAN_PROBLEMS` (SYSTEM : FAILED, EXECUTING bloqué, step UNKNOWN, rejet technique) et `PLAN_STRATEGY` (STRATEGY : PARTIAL, EXPIRED, `*_CLAMPED`, rejet métier). Évaluateur partagé, deux clés d'alarme (`PLAN_PROBLEMS:plan#46`, `PLAN_STRATEGY:plan#46`).
4. Source de vérité du métier vs technique pour les blocages : ajouter `category()` à `ExecutionBlockReason` (exhaustif à la compilation). Proposition : STRATEGY = `CAP_*`, `NO_BASE_AMOUNT`, `PENDING_VALIDATION`, `FIRST_LIVE_NOT_VALIDATED`, `BINDING_DISABLED`, `LINK_SUSPENDED`, `NOT_TRADABLE` ; SYSTEM = `MODE_NOT_LIVE`, `LIVE_LOCKED`, `MASTER_KEY_MISSING`, `PORT_UNAVAILABLE`, `KILL_SWITCH`, `PLAN_NOT_EXECUTABLE`, `CREDENTIAL_INVALID`, `NO_BINDING`.
5. Rejet de step : il n'existe qu'un `last_error` texte. Introduire un type de rejet (`FUNDS`, `MIN_SIZE`, `CAP`, `TECHNICAL`) posé par l'exécuteur ; tant qu'il n'existe pas, tout rejet reste SYSTEM (règle du doute).

## 5. Sévérité et compteurs
- Nouvelle sévérité `INFO` (rang 0, au-dessous de WARN) : l'alarme est créée et visible, **jamais comptée** (`countOpenBySeverity`, `menuCount`, pire statut). Montée INFO => WARN réouvre une alarme acquittée (logique d'escalade existante).
- STRATEGY sur lien **simulation** ou **désactivé** => `INFO` (donnée de `RainbowLiveOrderPlanAsset.simulated` / `BindingExecutionMode`). STRATEGY sur lien **actif** => WARN, **seulement si persistant** (seuil à fixer, ex. N jours sans exécution) ; un solde insuffisant ponctuel reste INFO.
- Pastille du menu `/app` et de l'onglet Diagnostic = SYSTEM WARN/CRIT seulement. L'onglet Stratégie a sa propre pastille (STRATEGY WARN/CRIT ; INFO exclu). `NEW_ASSET_PROPOSAL` conserve son compte `pendingAssets`.
- Notifications (futur chantier) : SYSTEM seulement ; STRATEGY consultatif.

## 6. UX
Nouvel onglet Admin « Stratégie » à côté de « Diagnostic » (`fragments/admin/`) : même liste d'alarmes (Acquitter / Reporter, filtre « résolues »), groupée par lien (utilisateur × actif × provider) avec badge « Simulation » ; Diagnostic filtre `category=SYSTEM`. Endpoints : paramètre `category` sur `/api/admin/doctor/alarms`.

## 7. Tranché par Clem (2026-11-28)
`LINK_SUSPENDED` = STRATEGY ; `NEW_ASSET_PROPOSAL` = STRATEGY, sévérité CRIT ; `TRANSIT_STOCK` = SYSTEM ; seuil de persistance avant INFO → WARN sur lien actif : reporté au chantier des notifications utilisateur (d'ici là, WARN direct). Alarmes STRATEGY par utilisateur côté `/app` : hors lot. Constaté hors périmètre : `LOG_ERRORS` remonte les 401 JWT comme ERROR (couvert par le TODO « agrégation par signature » de [`known-gaps/doctor-diagnostic.md`](../known-gaps/doctor-diagnostic.md)).
