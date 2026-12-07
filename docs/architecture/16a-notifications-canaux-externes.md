---
statut: courant
sujet: Notifications — canaux externes Telegram (lot B) et Mail (lot C)
vérifié_le: 2026-12-02
modifié_le: 2026-12-07
empreinte: d7e058b11e
---
# Notifications — canaux Telegram et Mail

Suite de [`16-notifications.md`](16-notifications.md) (modèle, catalogue, flux, heures calmes).

## Canal Telegram (lot B)
Lib `fr.ses10doigts:telegram-bots-mvc` (long polling : pas d'URL publique, compatible VPS derrière tunnel SSH). Accès uniquement via `TelegramBotsGateway` (`ObjectProvider` : `telegram.enabled` absent ⇒ canal désactivé proprement, rien ne plante). Propriétés : [`../operations/configuration.md`](../operations/configuration.md).

- **Deux bots** (`TelegramBotRole`) : `SYSTEM` (flux ADMIN, réservé aux admins) et `USER` (flux USER). Un token = un seul poller ⇒ tokens en prod seulement.
- **Liaison** (`TelegramLinkService`, tables `telegram_link` unique `(user, bot)` et `(chat_id, bot)`, `telegram_link_token`) : l'UI demande un lien `t.me/<bot>?start=<jeton>` ; jeton aléatoire (32 octets, base64url), **seul le SHA-256 est stocké**, usage unique, TTL 15 min, un seul jeton actif par user et bot. `/start <jeton>` (`TelegramLinkBotController`, **chat privé uniquement**) lie le chat ; jeton invalide, expiré, déjà utilisé, compte archivé ou chat déjà lié à un autre compte ⇒ refus. `/stop` ou « Délier » (UI) supprime la liaison.
- **Éligibilité** (`TelegramDeliveryService.enqueue`, appelé par `NotificationService` via `NotificationChannelEnqueuer`, best-effort) : case Telegram de l'événement ([préférences](#catalogue-et-préférences)), sans seuil de gravité. Destinataire non lié ou bot indisponible ⇒ pas de remise.
- **Remise** (`TelegramDeliveryJob`, 30 s → `deliverDue`, 20 par passe, une transaction par remise) : `SENT` ; échec retryable (limite de débit, Telegram indisponible) ⇒ retry à 1, 5 puis 15 min (ou `retry-after` s'il est plus long), `FAILED` au 4e échec ; échec terminal (token rejeté, requête invalide) ⇒ `FAILED` ; bot bloqué ou chat introuvable ⇒ `FAILED` **et liaison supprimée**. Notification clôturée, de plus d'1 h (hors [heures calmes](#heures-calmes-lot-d)), compte délié ou bot indisponible ⇒ `SKIPPED`. Garantie « au moins une fois » (un arrêt entre l'envoi et l'écriture de `SENT` peut renvoyer un message). Lot par passe, nombre d'essais, backoff et péremption sont communs aux canaux différés : `DeliveryRetryPolicy`.
- **Contenu minimal** (`TelegramMessageFormatter`, textes partagés avec le mail : `NotificationTexts`) : gravité, libellé du type, actif, lien vers l'app ; jamais le `message` de la notification (montants, soldes, identifiants). Admin : identifiant du contrôle seulement.
- **Changement de token** : la liaison mémorise l'identité du bot (`getMe`, `telegram_link.bot_user_id`, V15). Si le token pointe vers un autre bot, la liaison est supprimée au prochain accès (état UI, envoi) ; identité inconnue (liaison antérieure) : adoptée ; Telegram injoignable : liaison conservée.
- **Panne du bot** : contrôle `TELEGRAM_BOT` du Docteur ([`12-doctor.md`](12-doctor.md)).
- **Interface** : Réglages utilisateur > carte « Telegram » (lier / délier par bot, lien et expiration), masquée si aucun bot n'est configuré ; API `/api/user/telegram` ([`../api/rest-endpoints.md`](../api/rest-endpoints.md)). Les jetons expirés ou utilisés sont purgés par `JobRunPurgeJob`.

## Canal Mail (lot C)
Accès SMTP uniquement via `MailGateway` (`ObjectProvider<JavaMailSender>` : `spring.mail.host` absent ⇒ pas de sender ⇒ canal désactivé proprement ; expéditeur `tradeio.mail.from` obligatoire). Relais interchangeable par propriétés (`spring.mail.*`), aucun code propre à un fournisseur. Propriétés : [`../operations/configuration.md`](../operations/configuration.md). Dev : relais actif avec redirection. Recette : pas de `spring.mail.host` ⇒ aucun envoi.
- **Éligibilité** (`MailDeliveryService.enqueue`, même contrat que Telegram) : case E-mail de l'événement.
- **Destinataire** (`MailRecipientResolver`) : `user.email`, seulement s'il est **vérifié** et d'un domaine autorisé ([`07-security.md`](07-security.md)) ; sinon remise `SKIPPED`.
- **Redirection de test** (`MailRedirectService`, table `mail_redirect_setting`) : case à cocher Administration > Utilisateurs ; cochée, tout destinataire éligible (et tout lien de vérification) est réécrit vers `tradeio.mail.redirect-to`. Jamais réglée : active dès que la propriété est renseignée ; propriété absente : case grisée. Elle ne rend jamais éligible une adresse non vérifiée. Contrôle `MAIL_REDIRECT` du Docteur.
- **Remise** (`MailDeliveryJob`, 30 s → `deliverDue`) : `DeliveryRetryPolicy` comme Telegram. `SENT` ; relais injoignable ou erreur temporaire (`UNAVAILABLE`) ⇒ retry 1, 5, 15 min, `FAILED` au 4e échec ; identifiants refusés (`AUTH`) ou destinataire rejeté (`REJECTED`) ⇒ `FAILED` immédiat ; cause dans `notification_delivery.error` (sans contenu du mail). Notification clôturée, de plus d'1 h, relais retiré ou adresse non distribuable ⇒ `SKIPPED`.
- **Contenu minimal** (`MailMessageBuilder`, gabarit Thymeleaf `templates/mail/notification.html`, version texte + HTML) : gravité, libellé du type (`NotificationTexts`), actif, lien vers l'app ; jamais le `message` de la notification ni montant ni solde. Expéditeur `tradeio.mail.from-name` (défaut `TradeIO`).
- **Désinscription par événement** (`MailUnsubscribeService`) : lien sans état `GET /api/auth/mail/unsubscribe?u=<userId>&t=<CODE>&s=<signature>`, signature HMAC-SHA256 de `userId:CODE` avec `tradeio.mail.unsubscribe-secret` (secret gitignoré) ; un ancien lien `t=DOCTOR_ALARM` vise `SYSTEM_CRIT`. GET = page de confirmation (les scanners de liens ne désinscrivent personne), POST = désinscription (bouton, ou « one-click » RFC 8058 via `List-Unsubscribe` / `List-Unsubscribe-Post`) : décoche la seule case E-mail de l'événement. Secret ou `tradeio.mail.app-url` absents ⇒ ni lien ni en-tête. Les liens ne sont joignables que si l'app l'est : derrière le tunnel SSH, `app-url` = URL locale du tunnel.
- **Panne du relais** : contrôle `MAIL_SMTP` du Docteur ([`12-doctor.md`](12-doctor.md)).
- **Interface** : Réglages utilisateur > carte « E-mail » (adresse et état de vérification en lecture seule, renvoi du lien de vérification ; bouton « Tester l'envoi » en dev si un relais est configuré) ; API `/api/user/mail` ([`../api/rest-endpoints.md`](../api/rest-endpoints.md)).
