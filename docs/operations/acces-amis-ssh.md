---
statut: courant
sujet: accès des amis via tunnel SSH, prérequis VPS et test réel
modifié_le: 2026-12-16
empreinte: f5625a18a6
---
# Accès des amis : prérequis VPS et test réel

Décisions : [`../decisions/acces-amis-tunnel-ssh.md`](../decisions/acces-amis-tunnel-ssh.md). Endpoints : [`../api/rest-endpoints.md`](../api/rest-endpoints.md).

## Prérequis (VPS, root)

1. Infra déjà en place : sshd (bloc `Match Group tradeio-tunnel`), helper `/usr/local/sbin/tradeio-user` (hors périmètre de l'app).
2. Règle sudoers limitée à ce script (validée par `visudo -cf`) :
   `oklm ALL=(root) NOPASSWD: /usr/local/sbin/tradeio-user` dans `/etc/sudoers.d/tradeio-user` (0440).
   Contrôle : `sudo -u oklm sudo -n /usr/local/sbin/tradeio-user list` ne demande pas de mot de passe.
3. Scripts client : contenu de [`tools/ssh-client/`](../../tools/ssh-client/LISEZ-MOI.txt) déposé tel quel (sous-dossier `app/` compris) dans `tradeio.ssh.client-dir` ; mise à jour = nouveau dépôt de fichiers, sans redéployer le jar. Le zip place `tradeio.conf` dans `app/`.
   - Racine : `TradeIO.bat` (Windows), `TradeIO-Mac-Linux.sh`, `LISEZ-MOI.txt`.
   - Le 1er lancement copie `app/` dans `~/.tradeio/app` et crée un lanceur à l'icône TradeIO (raccourci Bureau Windows, `.desktop` Linux, `TradeIO.app` macOS) ; le zip peut ensuite être supprimé. macOS non testé.
4. Propriétés `tradeio.ssh.*` décommentées dans `application-prod.properties` (cf. [`configuration.md`](configuration.md)), puis redémarrage. `spring.jpa.hibernate.ddl-auto=validate`.
5. Migration `V2__user_ssh_access.sql` : recette puis prod ([`flyway.md`](flyway.md), [`recette.md`](recette.md)).

Risque assumé : une compromission de l'app permet de créer des comptes tunnel (impact limité : forward vers 9003 uniquement).

## Test réel

1. Onglet Utilisateurs de `/admin` : créer un utilisateur de test avec « Donner l'accès VPS » ; noter le mot de passe affiché.
2. Télécharger le « Package client », l'extraire et lancer `TradeIO.bat` côté ami : icône créée, clé publique affichée.
3. « Coller la clé » : statut `ACTIVE` ; `tradeio-user list` sur le VPS montre `tio_<login>  never`.
4. Lancer l'icône TradeIO : tunnel + `http://127.0.0.1:9003/` ; connexion avec le mot de passe généré.
5. « Désactiver » : le tunnel est refusé, `list` montre une date d'expiration passée ; « Activer » : rétabli.
6. « Réconcilier avec le VPS » : aucun écart. « Retirer » : `list` ne contient plus le compte, l'utilisateur est désactivé.
7. Panne simulée (retirer la règle sudoers) : un `Désactiver` donne le statut `ERROR` + message ; après correction, « Réessayer ».

Changer le port de TradeIO impose de mettre à jour `PermitOpen` (sshd), `TARGET` dans `tradeio-user` et `tradeio.ssh.remote`.
