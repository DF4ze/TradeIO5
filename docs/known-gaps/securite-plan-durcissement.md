---
statut: gap
sujet: Plan de durcissement sécurité (actions ordonnées gain / effort), préalable à toute ouverture Internet
modifié_le: 2026-12-19
empreinte: 92348713aa
---
# Sécurité — plan de durcissement

Origine : [`etude-exposition-internet`](../etudes/etude-exposition-internet.md) (constats R1-R15, options). Remarques d'audit : [`remarques-audit`](../securite/remarques-audit.md). État décrit : [`07-security`](../architecture/07-security.md). Une action faite est **supprimée** de cette liste (et décrite dans `07-security`).

Ordre : de la plus simple / plus sécurisante à la plus complexe / moins sécurisante. Effort : S < 1 h, M < 1 j, L > 1 j. Les paliers A à C valent même sans ouverture Internet.

## Palier A — infra VPS, sans code
Analyse du 2026-12-19 (lecture seule du VPS). Seule action restante : 3. Faits (MariaDB loopback, `ufw`, fichier prod embarqué, `oklmoklm` verrouillé, `avahi` désactivé) : [`07-security`](../architecture/07-security.md#infrastructure-vps).

| # | Action | Effort | Gain | Réf. |
|---|---|---|---|---|
| 3 | SSH par clé seule (`PasswordAuthentication no`) après migration de la gateway | S-M | haut | |

### 3. SSH par clé seule
- **État** : `PasswordAuthentication yes` en global (le bloc `Match Group tradeio-tunnel` force la clé pour les amis) ; `PermitRootLogin no`, `MaxAuthTries 6`. Connexions acceptées (logs conservés) : **93 par mot de passe pour `oklm`**, 1 par clé pour `oklm`, 10 par clé pour `tio_max`. Le mot de passe sert donc à un usage courant, très probablement la gateway SSH (`execCommand`, `sudo -S` avec mot de passe).
- **Bloquant** : passer `PasswordAuthentication no` coupe la gateway tant qu'elle n'utilise pas une clé. Prérequis : configurer la gateway avec une clé (2 clés autorisées existent pour `oklm`), vérifier qu'une connexion par clé fonctionne, puis changer.
- **Changement** : `/etc/ssh/sshd_config.d/` : `PasswordAuthentication no`, `AuthenticationMethods publickey` hors tunnel, `MaxAuthTries 3` ; `sshd -t` puis rechargement ; garder une session ouverte pendant le test.
- **Retour arrière** : session root ouverte (console du fournisseur en secours).

## Palier B — suites du déploiement du 2026-12-19
Palier B et part du palier C déployés (V47, `TRADEIO_JWT_SECRET` dans `/etc/tradeio/tradeio.env`). Description : [`07-security`](../architecture/07-security.md#durcissement-code-palier-b-et-c). Reste :
1. Vérifier au navigateur les pages sous CSP en rapport seul (`Content-Security-Policy-Report-Only`), puis passer la CSP en blocage.
2. `tradeio.cookie.secure=true` seulement derrière HTTPS (inutile via le tunnel SSH).
3. `CalibrationController` absent en prod (`@Profile("!prod")`) : à rouvrir si `zone_view_v2.html` doit viser la prod.

## Palier C — reste à faire
Déployé : limite de connexions, journal `SECURITY_AUDIT`, révocation, expiration MCP. Codé, **à déployer** : alerte admin au verrouillage, plafonds de débit (simulations 30/min, optimiseur 10/min, MCP 120/min par utilisateur, 429 au-delà), journal d'usage MCP. Config VPS déjà posée, active au prochain redémarrage : session 2 h (`jwtExpirationMs=7200000`, `jwt-renew-threshold-hours=1`).

| # | Action | Effort | Gain | Blocage |
|---|---|---|---|---|
| 11b | Alerte admin sur connexion depuis une nouvelle IP | M | faible tant que l'accès passe par le tunnel (IP = 127.0.0.1) | migration (`users.last_login_ip`) |
| 16 | MFA TOTP : admin d'abord, puis tout user avant l'exécution réelle | L | haut | reporté par Clem |

## Palier D — seulement si ouverture
| # | Action | Effort | Gain | Réf. |
|---|---|---|---|---|
| 17 | Option B : VPN Tailscale pour les amis (remplace le tunnel SSH) | M | bon, sans exposition | |
| 18 | Scan de dépendances + test ZAP / pentest | M | moyen | |
| 19 | Plafond d'ordres journalier + arrêt sur anomalie | M | haut (limite la perte) | |
| 20 | Option C : reverse proxy TLS, HSTS, `/admin` et `/mcp` privés | L | requis pour ouvrir | R3 |
| 21 | Séparer le moteur d'exécution (clés Trade, clé maître) du front exposé | L | haut | R13 |
| 22 | OAuth pour le MCP (agents cloud) | L | moyen | R9 |
| 23 | Volet légal : RGPD, MiCA / AMF, conditions YouTube ([étude](../etudes/etude-exposition-internet.md#7-volet-légal-et-exploitation-hors-technique)) | L | hors technique | R14 |

Décisions de Clem attendues (cible VPN ou proxy public, public visé, périmètre MFA, séparation du moteur) : étude §9.
