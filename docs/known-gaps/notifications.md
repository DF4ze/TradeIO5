---
statut: gap
vérifié_le: 2026-12-02
modifié_le: 2026-12-04
empreinte: 63a35ad93c
---
# Notifications — reste à faire

Décisions : [`decisions/notifications.md`](../decisions/notifications.md). État : [`architecture/16-notifications.md`](../architecture/16-notifications.md).

## TODO
- [ ] **Anonymisation des données prod → dev** : traitée avec la sauvegarde segmentée, voir [`securite/remarques-audit.md`](../securite/remarques-audit.md).
- [ ] **Évènements macro** : `MACRO_EVENT` est déclaré au catalogue (`available=false`) ; émetteur à écrire quand les indicateurs macro (calendrier, fenêtres de risque) seront en place.
- [ ] **Cash / autonomie bas** (préventif) : aucune autonomie calculée en live ni seuil.
- [ ] **Canal perdu** (bot bloqué => Telegram délié) : source présente (`TelegramDeliveryService`), pas d'événement.
- [ ] **Affectation système modifiée par l'admin** : aucun événement émis.
- [ ] **Sécurité du compte** (mot de passe changé, connexion) : aucun événement émis.
- [ ] Mail : SPF / DKIM / DMARC et expéditeur à nom de domaine propre si un domaine est pris (relais actuel : Gmail dédié, sans domaine).
