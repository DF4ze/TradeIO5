---
statut: archivé
sujet: Étude — Notifications : digest au réveil (heures calmes) et fuseau par user
archivé_le: 2026-12-04
raison: Décision reprise dans architecture/16-notifications.md et decisions/notifications.md
modifié_le: 2026-12-04
empreinte: 5560d3b52d
---
# Étude — Notifications : digest au réveil et fuseau par user

> ⚠ **ARCHIVÉ le 2026-12-04** — Décision reprise dans architecture/16-notifications.md et decisions/notifications.md. Ne jamais lire comme référence de l'état courant.

Avant code. Départ : [`../architecture/16-notifications.md`](../../architecture/16-notifications.md), [`../decisions/notifications.md`](../../decisions/notifications.md), TODO de [`../known-gaps/notifications.md`](../../known-gaps/notifications.md).

## 1. Digest
- **Groupe** : remises `PENDING` dues avec `defer_until` non nul, par `(canal, destinataire, bot)`. Telegram : bot = flux (2 chats distincts). Mail : un seul digest par user, flux USER et ADMIN en deux sections.
- **Pas de modèle nouveau** : ni table ni id de digest. Chaque remise garde sa ligne (`status`, `attempts`, `sent_at`, `error`).
- **Déclencheur** : les jobs 30 s existants ; aucun job « réveil ».
- **Passe** : (a) remises différées dues, chargées sans limite de lignes, 20 groupes max ; (b) remises non différées, inchangé (lots de 20). `findDue` est scindé : un groupe n'est jamais coupé par le lot.
- **Au réveil** : notification clôturée / périmée => `SKIPPED`, hors décompte. Éligibilité revérifiée (type décoché ou désinscription pendant la nuit => `SKIPPED`). Reste 0 => rien ; 1 => message unitaire actuel ; >= 2 => digest.
- **Contenu** (minimal, mêmes règles) : nombre total ; une ligne par type (`achat du jour bloqué ×2 (BTC, ETH)`, 5 actifs max puis `+n`) ; récap quotidien différé repris en bloc avec son texte (sans montant) ; icône = gravité max ; lien `/app?notifications=1` (ouvre le panneau, petit ajout `notifications.js`), `/admin#assets` pour la section admin.
- **Mail** : gabarit `mail/digest.html` + texte. Liens de désinscription par type dans le corps ; pas d'en-tête `List-Unsubscribe` (il ne vise qu'un type).
- **On App** : inchangé.

## 2. Retries
- Un envoi = une issue appliquée à toutes les remises du groupe (`attempts`+1, même `next_attempt_at`, `FAILED` au 4e échec ou échec terminal ; bot bloqué => liaison supprimée).
- `defer_until` conservé => le retry se regroupe ; il refiltre (clôturées entre-temps) et peut redevenir unitaire.
- Péremption inchangée (1 h après `defer_until`). Serveur arrêté > 1 h au réveil => `SKIPPED` (comme aujourd'hui).
- Une transaction par groupe ; garantie « au moins une fois » (un digest peut être renvoyé).

## 3. Exceptions
Alarme SYSTEM CRIT (ADMIN, `DOCTOR_ALARM`, ERROR) jamais différée : inchangé, donc jamais dans un digest. « Actif à valider », flux user, récap : différés.

## 4. Fuseau par user
- `user_trading_settings.time_zone varchar(64) NULL` (avec les autres réglages de notification, pas la table user). `NULL` = Europe/Paris => aucun backfill, comportement inchangé. Migration `V21`, idempotente.
- Valeur : identifiant de région connu du JDK (pas d'offset fixe) ; inconnu => 400 ; valeur en base devenue inconnue => Europe/Paris + WARN log.
- API : `timeZone` dans `/api/user/notifications/settings` (absent au PUT => conservé) ; liste servie par le back. UI : sélecteur dans la carte « Récap quotidien et heures calmes », libellés « heure de Paris » retirés.
- `NotificationDefaults.ZONE` devient le défaut seulement.
- Changement de fuseau (ou de plage) en cours de nuit : les remises déjà différées gardent leur `defer_until`.

## 5. DST et minuit
Helper unique « heure locale → instant », partagé heures calmes / récap.
- Plage à cheval sur minuit : logique actuelle conservée.
- Printemps, heure inexistante (ex. 02:30) : instant du saut (03:00). Aujourd'hui : 03:30.
- Automne, heure doublée : 1re occurrence, sauf si déjà passée => 2e. **Bug actuel** : fin 02:30, à 02:10 (2e passage) `defer_until` tombe dans le passé => envoi immédiat en pleine plage.

## 6. Récap
- `isDue`, date du message et `dedupKey` dans le fuseau du user ; une fois par jour local ; fenêtre `[jalon, maintenant)` inchangée => ni trou ni doublon d'événement.
- Saut vers l'est : un 2e récap peut tomber moins de 24 h après (fenêtre courte, acceptable).
- Cron 15 min inchangé (tous les décalages sont des multiples de 15 min) ; sa `zone` reste Europe/Paris, `JOB_SCHEDULE` inchangé.
- Récap tombant en plage calme : différé, intégré au digest (ses comptes recoupent en partie les lignes du digest : accepté).

## 7. Doctor
Vérifié : aucun contrôle ne lit les remises `PENDING` (`MAIL_SMTP`, `TELEGRAM_BOT` sondent la connexion ; `JOB_SCHEDULE` suit le job récap). `NotificationDeliveryRepository.countSince` n'a aucun appelant => supprimé. Aucun contrôle à modifier.

## 8. Tests
Plage sur minuit ; DST printemps / automne (dont le bug §5) ; 0 / 1 / N remises ; groupe > 20 ; deux bots ; retry et `FAILED` d'un groupe ; clôture et désinscription pendant la nuit ; deux users à fuseaux différents ; récap par fuseau et changement de fuseau ; CRIT non différé ; `time_zone` nul = comportement actuel ; contenu sans montant.

## À valider
1. Mail : un digest unique USER + ADMIN (reco) ou un par flux ?
2. Revérifier l'éligibilité au réveil (reco : oui) ?
3. Fuseau dans `user_trading_settings` (reco) ou colonne sur la table user ?
