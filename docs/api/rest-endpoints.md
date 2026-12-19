---
statut: courant
vérifié_le: 2026-11-07
modifié_le: 2026-12-18
empreinte: 3bb37830c8
---
# Endpoints REST

Vérifié le : 2026-11-07 (`controller/**`, dont `Expert*Controller`, `RainbowLiveController`, `RainbowLiveBindingController`).

## Web (Thymeleaf, `MainController`)

| Méthode | Chemin | Rôle requis | Description |
|---|---|---|---|
| GET | `/` | public | Page de présentation (landing) ; utilisateur connecté ⇒ redirection `/app` |
| GET | `/login` | public | Formulaire de login (connecté ⇒ `/app`) |
| GET | `/register` | public | Formulaire d'inscription (connecté ⇒ `/app` ; inscription fermée ⇒ `/login`) ; affiche `ok`, `exception` et les messages de validation reçus en paramètres de redirection |
| GET | `/admin` | ADMIN | Page admin |

## Authentification (`AuthController`, `/api/auth`)

| Méthode | Chemin | Rôle | Description |
|---|---|---|---|
| POST | `/api/auth/signinForm` | public | Login formulaire, pose le cookie JWT, restaure l'owner si `archivedAt != null` |
| POST | `/api/auth/signupForm` | public | Inscription formulaire, **fermée par défaut** (`tradeio.signup.enabled=false` ⇒ redirige vers `/login`, rien n'est créé) ; le compte créé reçoit toujours `ROLE_USER` (rôles postés ignorés) ; e-mail contrôlé et lien de vérification envoyé |
| GET / POST | `/verify-email?token=` | **public** | GET : page de confirmation ; POST : consomme le lien ; échec indifférencié ([`../architecture/07-security.md`](../architecture/07-security.md)) |
| GET / POST | `/forgot-password` | **public** | POST `email` : envoie un lien de réinitialisation si un compte éligible porte l'adresse ; réponse identique sinon ([`../architecture/07-security.md`](../architecture/07-security.md#mot-de-passe)) |
| GET / POST | `/reset-password?token=` | **public** | GET : formulaire ; POST `token`, `password`, `confirmation` : consomme le lien et pose le mot de passe |
| GET | `/api/auth/signoutForm` | public | Logout (nettoie le cookie JWT) |

Les endpoints JSON (`/signin`, `/signup`, `/signout`) sont **commentés dans le code**, non actifs — seules les variantes `*Form` (POST formulaire, réponses `ModelAndView`) sont en service.

## Affectations Système (admin, `AdminSystemAffectationController`, `/api/admin/system-affectations`, `ROLE_ADMIN`)

| Méthode | Chemin | Rôle |
|---|---|---|
| GET | `/api/admin/system-affectations` | Un élément par actif : nom, Trend / Rainbow Up / Rainbow Down (`{id, name, baseRole}`), `defined` (faux = presets de base), `users`, `activeLinks`, `trendPresets` / `rainbowPresets` (candidats SYSTEM) |
| PUT | `/api/admin/system-affectations/{actif}` | `{name, trendPresetId, rainbowUpId, rainbowDownId}` : définit l'Affectation Système et la propage à tous les utilisateurs ; 400 (preset non SYSTEM / autre actif / nom vide), 409 (nom pris par une Affectation utilisateur) |

## Utilisateurs et accès VPS (admin, `AdminUserAccessController`, `/api/admin/users`, `ROLE_ADMIN`)

Erreurs au format `{"error": "..."}` (400, 404, 409, 502). Cf. [`../architecture/07-security.md`](../architecture/07-security.md).

| Méthode | Chemin | Description |
|---|---|---|
| GET | `/api/admin/users` | Liste (id, nom), pour les sélecteurs |
| POST | `/api/admin/users` | `{username, email, sshAccess}` : crée l'utilisateur (`ROLE_USER`, mot de passe généré renvoyé une seule fois), e-mail obligatoire (400 invalide / domaine interdit, 409 déjà utilisé) → `emailLink` : `SENT` / `SMTP_UNAVAILABLE` / `APP_URL_MISSING` / `FAILED` ; `sshAccess` ⇒ `PENDING_KEY` |
| PUT | `/api/admin/users/{id}/email` | `{email}` : change l'adresse (non vérifiée) et envoie le lien → `{id, email, state, sendStatus}` (400, 409 identique / déjà utilisée / `System`) |
| POST | `/api/admin/users/{id}/email/verification` | Renvoie le lien, sans temporisation (409 déjà vérifiée ou adresse non autorisée) |
| GET / PUT | `/api/admin/users/mail-redirect` | `{address, enabled, active}` / `{enabled}` : redirection des e-mails vers la boîte de test |
| GET | `/api/admin/users/access` | Utilisateurs avec `enabled`, `sshStatus`, `sshMessage`, `sshUpdatedAt`, `email`, `emailState`, `emailVerifiedAt` |
| POST | `/api/admin/users/{id}/ssh-key` | `{publicKey}` : crée le compte VPS (`ssh-ed25519`) |
| POST | `/api/admin/users/{id}/ssh/sync` | « Réessayer » : aligne le VPS sur l'état applicatif |
| PUT | `/api/admin/users/{id}/enabled` | `{enabled}` : (dés)active l'utilisateur et son accès VPS |
| DELETE | `/api/admin/users/{id}` | Retrait : supprime le compte VPS puis désactive l'utilisateur (données conservées) |
| GET | `/api/admin/users/ssh/reconcile` | Écarts app / VPS (orphelins, manquants, divergences, clés en attente) |
| GET | `/api/admin/users/{id}/ssh/client-conf` | `tradeio.conf` prérempli (texte) |
| GET | `/api/admin/users/{id}/ssh/client-package` | Zip : scripts de `tradeio.ssh.client-dir` + `tradeio.conf` du compte |

## Décision / scénarios (admin, `/api/admin/decision`)

Tous ces endpoints partagent le préfixe `/api/admin/decision`. Introduits progressivement (Palier 3) pour tester manuellement le pipeline sans passer par la base de données.

| Méthode | Chemin | Rôle | Action |
|---|---|---|---|
| GET | `/opinion?symbol=&scope=` | ADMIN | Calcule une Opinion à la demande (`TreeAnalysisFacade.getOpinion`), scope `LOCAL` utilise les mêmes strategies par défaut que l'orchestrateur automatique |
| GET | `/scenarios[?owner=]` | ADMIN ou API_AGENT | Liste les scénarios actifs (lecture seule) |
| GET | `/decisions[?owner=]` | ADMIN ou API_AGENT | Liste les décisions actives (lecture seule) |
| POST | `/orchestrate` | ADMIN | Déclenche un cycle complet (`DecisionOrchestrator.runCycle()`) — équivalent manuel de `DecisionOrchestratorJob` (désactivé par défaut) |
| POST | `/snapshot` | ADMIN | Déclenche la photo quotidienne — équivalent manuel de `DecisionScenarioSnapshotJob` (désactivé par défaut) |
| POST | `/archive` | ADMIN | Déclenche l'archivage sur inactivité — équivalent manuel de `UserArchivalJob` (désactivé par défaut) |

`owner` : `"SYSTEM"` ou id numérique utilisateur (`ScenarioOwner.fromString`), omis = tous owners.

## ETF flow (admin, `EtfFlowAdminController`)

| Méthode | Chemin | Rôle | Action |
|---|---|---|---|
| POST | `/api/admin/etf-flow/backfill` | ADMIN | Backfill historique BTC+ETH via SoSoValue (synchrone, ~300 lignes/asset, quelques secondes). Idempotent par `(asset, date)` |

## Veille média (admin, `MediaWatchAdminController`)

| Méthode | Chemin | Rôle | Action |
|---|---|---|---|
| POST | `/api/admin/media-watch/ingest` | ADMIN | Relance immédiate de l'ingestion RSS+transcript |
| POST | `/api/admin/media-watch/extract` | ADMIN | Relance immédiate de la classification+extraction LLM |

## Autres

| Méthode | Chemin | Rôle | Description |
|---|---|---|---|
| GET | `/api/help` | authentifié | Sommaire de l'aide (`id`, `titre`, `groupe`, `ordre`, `resume`) : pages publiques de `docs/user/` (`HelpService`) |
| GET | `/api/help/{id}` | authentifié | Une page d'aide : mêmes champs + `markdown` ; 404 si l'id est inconnu ou en brouillon |
| GET | `/api/overview?quoteCurrency=&exchangeCode=` | authentifié | Positions détenues par l'utilisateur connecté (`AssetOverviewService`) ; un wallet dont les soldes sont illisibles (ou sans client d'exchange, ex. OKX) est ignoré (WARN) |
| GET | `/api/user/notifications` | authentifié | Notifications de l'utilisateur connecté (flux admin en plus pour un admin), paginées : `unread`, `page`, `size` (≤ 100) ; [`../architecture/16-notifications.md`](../architecture/16-notifications.md) |
| GET | `/api/user/notifications/unread-count` | authentifié | Non-lus `{user, admin, total}` (admin = 0 pour un non-admin) |
| POST | `/api/user/notifications/{id}/read` | authentifié | Marque lue (204 ; 404 si inconnue ou pas la sienne) |
| POST | `/api/user/notifications/read-all` | authentifié | Marque tout lu → `{updated}` |
| GET / PUT | `/api/user/notifications/preferences` | authentifié | Matrice événement × canal : `{sections:[{flow, columns:[{channel,label,configured,reason}], groups:[{label, rows:[{code,label,help,level,cells:{CANAL:{enabled,locked,defaultEnabled}}}]}]}]}` (section ADMIN pour les admins). PUT `{changes:[{code,channel,enabled}]}` → matrice ; événement ou canal inconnu / non proposé = 400 ; case verrouillée ignorée |
| POST | `/api/user/notifications/preferences/reset` | authentifié | Rétablit les défauts → matrice |
| GET | `/api/user/notifications/settings` | authentifié | Récap quotidien et heures calmes : `{recapMinute, quietStartMin, quietEndMin, timeZone}` (minutes depuis minuit dans `timeZone`, identifiant IANA, défaut `Europe/Paris` ; plage nulle = pas d'heures calmes) |
| PUT | `/api/user/notifications/settings` | authentifié | Remplace ces réglages (400 si une heure est hors 0-1439 ou si `recapMinute` n'est pas un multiple de 15 ; `quietStartMin = quietEndMin` = aucune plage ; `timeZone` absent = conservé, inconnu ou offset fixe = 400) |
| GET | `/api/user/notifications/settings/time-zones` | authentifié | Liste des fuseaux acceptés pour `timeZone` |
| GET | `/api/user/telegram` | authentifié | `{bots:[{role,available,linked,linkedAt}], testEnabled}` ; le bot `system` n'apparaît que pour un admin ; ni token ni chat_id |
| POST | `/api/user/telegram/{role}/link` | authentifié | `{url, expiresAt}` : deep link `t.me/<bot>?start=<jeton>` à usage unique, 15 min, remplace le précédent. `role` = `user` ou `system` (403 non-admin, 404 inconnu, 503 bot indisponible) |
| POST | `/api/user/telegram/{role}/test` | authentifié, **profil `dev` seulement** | Envoie un message basique au chat lié (404 hors dev, 409 non lié, 502 Telegram refuse) ; `GET` expose `testEnabled` |
| DELETE | `/api/user/telegram/{role}` | authentifié | Délie le chat du bot (et invalide le jeton en cours) |
| GET | `/api/user/mail` | authentifié | `{available, address, addressState, verifiedAt, testEnabled, nextResendAt}` : `available` = relais SMTP configuré, `nextResendAt` = fin de temporisation du renvoi (nul = possible) ; aucun identifiant SMTP |
| POST | `/api/user/mail/verification` | authentifié | Renvoie son lien de vérification → même corps que le GET ; 409 rien à vérifier ou envoi non configuré, 429 temporisation ([`07-security.md`](../architecture/07-security.md#adresse-e-mail-et-vérification)), 502 erreur technique d'envoi ; corps d'erreur `{error}` |
| POST | `/api/user/password` | authentifié | `{currentPassword, newPassword, confirmation}` → 204, nouveau cookie, autres sessions invalidées ; 400 `{error}` |
| POST | `/api/user/password/reset-link` | authentifié | Envoie un lien de réinitialisation à l'adresse du compte → 204 ; 409 indisponible ou adresse inutilisable, 429 temporisation, 502 erreur d'envoi |
| GET | `/api/user/mcp-tokens` | authentifié | Ses tokens MCP actifs : `[{id, name, prefix, createdAt, lastUsedAt}]` |
| POST | `/api/user/mcp-tokens` | authentifié | `{name}` → 201 `{info, token}` (**seule** réponse avec le token) ; 400 nom invalide, 409 plafond de 10 |
| DELETE | `/api/user/mcp-tokens/{id}` | authentifié | Révoque → 204 ; 404 inconnu ou d'un autre utilisateur |
| POST | `/api/user/mail/test` | authentifié, **profil `dev` seulement** | Envoie un mail de test à l'adresse effective (404 hors dev, 409 SMTP non configuré ou adresse non vérifiée, 502 relais refuse) |
| GET / POST | `/api/auth/mail/unsubscribe?u=&t=&s=` | **public** (signature HMAC dans `s`) | GET : page de confirmation ; POST : décoche la case e-mail de l'événement `t` du user `u` (page de résultat ; lien invalide ⇒ page d'erreur, rien n'est modifié). Cible du `List-Unsubscribe` one-click |
| GET/PUT | `/api/user/risk-cursor` | authentifié | Curseur de risque continu (0-10) de l'utilisateur connecté |
| GET | `/api/calibration/zones?symbol=` | **public, volontairement sans `@PreAuthorize`** | Recalcul à la demande des zones de consolidation/régime ADX, pour l'outil de diagnostic `tools/calibration/zone_view_v2.html`. `@CrossOrigin("*")` car ouvert en `file://` |

Voir [`architecture/07-security.md`](../architecture/07-security.md) pour le fonctionnement réel de l'autorisation (la chaîne de filtres URL est permissive ; seules les annotations `@PreAuthorize` protègent réellement).

## Voir aussi (suite de ce document)

- [`rest-execution-plans.md`](rest-execution-plans.md) — Endpoints REST — Plans d'ordres et état d'exécution
- [`rest-rainbow-live.md`](rest-rainbow-live.md) — Endpoints REST — Rainbow live (bindings, wallet, décisions, modulation, run)
- [`rest-expert-portfolio.md`](rest-expert-portfolio.md) — Endpoints REST — Espace Expert, patrimoine, préférences

## Macro

Lecture du marché (`/api/macro/insight`, `/reports`, `/scores/macro`, rapport admin) : [`../architecture/17-lecture-marche.md`](../architecture/17-lecture-marche.md#api).

`GET /api/macro/videos` : `[{title, channel, url, publishedAt, status, error, claims:[{symbol, sentiment, horizon}], summary, keyLevels:[{symbol, level, label}], scenarios:[string], topics:[string]}]` (toutes les vidéos ingérées des 14 derniers jours ; `error` = motif lisible).

`GET /api/macro/summary` : `{createdAt, videos, summary, disagreements:[string]}` (dernier résumé global ; `summary` nul tant qu'aucun).

`GET /api/macro/video-history?days=90` (30 à 180) : `{themes:[{name, tags, points:[{day, value}]}], opinions:[{day, channel, symbol, horizon, sentiment}], journal:[{createdAt, videos, summary, disagreements}], btc:{price:[{day, value}], scores:{horizon:[{day, value}]}}}`.

`GET /api/macro/views` : `[{symbol, views:[{horizon, sentiment, score, channels, bullish, bearish, disagreement}]}]` (synthèse 14 jours, toutes les vidéos ; actifs les plus commentés d'abord).

`GET /api/macro/liquidity` : `{asOf, price, step, bids:[{price, amount}], asks:[…]}` (carnet Binance BTC/USDC, montants USDC par tranche de 250, ± 10 % ; cache 1 min ; `price` nul si indisponible).

`GET /api/macro/liquidity/history` : `{price, bid, ask}` (un point par jour relevé : cours et plus gros mur d'achat / de vente à plus de 1 % du cours).

`GET /api/macro/history` : `{asOf, series:[{code, points:[{day, value}]}]}` (un an, `points` vide si indisponible).

`GET /api/macro` (authentifié, `MacroController`) : `{asOf, indicators:[{code, value, previous, readAt}], events:[{title, country, dateTime}]}` ; `value` nul = jamais obtenu depuis le démarrage ; cache serveur 30 min (quota Twelve Data).
