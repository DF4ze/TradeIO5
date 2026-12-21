---
statut: courant
vérifié_le: 2026-12-19
modifié_le: 2026-12-21
empreinte: 873379913d
---
# Sécurité

Vérifié le : 2026-11-07 (`service/expert/ExpertAccessGuard`, `security/WebSecurityConfig`, `security/apikey/ApiKeyAuthFilter`, `security/jwt/*`, controllers, `service/connector/**`, `model/entity/exchange/ApiCredential`).

## Deux mécanismes d'authentification web, cumulables

1. **Cookie JWT** (`security/jwt/AuthTokenFilter` + `JwtUtils`) — utilisateur interactif, posé à `POST /api/auth/signinForm`, vérifié sur les requêtes suivantes.
2. **Clé API statique** (`security/apikey/ApiKeyAuthFilter`, header `X-Api-Key`) — pensé pour un agent machine-à-machine sans session interactive (ajouté le 2026-09-03). **Désactivé par défaut** : `tradeio.security.agent-api-key` vide/absent ⇒ le filtre ne fait rien. Un client authentifié par ce biais reçoit **uniquement** `ROLE_API_AGENT`, jamais `ROLE_ADMIN` — volontairement, pour ne pas exposer les endpoints de déclenchement (`orchestrate`/`snapshot`/`archive`) derrière une simple clé statique dans un header. Comparaison en temps constant (`MessageDigest.isEqual`). N'écrase jamais une authentification déjà présente dans le contexte (ex. cookie JWT valide prioritaire).

`ROLE_API_AGENT` donne accès uniquement aux deux endpoints de **lecture** (`GET /api/admin/decision/scenarios`, `/decisions`, via `@PreAuthorize("hasAnyRole('ADMIN','API_AGENT')")` posé à la méthode). Tous les autres endpoints admin restent `ROLE_ADMIN` strict.

## MCP : tokens par utilisateur

`security/mcp/McpSecurityConfig` : chaîne dédiée à `/mcp/**` (`@Order(1)`), autorité unique `MCP_ACCESS` (jamais les rôles web), 401 + `WWW-Authenticate: Bearer` sinon. Ni cookie JWT ni `X-Api-Key` n'y donnent accès (`AuthTokenFilter` et `ApiKeyAuthFilter` s'écartent de `/mcp`) ; hors `/mcp` le token n'est lu par personne.

- **Token** (`McpTokenService`, table `mcp_token`) : `tio_mcp_` + 32 octets aléatoires ; **seul le SHA-256 est stocké**, préfixe d'affichage, rendu une seule fois à la création, jamais journalisé. Expiration `tradeio.mcp.token-ttl-days` (90 j par défaut ; tokens antérieurs à V47 sans expiration) ; révocation manuelle possible. 10 actifs au plus par utilisateur.
- Relu à chaque requête avec son utilisateur : révocation et désactivation du compte immédiates. « Dernier usage » écrit au plus toutes les `tradeio.mcp.last-used-throttle-minutes` (défaut 15).
- API `/api/user/mcp-tokens` : ses propres tokens seulement (autre utilisateur ⇒ 404).

## Le filtre au niveau `SecurityFilterChain` est permissif — la vraie protection est au niveau méthode

`WebSecurityConfig#filterChain` contient :

```java
.authorizeHttpRequests()
.requestMatchers("/api/auth/**").permitAll()
.requestMatchers("/**").permitAll()
.anyRequest().authenticated()
```

`.requestMatchers("/**").permitAll()` matche déjà toutes les routes avant que `.anyRequest().authenticated()` ne s'applique — cette dernière ligne est donc **sans effet pratique** sur la chaîne de filtres HTTP. Ce n'est pas un correctif oublié : le code confirme lui-même cette lecture (javadoc de `CalibrationController`, qui s'appuie explicitement sur ce fait pour justifier l'absence de `@PreAuthorize` sur un endpoint public délibéré). **La protection réelle est assurée par `@EnableMethodSecurity(prePostEnabled = true)` + les annotations `@PreAuthorize` posées sur chaque contrôleur/méthode** — pas par la chaîne de filtres URL. Un nouveau contrôleur sans `@PreAuthorize` est de facto public, quel que soit son chemin.

## Session

