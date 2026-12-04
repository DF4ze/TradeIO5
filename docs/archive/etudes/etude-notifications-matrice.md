---
statut: archivé
sujet: Étude — Notifications : matrice événement × canal par user, catalogue, défauts, migration
remplacé_par: docs/decisions/notifications.md
archivé_le: 2026-12-04
raison: Q1-Q7 tranchées (recos acceptées), implémentée
modifié_le: 2026-12-04
empreinte: a217240edc
---
# Étude — Matrice notifications (événement × canal × sévérité)

> ⚠ **ARCHIVÉ le 2026-12-04** — Q1-Q7 tranchées (recos acceptées), implémentée. Remplacé par `docs/decisions/notifications.md`. Ne jamais lire comme référence de l'état courant.

Daté : 2026-12-04. Étude seulement, rien de codé. Décisions : [`decisions/notifications.md`](../../decisions/notifications.md). État courant : [`architecture/16-notifications.md`](../../architecture/16-notifications.md).

## 1. Constat
- 4 réglages distincts : `alerts_disabled` (coupe partout), `telegram_types`, `mail_types`, `recap_enabled/mail/telegram`.
- Éligibilité hors app câblée : USER ≥ WARNING ; ADMIN = ERROR. Telegram admin sans préférence (lier = tout recevoir).
- Non notifiés au user : plan `EXPIRED`, issue d'ordre inconnue, ordre limité au plafond, achat annulé par la bande (`BAND_LIMIT`), switch Bull / Bear, clé refusée par la sonde `KEY_REJECTED` (admin seul).

## 2. Catalogue
Sév. : **C** critique, **I** important, **N** informatif. 🔒 = On App non coupable. Transition = règle actuelle `NotificationService.publish` sauf mention.

