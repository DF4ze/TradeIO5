---
statut: journal
sujet: Étude de risque — exposer TradeIO directement sur Internet
modifié_le: 2026-12-19
empreinte: cfa606e0b2
---
# Étude de risque — exposition directe sur Internet

Date : 2026-12-18. Périmètre : lecture de code + lecture seule du VPS (aucun scan externe, rien d'exploité). Suite du TODO « ouverture sur Internet » de [`etudes-a-mener`](../known-gaps/etudes-a-mener.md) §5. Décision actuelle (tunnel SSH, inscription fermée) inchangée : [`acces-amis-tunnel-ssh`](../decisions/acces-amis-tunnel-ssh.md). État sécurité : [`07-security`](../architecture/07-security.md). Remarques d'audit : [`remarques-audit`](../securite/remarques-audit.md).

## 1. Verdict

**Exposition en l'état : risque CRITIQUE — à ne pas faire.** Trois bloquants (secret JWT, absence de frein au brute-force, absence de TLS/pare-feu), et l'enjeu est élevé : la prod est en `LIVE` avec clés Trade (ordres réels) et clés Read de tous les utilisateurs.
Après les mesures P0 + P1 (§6) : risque **moyen**, acceptable pour des amis ; ouverture au « public » conditionnée au volet légal (§7).

## 2. Situation actuelle (vérifiée)

| Point | Constat |
|---|---|
| Écoute app | `127.0.0.1:9003` uniquement (HTTP, pas de TLS, pas de reverse proxy) ; accès par tunnel SSH |
| Mode | prod `LIVE`, `live-unlocked=true` : ordres réels spot (clés sans Withdraw) |
| Inscription | fermée (`tradeio.signup.enabled=false`) ; rôles postés ignorés (A1 corrigé) |
| VPS | `ufw` inactif, aucune règle nft sur `input` (policy accept) ; fail2ban actif sur sshd (≈ 200 000 paquets vers le port 22 : scans déjà permanents) ; `PermitRootLogin no` ; mises à jour auto actives |
| MariaDB | **écoute `*:3306`** : le `mariadb.socket` systemd (`ListenStream=3306`) contourne `bind-address=127.0.0.1` ; port joignable sur l'IP publique ; comptes SQL dont un en hôte `%` ⇒ base de prod potentiellement joignable d'Internet **dès aujourd'hui** |
| Autres services | ISPConfig, Tor, Tailscale (interface présente), conteneurs en loopback |
| `application-prod.properties` | le fichier externe du VPS prime (`server.port=9003`, `server.address=127.0.0.1`) ; le fichier embarqué garde `server.port=443` et un dossier statique externe, sans effet en prod ([plan](../known-gaps/securite-plan-durcissement.md#6-fichier-prod-embarqué-repo-gitignoré)) |

## 3. Actifs à protéger

1. Clés d'exchange (Trade + Read) de tous les users, chiffrées AES-256-GCM ; clé maître `TRADEIO_MASTER_KEY` dans l'environnement du processus (un accès mémoire / RCE donne tout).
2. Capacité d'ordres réels (kill switch, `run`, plans) : perte financière directe.
3. Données de patrimoine (soldes, transactions, PnL) et données personnelles (e-mail, Telegram).
4. Base MariaDB, jetons SMTP / Telegram / LLM (coût OpenRouter), VPS lui-même.

## 4. Menaces (acteurs)

- Bots opportunistes : certain (scan, credential stuffing, fuzzing de chemins) dès l'ouverture d'un port.
- Attaquant ciblé « crypto » : réaliste, l'app est identifiable (page de login, mentions légales).
- Ami / utilisateur malveillant ou compte compromis (phishing) : isolation entre users à tenir.
- Chaîne d'approvisionnement (dépendances Java, JJWT ancien) et fuite de secrets.

## 5. Constats et scénarios (classés)

| # | Gravité | Constat (code/infra) | Scénario |
|---|---|---|---|
| R1 | **C** | Secret JWT de 17 caractères, identique dev/prod, HS512 ; le jeton ne contient que le login | Casser le secret hors ligne depuis un cookie observé, forger un jeton `admin` ⇒ ADMIN : kill switch, `run`, saisie de clés, création de comptes SSH |
| R2 | **C** | Aucune limite de tentatives de connexion (fail2ban ne couvre que sshd) ; mot de passe d'inscription 6 caractères | Credential stuffing / brute-force du login, sans alerte |
| R3 | **C** | Pas de TLS, cookie sans `Secure`, aucun HSTS, pas de reverse proxy ; pare-feu inactif | Vol de cookie / mot de passe en clair sur le réseau ; services annexes exposés |
| R4 | **C** | MariaDB à l'écoute sur toutes les interfaces, compte en hôte `%` | Brute-force SQL ⇒ lecture des hachés, des clés chiffrées, des données ; **à traiter même sans exposition de l'app** |
| R5 | H | Filtre HTTP `permitAll` sur `/**` : seul `@PreAuthorize` protège ; un contrôleur oublié est public (`CalibrationController` l'est volontairement, noté « à revoir si exposé ») | Fuite ou action non authentifiée après un ajout d'endpoint |
| R6 | H | CSRF désactivé, CORS `*` sur `AuthController`, `MainController`, `CalibrationController`, cookie `SameSite=Lax` | Actions admin/LIVE déclenchées depuis un site tiers pendant une session ouverte (réduit par Lax, pas supprimé) |
| R7 | H | Session 24 h glissante, déconnexion sans révocation | Cookie volé valable jusqu'à 24 h, même après logout |
| R8 | H | Aucun en-tête de sécurité (CSP, X-Frame-Options, nosniff) ; page `/admin` charge jQuery et polices depuis des CDN tiers | Clickjacking, XSS tiers sur une page à actions sensibles |
| R9 | H | `/mcp` : token Bearer sans expiration ni limite de débit ; données patrimoniales en lecture | Token fuité (agent cloud) ⇒ fuite de données ; abus de débit |
| R10 | B | Le fichier prod embarqué déclare `static-locations=file:/home/oklm/courses/files` ; sans effet en prod (le fichier externe le remplace) | Piège si le fichier externe disparaît |
| R11 | M | Pas de plafond de débit sur endpoints coûteux (simulations Expert, optimiseur, LLM) | Déni de service, facture OpenRouter, VPS unique |
| R12 | M | Pas de MFA ; admin = même surface que les users | Un seul mot de passe admin faible ⇒ ordres réels |
| R13 | M | Rayon d'explosion : front web, moteur d'exécution, clé maître et DB dans un seul processus | Une RCE dans l'app ⇒ clés Trade déchiffrables |
| R14 | M | Enumération de comptes (inscription, reset), phishing via liens de mail (liens actuels en `localhost`, donc à reconfigurer) | Ciblage des utilisateurs |
| R15 | B | Journalisation sécurité partielle (connexions et actions user non auditées), logs d'échec de login détaillés | Détection tardive |

Atténuants déjà en place : clés Trade sans Withdraw et IP allowlistée côté exchange, chiffrement au repos, BCrypt, tokens MCP hachés, isolation par propriétaire (404 uniforme), journal `admin_action_log`, kill switch et verrous `LIVE`, MCP en lecture seule, SSH durci (pas de root).

## 6. Mesures

Plan ordonné gain / effort et suivi : [`securite-plan-durcissement`](../known-gaps/securite-plan-durcissement.md).

**P0 — bloquantes (avant toute ouverture, R4 dès maintenant)**
1. Pare-feu : `ufw` default deny, autoriser 22 (et Tailscale) ; fermer 3306 (écouter en loopback, supprimer le compte `%`) ; vérifier de l'extérieur (scan du VPS depuis un autre hôte) ; confirmer `PasswordAuthentication no`.
2. Secret JWT ≥ 64 octets aléatoires, distinct par environnement, hors fichiers (variable d'environnement) ; migrer JJWT vers l'API à clé typée ; la rotation déconnecte tout le monde.
3. Login : limitation par IP et par compte (délai croissant / verrouillage), réponse uniforme, alarme Docteur sur échecs répétés.
4. TLS devant l'app (Caddy ou nginx, certificat automatique), l'app reste en loopback ; `server.forward-headers-strategy`, HSTS ; cookie `Secure`, `SameSite=Strict`, chemin unique.
5. MFA TOTP obligatoire pour l'admin, et pour tout user avant d'activer l'exécution réelle.
6. Retrouver la surcharge `server.port` et retirer `server.port=443` du fichier.

**P1 — avant d'inviter des amis hors tunnel**
7. Session courte (1–2 h) + révocation réelle (réutiliser `password_changed_at` / compteur de version de jeton) ; logout qui invalide.
8. CSRF activé (ou contrôle strict `Origin`) ; CORS restreint ; en-têtes (CSP sans CDN tiers, `X-Frame-Options`, `nosniff`, `Referrer-Policy`).
9. Séparer les surfaces : `/admin`, `/api/admin/**` et `/mcp` restent derrière tunnel/VPN (ou Cloudflare Access / allowlist IP) ; seul `/app` + login publics.
10. Test d'architecture : tout contrôleur a `@PreAuthorize` ou figure sur une liste blanche explicite (R5) ; revue de `CalibrationController` et du dossier statique externe (R10).
11. MCP : tokens avec expiration, limite de débit, journal d'usage, puis OAuth pour agents cloud.
12. Limitation de débit globale (proxy + app), plafonds par user sur simulations/optimiseur/LLM.
13. Journal d'audit étendu (connexions, échecs, nouvel appareil/IP admin) + alerte Telegram admin.

**P2 — durcissement**
14. Séparer le moteur d'exécution (clés Trade, clé maître) du front exposé : processus ou hôte distinct, non joignable depuis Internet.
15. Plafond d'ordres journalier par user et arrêt automatique sur anomalie ; WebAuthn ; scan de dépendances (OWASP dependency-check) ; test ZAP/pentest avant ouverture ; sauvegardes segmentées ([`sauvegarde DB`](../securite/remarques-audit.md)).

## 7. Volet légal et exploitation (hors technique)

Ouvrir au public change de nature : RGPD (base légale, conservation, droit à l'effacement, mentions légales avec coordonnées réelles de l'éditeur), cadre financier si commission de performance (MiCA/AMF, cf. [`etude-monetisation`](etude-monetisation.md)), conditions YouTube pour la veille, fiscalité FR. Tenue : supervision 24/7, procédure d'incident (révocation de clés, kill switch global), assurance.

## 8. Options

| Option | Exposition | Effort | Risque résiduel |
|---|---|---|---|
| A. Tunnel SSH (actuel) | aucune app | nul | faible ; contrainte d'usage |
| B. VPN maillé (Tailscale déjà présent sur le VPS) : amis sur le réseau privé | aucune app publique | S | faible ; plus simple que le tunnel |
| C. Reverse proxy public, `/admin` + `/mcp` privés, P0 + P1 | `/app` seule | M à L | moyen |
| D. Tout public, y compris admin et MCP | totale | L + légal | élevé : déconseillé |

**Recommandation** : B à court terme (supprime la contrainte du tunnel sans rien ouvrir), C seulement après P0 + P1 et un test d'intrusion ; jamais D. Dans tous les cas, **P0-1 (3306) est à faire immédiatement**, indépendamment de ce choix.

## 9. Décisions attendues de Clem

- B (VPN) ou C (proxy public) comme cible ?
- Public visé : amis seulement ou ouverture large (déclenche §7) ?
- MFA obligatoire pour tous ou seulement admin + exécution réelle ?
- Séparer le moteur d'exécution du front (P2-14) avant l'ouverture ?