**Cookie JWT glissant** : durée `bezkoder.app.jwtExpirationMs` (prod 2 h, dev 24 h) ; `AuthTokenFilter` réémet le cookie quand il reste moins de `tradeio.auth.jwt-renew-threshold-hours` (prod 2 = à chaque requête, défaut 12) de validité => en prod, déconnexion après 2 h d'inactivité. Les pollers du front (kill switch, compteurs d'alarmes et de notifications) envoient `X-Tio-Background` et ne prolongent pas la session : tout nouveau poller doit l'envoyer. Un nom de cookie par environnement (`bezkoder.app.jwtCookieName` : `tradeio`, `tradeio_dev`, `tradeio_recette`), les cookies n'étant pas isolés par port. Signature invalide ou token expiré : log **DEBUG**. Session absente/expirée : `AuthEntryPointJwt` redirige vers `/login` et logge en **DEBUG** (pas ERROR, pour ne pas ouvrir l'alarme Docteur `LOG_ERRORS`).

`SessionCreationPolicy.STATELESS` — pas de session serveur, tout repose sur le cookie JWT ou la clé API à chaque requête. CSRF désactivé (cohérent avec l'authentification par cookie JWT + API key plutôt que par session/formulaire classique).

## Compte désactivé

`users.enabled=false` ⇒ connexion refusée (`UserDetailsImpl#isEnabled`) et JWT déjà émis ignorés (`AuthTokenFilter`).

## Rôles

`ROLE_USER` / `ROLE_MODERATOR` / `ROLE_ADMIN` (Spring Security classique, `Role`/`RoleRepository`), plus `ROLE_API_AGENT` (jamais persisté en base, attribué uniquement par `ApiKeyAuthFilter` à la volée).

## Clés d'exchange

Lecture seule, TRADE, génération de paires : [`07a-security-cles.md`](07a-security-cles.md).

## Adresse e-mail et vérification

Package `service/user/email`. État sur `users` : `email` (≤ 254, unique), `email_verified`, `email_verified_at`. Affichage (`EmailState`) : `PLACEHOLDER` (`@tradeio.local`, comptes antérieurs : `email_verified` vrai sans date, jamais distribuable), `UNVERIFIED`, `VERIFIED`.

- **Règles** (`EmailPolicy`, source unique) : trim + minuscules, format, ≤ 254, unicité insensible à la casse, domaines interdits `tradeio.users.email.blocked-domains` (sous-domaines compris ; `tradeio.local` toujours).
- **Saisie** : obligatoire à la création par l'admin et à l'inscription publique (message unique « identifiant ou e-mail indisponible » ; connexion permise avant vérification). Modification par l'admin (son compte compris, jamais `System`, seul compte portant `ROLE_SYS`) : repasse « non vérifié », révoque les liens, envoie le nouveau. Lecture seule pour l'utilisateur, qui peut seulement se renvoyer le lien.
- **Jeton** (`EmailVerificationService`, table `email_verification_token`) : 32 octets aléatoires base64url, **seul le SHA-256 est stocké**, jamais journalisé ; usage unique (consommation atomique), TTL 72 h, un seul actif par user, valable pour la seule adresse visée. Purge par `JobRunPurgeJob`.
- **Temporisation** : aucune pour l'admin (renvoi, changement, création). Renvoi par le user (`POST /api/user/mail/verification`) selon les liens émis en 24 h glissantes (toutes origines, en base) : 0 ⇒ immédiat, 1 ⇒ 5 min après, 2 ⇒ 30 min après, 3 et plus ⇒ jusqu'à repasser sous 3 (`LinkThrottle`). Envoi en échec : jeton supprimé (non compté), liens antérieurs conservés, pause d'1 min pour le user (en mémoire) et message « erreur technique ».
- **Envoi** : direct par `MailGateway` (hors Notification / Delivery, pour ne jamais conserver le jeton en clair), après commit ; issue `LinkSendStatus` rendue à l'appelant ; un échec n'annule ni la création ni la modification. Redirection de test appliquée si active ([`16-notifications.md`](16-notifications.md)).
- **Page publique** `/verify-email?token=` (`VerifyEmailController`, gabarit `verify-email.html`) : GET = bouton de confirmation (un scanner de liens ne valide rien), POST = consommation ; échec indifférencié « lien invalide ou expiré », aucune adresse affichée ; `Cache-Control: no-store`, `Referrer-Policy: no-referrer`. Le lien utilise `tradeio.mail.app-url` : derrière le tunnel SSH, il ne s'ouvre que tunnel ouvert.
- **Audit** : `admin_action_log`, `USER_EMAIL` (cible `user:<login>`), `MAIL_REDIRECT`.

## Mot de passe

Package `service/user/password`. Écriture par `PasswordService` seul (changement et réinitialisation) : BCrypt, `users.password_changed_at`, révocation des liens en cours. Règles (`PasswordPolicy`) : 8 caractères minimum, 72 octets maximum, confirmation. La création par l'admin (mot de passe généré) et l'inscription publique (6 à 40) ne passent pas par ces règles.

- **Changement** (`POST /api/user/password`) : mot de passe actuel exigé, nouveau différent ; la session en cours reçoit un nouveau cookie.
- **Mot de passe oublié** (`PasswordResetService`) : demande par **adresse e-mail** depuis `/forgot-password` (lien sur `/login`), ou depuis Réglages utilisateur vers sa propre adresse. La demande publique est traitée hors du thread HTTP (file bornée) et sa réponse est identique que le compte existe ou non. Éligibles : compte activé, hors `System`, adresse distribuable (`EmailPolicy`), vérifiée ou non ; la consommation du lien vérifie l'adresse.
- **Jeton** (table `password_reset_token`) : mêmes principes que la vérification d'adresse (haché `LinkTokens`, usage unique, un seul actif, valable pour la seule adresse visée), TTL 1 h, temporisation `LinkThrottle` (5 min, 30 min, 3 par 24 h). Envoi direct par `MailGateway`, redirection de test appliquée si active ; envoi en échec ⇒ jeton supprimé. Purge par `JobRunPurgeJob`.
- **Page** `/reset-password?token=` : le GET ne consomme rien ; mot de passe refusé ⇒ lien toujours valable ; mêmes en-têtes que `/verify-email`.
- **Sessions** : `AuthTokenFilter` refuse tout JWT émis avant `password_changed_at` (précision à la seconde).
- Le lien utilise `tradeio.mail.app-url` : derrière le tunnel SSH, il ne s'ouvre que tunnel ouvert. Changer le mot de passe ne touche pas à l'accès VPS.

## Infrastructure VPS

Vérifié le 2026-12-19 (lecture seule du VPS puis correctif MariaDB). Plan de durcissement restant : [`../known-gaps/securite-plan-durcissement.md`](../known-gaps/securite-plan-durcissement.md).

- **MariaDB** : `mariadb.socket` (socket activation systemd) surcharge `bind-address`. Drop-in `/etc/systemd/system/mariadb.socket.d/override.conf` : `ListenStream=` remis à zéro puis `@mariadb`, `/run/mysqld/mysqld.sock`, `127.0.0.1:3306`. Le port 3306 n'écoute plus que sur le loopback (test refusé sur l'IP publique). L'accès de Clem à la base passe par le tunnel SSH.
- **Compte applicatif** : TradeIO se connecte avec `klm31` (compte en hôte `%`, joignable seulement en local depuis le correctif). Il faut le conserver ; le restreindre à `localhost` est possible au prochain redémarrage de l'app.
- **Dépendance systemd** : `tradeio.service` a `Requires=mariadb.service` ; arrêter ou redémarrer `mariadb` arrête TradeIO, qu'il faut alors relancer (démarrage ≈ 3 min avant l'écoute du port 9003).
- **Pare-feu** : `ufw` actif et activé au démarrage. `deny incoming` par défaut ; autorisés : 22/tcp, interface `tailscale0`, bridges Docker `br-b73141905ffb` et `docker0` (DNS du conteneur `gluetun`), 41641/udp. `DEFAULT_FORWARD_POLICY=ACCEPT` (ne pas casser Docker). Sauvegarde des règles d'avant : `/root/iptables-avant-ufw-20261219.txt`. Retour arrière : `ufw disable`. VPS en LXC, nftables fonctionnel.
- **Comptes / services** : `oklmoklm` (site ISPConfig) verrouillé (`usermod -L`) ; `avahi-daemon` désactivé (plus d'UDP 5353). Session web : 2 h d'inactivité dans le fichier prod externe (sauvegarde `/root/application-prod.avant-session2h-20261219`).
- **App** : fichier externe `/home/oklm/TradeIO/application-prod.properties` prioritaire (`server.port=9003`, `server.address=127.0.0.1`) ; accès par tunnel SSH. Le fichier prod embarqué du repo (gitignoré) est aligné : `server.port=9003`, `server.address=127.0.0.1`, statiques du classpath seuls.

## Durcissement code (palier B et C)

Déployé le 2026-12-19 (reste à faire : [`securite-plan-durcissement`](../known-gaps/securite-plan-durcissement.md)). Le secret est dans `/etc/tradeio/tradeio.env` (640 `root:oklm`) ; la recette a le sien dans son `application-recette.properties`.

- **JWT** : clé HS512 lue dans `tradeio.jwt.secret` (variable `TRADEIO_JWT_SECRET`), ≥ 64 octets exigés en prod (échec au démarrage sinon) ; en dev un secret court est dérivé par SHA-512.
- **Cookie** : `path=/` partout (émission et effacement), `SameSite=Strict`, `Secure` via `tradeio.cookie.secure`, durée = `jwtExpirationMs`.
- **Révocation** : la déconnexion fixe `users.sessions_valid_after` ; les JWT émis avant ce repère ou avant `password_changed_at` sont refusés (`AuthTokenFilter#isOutdated`), sur tous les appareils.
- **Tokens MCP** : expiration `mcp_token.expires_at` (`tradeio.mcp.token-ttl-days`, 90 j par défaut) ; les tokens antérieurs à V47 n'expirent pas.
- **Contrôleurs** : `ControllerPreAuthorizeArchitectureTest` impose `@PreAuthorize` (classe ou méthode) sauf liste blanche publique. `CalibrationController` : hors prod.
- **CORS** : plus de `*` ; mêmes origines seulement.
- **En-têtes** : `X-Frame-Options DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, CSP en rapport seul.
- **Connexion** : `LoginAttemptService` (en mémoire) : 5 échecs/15 min par compte, 30 par IP (tunnel = 127.0.0.1 partagé) ; réponse identique ; journal `SECURITY_AUDIT`. Même limiteur pour les jetons MCP invalides (429). `SecurityAlertPublisher` notifie les admins (flux ADMIN, canaux selon leurs réglages dont Telegram) au verrouillage d'un compte ou d'une IP, une fois par sujet et par heure. Plafonds de débit par utilisateur (`RateLimitConfig`, 429) : simulations 30/min, optimiseur 10/min ; MCP 120/min avec journal `SECURITY_AUDIT MCP usage`.

## Accès VPS des amis (tunnel SSH)

`SshAccessService` (`service/ssh/`) gère le cycle de vie utilisateur + compte Linux `tio_<username>` ; décisions : [`../decisions/acces-amis-tunnel-ssh.md`](../decisions/acces-amis-tunnel-ssh.md), prérequis VPS et test : [`../operations/acces-amis-ssh.md`](../operations/acces-amis-ssh.md).

- **Provisioner** : interface `SshAccessProvisioner` ; `ShellSshAccessProvisioner` (`tradeio.ssh.enabled=true`) appelle `sudo -n /usr/local/sbin/tradeio-user <cmd>` par `ProcessBuilder` en tableau d'arguments (jamais de shell), chemin absolu, timeout, sortie `ERREUR:` ⇒ exception métier ; `NoopSshAccessProvisioner` (défaut, dev/test) : état en mémoire, aucun sudo. Conflit (`add` sur compte existant) et compte inconnu sont détectés par un `list` préalable ; `del` d'un compte inconnu est un no-op.
- **Validation avant appel** (`SshInputValidator`) : login `^[A-Za-z][A-Za-z0-9]{2,20}$` (username TradeIO borné à 20 ; compte VPS = login en minuscules, unicité insensible à la casse), clé `ssh-ed25519` une ligne. Les options de clé (`restrict`, `permitopen`) sont injectées par le helper, jamais par l'app.
- **État** : `users.ssh_status` (`NONE`, `PENDING_KEY`, `ACTIVE`, `DISABLED`, `ERROR`), `ssh_message`, `ssh_updated_at`.
- **Ordre** : création = app puis VPS ; désactivation/suppression = VPS d'abord. Échec VPS ⇒ `ERROR` + message, app cohérente (désactivation appliquée) ; suppression : rien n'est supprimé. « Réessayer » = `sync` (aligne le VPS sur l'état applicatif).
- **Garde-fous** : `ROLE_ADMIN` strict (`AdminUserAccessController`), le compte créé est toujours `ROLE_USER`, refus sur son propre compte et sur `System`. Pas de CSRF (inchangé : cookie JWT). Le mot de passe généré n'est renvoyé qu'à la création ; aucun secret au journal.
- **Audit** : `admin_action_log`, action `SSH_ACCESS`, cible `user:<login>` (événements CREATE, ADD, ENABLE, DISABLE, DELETE, SYNC, RECONCILE ; la clé publique peut figurer au payload).
- **Inscription publique** : fermée par défaut (`tradeio.signup.enabled`) : `/register` redirige vers `/login`, `POST /api/auth/signupForm` ne crée rien, liens masqués.

## Accès propriétaire (Rainbow live)

`RainbowLiveController` (`/api/rainbow-live`) : `@PreAuthorize("isAuthenticated()")` au niveau classe (test `RainbowLiveControllerSecurityTest`, qui active réellement la sécurité par méthode), pas de `ROLE_API_AGENT`. Isolation par propriétaire : un preset d'un autre utilisateur est indiscernable d'un preset inexistant (404, pas de fuite d'existence).

## Espace Expert (`/api/expert/**`)

`ExpertAccessGuard#require` en tête de chaque endpoint : authentifié + `displayMode` EXPERT (ADMIN compris), sinon 403 `EXPERT_MODE_REQUIRED` ; `@PreAuthorize("isAuthenticated()")` au niveau classe. Preset ou simulation d'un autre utilisateur ⇒ 404. Preset SYSTEM : modification réservée à `ROLE_ADMIN`, tracée dans `admin_action_log` (`AdminAction.PRESET`). Simulation bornée (une active par utilisateur, débit limité) : [`13-espace-expert.md`](13-espace-expert.md).
