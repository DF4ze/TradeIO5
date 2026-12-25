---
statut: courant
vérifié_le: 2026-12-03
modifié_le: 2026-12-25
empreinte: a123a3020a
---
# Configuration

Vérifié le : 2026-10-03 (`configuration/**`, `RainbowLiveDefaultPresets`).

## Beans de configuration (`configuration/`)

| Classe | Rôle |
|---|---|
| `McpServerConfig` | Enregistre les 4 groupes de tools MCP (voir [`api/mcp-tools.md`](../api/mcp-tools.md)) |
| `LlmConfig` + `properties/LlmProperties` | Client LLM au format OpenAI (Chat Completions), pointé sur OpenRouter. Tarification par modèle optionnelle (`pricing`), utilisée uniquement en lecture pour calculer un coût a posteriori à partir de tokens déjà loggés — volontairement pas stockée en base (les tarifs changent sans devoir invalider l'historique) |
| `MarketDataCachingConfig` | Enveloppe Binance/Kraken/OKX dans un cache DB (voir [`architecture/04-market-data.md`](../architecture/04-market-data.md)) |
| `EtfFlowCachingConfig` | Enveloppe SoSoValue dans un cache DB, `@Primary` nécessaire (2 candidats `EtfFlowProvider` : SoSoValue + Farside pour le backfill) — voir [`architecture/05-external-providers.md`](../architecture/05-external-providers.md) |

## Propriétés `tradeio.*` recensées dans ce lot

| Propriété | Défaut | Effet |
|---|---|---|
| `tradeio.llm.api-key` | — (requis, `@NotBlank`) | Clé OpenRouter |
| `tradeio.llm.base-url` | — (requis) | `https://openrouter.ai/api/v1` |
| `tradeio.llm.model.{low,medium,high}` | — (chacun optionnel) | Mapping `LlmTier` → slug OpenRouter (`fournisseur/modèle`) ; fallback vers le niveau inférieur si celui demandé n'est pas configuré (`LlmService`) |
| `tradeio.llm.pricing[<slug>].{input,output}` | — (optionnel) | Tarifs par million de tokens, pour `LlmCostCalculator` |
| `tradeio.signup.enabled` | `false` | Inscription publique (`/register`, `POST /api/auth/signupForm`) ; fermée : les comptes sont créés par l'admin |
| `tradeio.legal.contact-email` / `host-name` / `host-address` / `host-phone` | vide | Pages `/contact` et `/mentions-legales` (e-mail de contact, coordonnées de l'hébergeur) ; vide ⇒ mention « non renseigné » |
| `tradeio.ssh.enabled` | `false` | `true` ⇒ provisioning réel des comptes tunnel via le helper root (VPS) ; sinon provisioner factice en mémoire. Détail : [`acces-amis-ssh.md`](acces-amis-ssh.md) |
| `tradeio.ssh.helper-path` / `sudo` / `timeout-seconds` | `/usr/local/sbin/tradeio-user` / `true` / `10` | Appel `sudo -n <helper> <cmd>` (règle sudoers limitée à ce script) |
| `tradeio.ssh.host` / `port` / `hostkey` | — / `22` / — | Valeurs du `tradeio.conf` fourni aux amis (`hostkey` = clé publique d'hôte `ssh-ed25519 AAAA…`) |
| `tradeio.ssh.local-port` / `remote` / `url` | `18080` / `127.0.0.1:9003` / `http://127.0.0.1:18080/` | Idem, côté tunnel (défauts ; la prod met `9003` partout, comme le port de l’app) |
| `tradeio.ssh.client-dir` | — | Dossier du VPS avec les scripts client zippés avec le `tradeio.conf` ; vide ⇒ pas de package |
| `tradeio.media-watch.poll-cron` | `0 30 9,15,21,3 * * *` | Cron ingestion veille média |
| `tradeio.media-watch.extraction-cron` | `0 45 9,15,21,3 * * *` | Cron extraction veille média |
| `tradeio.macro.report-cron` | `0 15 22 * * *` | Cron (fuseau du serveur) du rapport journalier de [lecture du marché](../architecture/17-lecture-marche.md) |
| `tradeio.macro.brief-ttl` | `4h` | Âge minimal avant régénération (LLM) de la version vulgarisée, si les faits ont changé |
| `tradeio.macro.finnhub.enabled` | `false` | Appel du calendrier économique Finnhub (endpoint hors plan, 403) ; ForexFactory seul par défaut |
| `tradeio.etf-flow.historization-cron` | `0 0 7 * * *` | Cron historisation ETF flow |
| `tradeio.decision.snapshot-cron` | `-` (désactivé) | Cron photo quotidienne |
| `tradeio.decision.archival-cron` | `-` (désactivé) | Cron archivage inactivité |
| `tradeio.decision.orchestrator-cron` | `-` (désactivé) | Cron orchestrateur de décision |
| `tradeio.backup.dir` | `backup/historical` | Dossier des backups `candle` / `etf_flow_snapshot` (gitignoré) |
| `tradeio.backup.historical-cron` | `0 0 4 * * SUN` | Cron du backup hebdomadaire des données historiques (`-` désactive) |
| `tradeio.rainbow-live.pass-2355-cron` | `-` (désactivé) | Cron du run Rainbow quotidien 23:55 UTC (bougie D1 ouverte ; signal + dimensionnement sur wallet réel lecture seule) |
| `tradeio.rainbow-live.resync-on-startup` | absent (désactivé) ; `true` dans `application.properties` | Au démarrage, resynchronise l'état moteur des presets Trend Mix actifs jusqu'à la veille s'il est en retard (`RainbowLiveResyncRunner`, sans run ni ordre) |
| `tradeio.execution.mode` | `DRY_RUN` | Mode global d'exécution `OFF\|DRY_RUN\|LIVE` ; `OFF` coupe le plan dry-run, `LIVE` exige `live-unlocked=true` et `TRADEIO_MASTER_KEY` (sinon échec au démarrage) |
| `tradeio.execution.live-unlocked` | `false` | Déverrouillage de `LIVE` (avec le mode) ; à laisser `false` hors exécution réelle |
| `TRADEIO_MASTER_KEY` (variable d'environnement) | – | Clé maître AES-256 (base64, 32 octets) chiffrant les clés API (TRADE `enc:v1:`, READ `encr:v1:`) ; jamais en base ni dans un fichier versionné |
| `tradeio.security.secrets-strict` | `true` | Sans `TRADEIO_MASTER_KEY`, refuse toute écriture de clé API (jamais en clair) et logue une erreur au démarrage ; `false` (tests) autorise l'écriture en clair |
| `tradeio.okx.read.*` / `tradeio.okx.trade.*` | – | `apiKey`, `secretKey`, `passphrase` OKX semés par `ApiCredentialInitializer` (TRADE chiffré, créé si absent) ; fichier de propriétés gitignoré |
| `tradeio.execution.plan-cron` | `-` (désactivé) | Cron (UTC) du plan d'ordres dry-run, cible `0 58 23 * * *` |
| `tradeio.execution.plan-ttl` | `PT5M` | Durée de vie d'un plan avant `EXPIRED` |
| `tradeio.execution.bulk.max-plans` | `10` | Taille maximale d'un lot d'actions groupées de la Console admin (lot synchrone ; à relever selon les durées mesurées) |
| `tradeio.execution.slippage-tolerance-pct` | `0.1` | Tolérance (%) appliquée au prix de référence pour le prix plafond des ordres limit IOC |
| `tradeio.execution.fee-test.warn-pct` / `red-pct` | `0.2` / `0.8` | Seuils Fee Test (coût total en %) |
| `tradeio.execution.forbidden-nodes` | devises fiat | Nœuds interdits dans un chemin (liste CSV) |
| `tradeio.execution.instrument-catalog.refresh-after` | `PT24H` | Âge maximal du catalogue d'instruments avant rafraîchissement |
| `spring.flyway.enabled` / `baseline-on-migrate` / `baseline-version` | `true` / `true` / `1` | Flyway actif (désactivé dans les tests) ; `spring.jpa.hibernate.ddl-auto=validate` en dev/prod — cf. [`flyway.md`](flyway.md) |
| Profil `recette` | – | Répétition de déploiement sur copie de prod (port 9004, exécution `OFF`, crons coupés) — cf. [`recette.md`](recette.md) |
| `tradeio.new-asset-proposal.enabled` | `true` (code `matchIfMissing` et `application.properties`) | Calcul D1b des propositions de taux d'un nouvel actif, automatique à l'accueil et via « Recalculer » ([`../architecture/15m-pipeline-nouvel-actif.md`](../architecture/15m-pipeline-nouvel-actif.md)). `false` dans les propriétés de test (modèle `template-application.properties` inclus) et dans le modèle de recette : aucun calcul réel. `application-prod.properties` (VPS) le fixe à `true` ; ne jamais le forcer à `false` sans décision de Clem. Le fichier réel de recette (VPS) doit contenir `false` |
| `tradeio.optimizer.enabled` | `false` | `true` ⇒ endpoints admin de l'optimiseur (`/api/admin/optimizer/runs`) et leurs beans ; sinon absents (404). Détail : [`../architecture/15-optimiseur.md`](../architecture/15-optimiseur.md) |
| `tradeio.optimizer.pool-size` / `result-ttl-minutes` | `2` / `30` | Pool d'évaluation dédié de l'optimiseur / durée de vie des résultats en mémoire |
| `telegram.enabled` | absent (canal Telegram désactivé) | Active la lib `telegram-bots-mvc` (long polling, pas d'URL publique). Si `true`, chaque bot déclaré doit avoir un token non vide (sinon démarrage refusé) |
| `telegram.bots[].id` / `.token` / `.polling-enabled` | — | Deux bots : `id=system` (alarmes Docteur aux admins liés) et `id=user` (événements du compte), `polling-enabled=true`. **Token = secret gitignoré** (`application-prod.properties`, jamais dans le repo ni les docs) ; **prod seulement** (un token = un seul poller : pas de token en dev / recette). Bot non déclaré ⇒ canal de ce bot désactivé proprement |
| `tradeio.telegram.system-bot-id` / `user-bot-id` | `system` / `user` | Identifiants des bots dans `telegram.bots[]` |
| `tradeio.telegram.app-url` | vide | URL publique de l'app, utilisée pour le lien du message (`<url>/app`, `<url>/admin#doctor`) ; vide ⇒ message sans lien |
| `tradeio.notifications.telegram.interval-ms` / `initial-delay-ms` | `30000` / `60000` | Cadence du job d'envoi des remises Telegram |
| `spring.mail.host` / `port` / `username` / `password` (+ `spring.mail.properties.mail.smtp.auth=true`, `...starttls.enable=true`) | absent (canal Mail désactivé) | Relais SMTP externe (prod : compte Gmail dédié, port 587, mot de passe d'application). **Secrets gitignorés** (`application-prod.properties`), jamais dans le repo ni les docs. Dev : définis, avec redirection. **Recette : ne pas définir** (aucun envoi). Changer de relais = changer ces propriétés |
| `tradeio.mail.from` / `from-name` | vide / `TradeIO` | Expéditeur (doit être l'adresse du compte SMTP pour Gmail). `from` vide ⇒ canal désactivé |
| `tradeio.mail.app-url` | vide | URL de l'app pour les liens des mails ; vide ⇒ mails sans lien ni désinscription, et **aucun lien de vérification d'adresse**. App derrière tunnel SSH : URL locale du tunnel |
| `tradeio.mail.unsubscribe-secret` | vide | Secret HMAC des liens de désinscription (**gitignoré**) ; vide ⇒ pas de lien de désinscription |
| `tradeio.mail.redirect-to` | vide | Boîte de test vers laquelle rediriger les e-mails ; activation par la case à cocher Admin (active par défaut si renseignée, WARN Docteur) |
| `tradeio.users.email.blocked-domains` | `example.com,example.org,localhost` | Domaines d'adresse refusés (sous-domaines compris) ; `tradeio.local` l'est toujours |
| `tradeio.notifications.recap-cron` | `0 */15 * * * *` (Europe/Paris) | Cron du `DailyRecapJob` (passage toutes les 15 min ; l'heure d'envoi est un réglage du user, 10:00 par défaut). `-` désactive (alors CRIT du Docteur : job attendu) |
| `tradeio.doctor.strategy-warn-after-days` | `3` | Jours pendant lesquels un défaut STRATEGY sur lien actif reste INFO avant WARN |
| `tradeio.notifications.mail.interval-ms` / `initial-delay-ms` | `30000` / `60000` | Cadence du job d'envoi des remises Mail |
| `tradeio.security.agent-api-key` | vide (filtre inactif) | Active l'authentification par clé API (`ROLE_API_AGENT`) |
| `tradeio.security.agent-api-key-admin` | `false` | Recette : la clé agent reçoit aussi `ROLE_ADMIN`, **uniquement** si le profil `recette` est actif (jamais en prod) ; cf. [`recette.md`](recette.md) |

Clé Twelve Data partagée entre poste de dev et prod (8 crédits/min, 6 par calcul DXY) : `application-dev.properties` décale `tradeio.macro.historization-cron` et `tradeio.macro.report-cron` pour ne pas tomber dans la même minute que la prod.

Cette liste n'est pas nécessairement exhaustive — construite à partir des classes lues dans ce lot (jobs, sécurité, LLM, ETF flow), pas d'une recherche exhaustive de tous les `@Value`/`@ConfigurationProperties` du projet.

## Logs

`application.properties` : libs (`org.springframework`, `org.apache`, `org.hibernate`, Hikari, Flyway) en `WARN` ; restent en `INFO` le port Tomcat (`TomcatWebServer`) et Flyway `DbValidate`/`DbMigrate` (lignes grepées par `tools/recette/`). Diagnostiquer une lib => remonter son logger localement.

## VPS : résolveur DNS

`/etc/resolv.conf` (fichier statique) : `1.1.1.1`, `9.9.9.9`, `options timeout:2 attempts:3` (retry avant le délai de 3 s de la sonde `INTERNET_ACCESS`, [`../architecture/12-doctor.md`](../architecture/12-doctor.md)). Version précédente : `/etc/resolv.conf.bak-20261203`.

Côté application : résolveur JDK et retry sur échec DNS, cf. [`../architecture/05-external-providers.md`](../architecture/05-external-providers.md) (Appels sortants).

## Initializers (`configuration/initializer/`)

Composants de démarrage (non détaillés fichier par fichier dans ce lot) : `ApiCredentialInitializer` (19,7 Ko — le plus volumineux, probable seeding des credentials providers), `AssetInitializer`, `ContentSourceInitializer` (sources de veille média), `RoleInitializer`, `TransactionSyncInitializer`, `UserInitializer`, `WalletInitializer`, `WebProviderInitializer`. À lire directement si un comportement précis de seeding au démarrage doit être documenté.
