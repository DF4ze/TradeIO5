---
statut: gap
vérifié_le: 2026-12-02
modifié_le: 2026-12-03
empreinte: 86b114b08c
---
# Notifications — reste à faire

Décisions : [`decisions/notifications.md`](../decisions/notifications.md). Lot A fait : [`architecture/16-notifications.md`](../architecture/16-notifications.md) (modèle, On App, cloche, flux user / admin). Lots B (Telegram), C (Mail) et D (récap quotidien, heures calmes, seuil de persistance STRATEGY) faits : même doc.

## TODO
- [ ] **Adresse e-mail : restriction et validité** (hors lot C) : e-mail réel saisi à la création de compte (admin et inscription publique) au lieu du placeholder `<login>@tradeio.local`, vérification par lien (token à usage unique, expiration, état « vérifié » sur le user), comptes existants à compléter, règles de restriction (domaines, unicité). Tant que non traité, le lot C part de l'hypothèse « adresse correcte et vérifiée » ; en phase de test, tous les comptes sont au placeholder avec l'état « vérifié » par défaut.
- [ ] **Gestion du mot de passe** (hors lot C) : modification par le user, réinitialisation par lien envoyé par mail.
- [ ] **Anonymisation des données prod → dev** : outil dans `tools/` qui réécrit les e-mails en `<login>@tradeio.local` (et neutralise les autres données de contact) lors de la récupération d'un dump du serveur. Hors lot C : en attendant, l'envoi de mail est désactivé dans les properties de dev et de recette.
- [ ] Heures calmes : digest au réveil (aujourd'hui les remises différées partent par lots de 20 toutes les 30 s) et fuseau par user (fixe Europe/Paris aujourd'hui).
- [ ] Matrice événement × canal × sévérité par user, avec défauts (candidats : plan bloqué / échoué, clé rejetée, lien suspendu, paire retirée, switch Bull → Bear, borne d'exposition, cash / autonomie bas).
- [ ] Types Telegram et Mail user : défaut `CREDENTIAL_PROBLEM` + `PLAN_PROBLEM` (types admin en plus pour un admin, côté mail), à ajuster à l'usage (matrice ci-dessus).
- [ ] Mail : SPF / DKIM / DMARC et expéditeur à nom de domaine propre si un domaine est pris (relais actuel : Gmail dédié, sans domaine).