### 2.1 User — source existante (à coder)
| Code | Événement | Source / émetteur | Sév. | Transition | `dedupKey` |
|---|---|---|---|---|---|
| `CREDENTIAL_PROBLEM` 🔒 | clé rejetée / soldes illisibles | `UserAlertService` (tradability) ; + `KeyRejectionCheck` CRIT (ajout `owner_user_id`) | C | apparition ; clôture à disparition | type:lien ; sonde : type:key:code/scope |
| `PLAN_PROBLEM` 🔒 | plan bloqué / échoué | `UserAlertService`, dernier plan `BLOCKED`/`FAILED` | C | idem | type:jour (inchangée) |
| `ORDER_UNKNOWN` 🔒 *nouveau* | issue d'ordre inconnue | dernier plan : `EXECUTING` ou step `UNKNOWN` > 35 min (`PLAN_STUCK_MINUTES`) | C | idem | type:planId |
| `PLAN_INCOMPLETE` *scission* | plan partiel / expiré | dernier plan `PARTIAL` (hors simulation seule) / `EXPIRED` (aujourd'hui non notifié) | I | idem | type:jour |
| `LINK_SUSPENDED` | lien suspendu : paire retirée, provider déconnecté, liste noire | alarme `LINK_SUSPENDED` WARN (après 3 j) | I | passage WARN ; clôture à résolution | type:lien |
| `BUY_BLOCKED` | achat bloqué, cash insuffisant | snapshot live `BLOCKED` / `INSUFFICIENT_CASH` | I | apparition | type:lien |
| `NOT_TRADABLE` | actif non tradable sans fiat | `UserAlertService` | I | apparition | type:lien |
| `TRANSIT_STOCK` | stock en transit | `UserAlertService` | I | apparition | type:lien |
| `REGIME_SWITCH` *nouveau* | switch de jeu Bull ↔ Bear | `rainbow_live_run` J vs J-1 : `signal_active_set` différent à `configHash` égal (lien non désactivé) | I | **ponctuel** | type:affectation:jour |
| `DATA_UNAVAILABLE` | données indisponibles | `UserAlertService` | N | apparition | type:lien |
| `BAND_LIMIT` *nouveau* | borne d'exposition : ordre ramené à 0 | snapshot live `blockReason = BAND_LIMIT` | N | apparition ; clôture après exécution ou 7 j sans (anti-yoyo) | type:lien |
| `ORDER_CLAMPED` *nouveau* | ordre limité au plafond | `executionBlockReason` contient `_CLAMPED` | N | apparition | type:jour |
| `ORDERS_EXECUTED` | ordres réels exécutés | `DailyRecapService` | N | récap seul (déjà tranché) : ligne affichée, seule la case Récap | — |
| `DAILY_RECAP` | récap quotidien | `DailyRecapJob` | N | 1 / jour, si contenu | type:date |

**Ponctuel** (`REGIME_SWITCH`) : non clos par `syncUserFlow` (sinon remise différée par heures calmes => `SKIPPED`) ; clos au switch suivant ou après 7 j (purge possible).

### 2.2 Admin — source existante
| Code | Événement | Source | Sév. | `dedupKey` |
|---|---|---|---|---|
| `SYSTEM_CRIT` 🔒 | alarme SYSTEM CRIT | `AdminAlarmNotifier` (tous contrôles SYSTEM) | C | `ALARM:clé` |
| `SYSTEM_WARN` | alarme SYSTEM WARN | idem | N | idem (escalade WARN→CRIT = nouvelle) |
| `ASSET_TO_VALIDATE` | actif à valider | alarme `NEW_ASSET_PROPOSAL` | I | idem |

Pas de ligne par contrôle (une douzaine de contrôles SYSTEM : matrice illisible, besoin non exprimé).

### 2.3 TODO (non codés)
| Code | Événement | Manque |
|---|---|---|
| `MACRO_EVENT` | évènement macro (calendrier, fenêtre de risque) | **source à venir**. Type déclaré au catalogue Java `available=false` : sans émetteur, non affiché |
| `LOW_CASH` | cash / autonomie bas (préventif) | aucune autonomie calculée en live (seulement proposition d'onboarding) ni seuil ; couvert a posteriori par `BUY_BLOCKED` |
| `CHANNEL_LOST` | bot bloqué => Telegram délié | source présente (`TelegramDeliveryService`), hors demande : voir Q7 |
| `PRESET_CHANGED` | affectation système modifiée par l'admin | pas d'évènement émis |
| `ACCOUNT_SECURITY` | mot de passe, connexion | dépend du TODO mot de passe |

## 3. Modèle de préférences
- Une seule table : `notification_preference(user_id FK cascade, event_code varchar(40), channel varchar(10), enabled bit)`, unique `(user, event, channel)`.
- Canaux : `ON_APP`, `TELEGRAM`, `MAIL`, `RECAP`. « Récap seulement » = Récap coché, Telegram et Mail décochés (pas de mode à part).
- **Creuse** : pas de ligne => défaut du catalogue. Valeur effective = verrou ? vrai : ligne ?? défaut. Case non applicable (admin × Récap, `ORDERS_EXECUTED` hors Récap) = « — ».
- Catalogue unique Java (`NotificationCatalog` : code, flux, thème, libellé, sévérité, défauts, verrous, `available`). Front : tout vient de `GET /api/user/notifications/preferences` ; `PUT` (cases modifiées) ; `POST …/reset` (supprime les lignes du user). Les listes `ALERTS` / défauts du front disparaissent.
- Canaux indépendants : notification créée si ≥ 1 case ; remise `ON_APP` seulement si cochée ; cloche, liste, badge et bannières d'accueil filtrent sur cette remise ; récap filtre sur `RECAP`.
- Éligibilité Telegram / Mail = matrice (le seuil de gravité câblé disparaît). Heures calmes inchangées.
- `DAILY_RECAP` : sa ligne remplace `recap_enabled/mail/telegram` (aucune case = désactivé). Heure, fuseau, plage calme : inchangés.
- Désinscription mail : `MAIL=false` sur l'événement ; anciens liens `t=<TYPE>` acceptés (`DOCTOR_ALARM` => `SYSTEM_CRIT`).
- Garde-fous (serveur) : 🔒 => `ON_APP` forcé à l'écriture et à la lecture. Hors app : `NotificationTexts` seul (type, actif, lien ; ni montant ni solde), libellés des nouveaux types ajoutés, testés.
- Nouveaux `NotificationType` : `PLAN_INCOMPLETE`, `ORDER_UNKNOWN`, `REGIME_SWITCH`, `BAND_LIMIT`, `ORDER_CLAMPED` (migration de l'enum).

## 4. Défauts proposés
Règle : C => tous canaux ; I => App + Telegram ; N => App / récap. ✔ coché, · décoché, 🔒 forcé.

| User | App | Telegram | Mail | Récap | Argument |
|---|---|---|---|---|---|
| `CREDENTIAL_PROBLEM` | 🔒 | ✔ | ✔ | ✔ | plus rien ne s'exécute |
| `PLAN_PROBLEM` | 🔒 | ✔ | ✔ | ✔ | achat du jour perdu |
| `ORDER_UNKNOWN` | 🔒 | ✔ | ✔ | ✔ | argent réel, issue incertaine |
| `PLAN_INCOMPLETE` | ✔ | ✔ | · | ✔ | partiel : à regarder, pas d'urgence |
| `LINK_SUSPENDED` | ✔ | ✔ | · | ✔ | déjà filtré par 3 j |
| `BUY_BLOCKED` | ✔ | ✔ | · | ✔ | action : alimenter le cash |
| `NOT_TRADABLE` | ✔ | ✔ | · | ✔ | action : revoir le lien |
| `TRANSIT_STOCK` | ✔ | ✔ | · | ✔ | jambe 2 à terminer |
| `REGIME_SWITCH` | ✔ | ✔ | · | ✔ | rare, change le comportement |
| `DATA_UNAVAILABLE` | ✔ | · | · | ✔ | souvent transitoire |
| `BAND_LIMIT` | ✔ | · | · | ✔ | fonctionnement voulu |
| `ORDER_CLAMPED` | ✔ | · | · | ✔ | plafond choisi par le user |
| `ORDERS_EXECUTED` | — | — | — | ✔ | tranché : récap |
| `DAILY_RECAP` | ✔ | ✔ | ✔ | — | tranché (lot D) |

| Admin | App | Telegram | Mail | Argument |
|---|---|---|---|---|
| `SYSTEM_CRIT` | 🔒 | ✔ | ✔ | l'appli ne fait pas son travail ; jamais différé |
| `SYSTEM_WARN` | ✔ | · | · | bruyant (`LOG_ERRORS`, redirection mail) ; jamais hors app aujourd'hui |
| `ASSET_TO_VALIDATE` | ✔ | ✔ | · | action sans urgence (mail : aujourd'hui coché) |

Telegram / Mail cochés sans canal configuré : sans effet tant que bot non lié / e-mail non vérifié.

## 5. Migration (users existants : comportement inchangé)
`V22` schéma (table + enum), `V23` reprise en SQL portable (`INSERT … SELECT … NOT EXISTS`, testée sur H2) : lignes **explicites** pour chaque user existant.

| Cible | Reprise |
|---|---|
| type dans `alerts_disabled` | App, Telegram, Mail, Récap = non (🔒 : App forcé, seule rupture) |
| sinon App / Récap | oui |
| Telegram | type ∈ `telegram_types` ; `null` (jamais lié) => `CREDENTIAL_PROBLEM` + `PLAN_PROBLEM` |
| Mail | type ∈ `mail_types` ; `null` => `CREDENTIAL_PROBLEM` + `PLAN_PROBLEM` (+ admin) |
| `PLAN_INCOMPLETE`, `ORDER_UNKNOWN` | copie de `PLAN_PROBLEM` ; notifications « PARTIAL » ouvertes retypées (clé comprise, pas de renotification) |
| `REGIME_SWITCH`, `BAND_LIMIT`, `ORDER_CLAMPED` | App + Récap oui, Telegram / Mail non |
| Récap (`DAILY_RECAP`) | App = `recap_enabled` ; Telegram / Mail = `recap_enabled` et `recap_telegram` / `recap_mail` (null = oui) |
| Admins existants | `SYSTEM_CRIT` : Telegram oui, Mail selon `DOCTOR_ALARM` ; `ASSET_TO_VALIDATE` : Telegram oui, Mail selon `mail_types` ; `SYSTEM_WARN` : App seul |
| `System`, nouveaux users | `System` : repris comme les autres ; nouveaux : aucune ligne => défauts |

- Défauts anciens écrits dans `V23` = photo historique figée, pas une 2e source.
- `applyDefaultIfUnset` (Telegram) disparaît. Anciennes colonnes conservées (plus lues) => suppression ultérieure dans [`known-gaps/nettoyages.md`](../../known-gaps/nettoyages.md).
- Modif DB => `recette:tradeio-5` avant prod.

## 6. GUI
Réglages utilisateur > Notifications : thèmes **Exécution** (plans, ordres, transit), **Clés et exchanges** (clé, données), **Liens et actifs** (suspendu, non tradable, cash, bande), **Stratégie** (switch), **Synthèse** (ordres exécutés, récap) ; section **Administration** pour les admins.
- PC : tableau, colonnes App / Telegram / E-mail / Récap. Mobile : une ligne = libellé + 4 cases alignées, en-tête collant, pas de scroll horizontal.
- Canal non configuré : colonne grisée (valeurs conservées) + motif et lien d'action (bot non lié, bot système non lié, adresse non vérifiée / non distribuable, relais ou bot absent).
- 🔒 : case cochée désactivée + infobulle. Bouton « Rétablir les défauts » (confirmation).
- Cartes Telegram / E-mail : liaison, adresse, test seulement. Carte récap : heure, fuseau, heures calmes.

## 7. Tests prévus
Défauts (user, admin, nouveau user, reset) ; `V23` sur H2 (jamais réglé, vide, coupé, admin, récap off) + équivalence d'éligibilité avant / après ; verrous ; canal non configuré (aucune remise, préférence gardée) ; détecteurs nouveaux (transition, anti-yoyo, ponctuel) ; texte hors app sans montant.

## 8. À trancher
| # | Question | Reco |
|---|---|---|
| Q1 | Tableaux §4 OK ? (dont `ASSET_TO_VALIDATE` sans mail pour les nouveaux admins) | tels quels |
| Q2 | Verrous : `CREDENTIAL_PROBLEM`, `PLAN_PROBLEM`, `ORDER_UNKNOWN`, `SYSTEM_CRIT` ; App forcé même chez un existant qui l'avait coupé | oui |
| Q3 | Scinder `PLAN_INCOMPLETE` (non verrouillé) de `PLAN_PROBLEM` ? | oui |
| Q4 | Existants : nouveaux événements en App + Récap, jamais hors app | oui |
| Q5 | Défauts modifiés plus tard : suivent-ils les cases jamais touchées (table creuse) ? Existants migrés = figés | oui |
| Q6 | `REGIME_SWITCH` : les deux sens (Bull → Bear et Bear → Bull) ? | les deux |
| Q7 | Ajouter `CHANNEL_LOST` (App + Mail) maintenant ? | non, TODO |
