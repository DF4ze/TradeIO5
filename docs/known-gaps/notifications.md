---
statut: gap
vérifié_le: 2026-12-02
modifié_le: 2026-12-02
empreinte: fa30f4bd56
---
# Notifications — reste à faire

Décisions : [`decisions/notifications.md`](../decisions/notifications.md). Lot A fait : [`architecture/16-notifications.md`](../architecture/16-notifications.md) (modèle, On App, cloche, flux user / admin). Pas encore de Telegram ni de mail.

## Lots
- [ ] **B** : Telegram (liaison par deep link `/start <token>` à usage unique, long polling car pas d'URL publique, token bot en secret gitignoré) ; admin SYSTEM CRIT d'abord, puis user.
- [ ] **C** : Mail (SMTP externe, SPF/DKIM, désinscription, e-mail vérifié).
- [ ] **D** : récap quotidien (heure choisie par le user), heures calmes, seuil de persistance STRATEGY.

## TODO
- [ ] **Vérifier le process de création de compte** (e-mail réel au lieu du placeholder, réinitialisation du mot de passe) : prérequis du lot C.
- [ ] Matrice événement × canal × sévérité par user, avec défauts (candidats : plan bloqué / échoué, clé rejetée, lien suspendu, paire retirée, switch Bull → Bear, borne d'exposition, cash / autonomie bas).
- [ ] Contenu minimal hors app (pas de montants ni de soldes).
- [ ] Alarme Docteur SYSTEM si un canal tombe (SMTP, bot) ; rejoint le heartbeat sortant de [`doctor-diagnostic.md`](doctor-diagnostic.md).
