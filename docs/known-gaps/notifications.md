---
statut: gap
vérifié_le: 2026-12-02
modifié_le: 2026-12-04
empreinte: f8d36b5f68
---
# Notifications — reste à faire

Décisions : [`decisions/notifications.md`](../decisions/notifications.md). Lot A fait : [`architecture/16-notifications.md`](../architecture/16-notifications.md) (modèle, On App, cloche, flux user / admin). Lots B (Telegram), C (Mail) et D (récap quotidien, heures calmes, seuil de persistance STRATEGY) faits : même doc.

## TODO
- [ ] **Gestion du mot de passe** (hors lot C) : modification par le user, réinitialisation par lien envoyé par mail.
- [ ] **Anonymisation des données prod → dev** : traitée avec la sauvegarde segmentée, voir [`securite/remarques-audit.md`](../securite/remarques-audit.md).
- [ ] Heures calmes : digest au réveil (aujourd'hui les remises différées partent par lots de 20 toutes les 30 s) et fuseau par user (fixe Europe/Paris aujourd'hui).
- [ ] Matrice événement × canal × sévérité par user, avec défauts (candidats : plan bloqué / échoué, clé rejetée, lien suspendu, paire retirée, switch Bull → Bear, borne d'exposition, cash / autonomie bas).
- [ ] Types Telegram et Mail user : défaut `CREDENTIAL_PROBLEM` + `PLAN_PROBLEM` (types admin en plus pour un admin, côté mail), à ajuster à l'usage (matrice ci-dessus).
- [ ] Mail : SPF / DKIM / DMARC et expéditeur à nom de domaine propre si un domaine est pris (relais actuel : Gmail dédié, sans domaine).
