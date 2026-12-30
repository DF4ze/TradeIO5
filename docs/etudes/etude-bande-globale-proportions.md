---
statut: journal
sujet: Bande d'exposition globale, alerte cash par paliers, proportions entre actifs
modifié_le: 2026-12-30
empreinte: 6a3d429f84
---
# Étude : bande globale, alerte cash, proportions entre actifs (2026-12-30)

## Constat
Bande appliquée par wallet, actifs fixés par exchange, aucun transfert de cash => l'expo dépend de l'endroit où dort le cash.
Relevé prod (bande 0-20 %) : global 17,4 % ; One Trading 24,2 % (achats BTC/ETH bloqués) ; Bitvavo 2,2 % ; OKX 0 %.

## Lot 1 : bande globale (codé)
Décision : [`../decisions/modulation-exposition-puissance.md`](../decisions/modulation-exposition-puissance.md) ; mécanique : [`../architecture/08d-rainbow-modulation.md`](../architecture/08d-rainbow-modulation.md).

## Lot 2 : alerte cash par paliers
Existant : `CASH_LOW` (`CashAlertService`), un seuil en jours (défaut 7, réglable), rappel 7 j.
Proposé : paliers 30 / 14 / 7 jours d'autonomie ; le message cite le wallet qui a du cash (virement manuel).
Ouvert : paliers fixes ou réglables (devenir de `cash_alert_days`).

## Lot 3 : tuile « proportions » (après l'expo)
- Plafond par actif, en % de l'expo **max** (pas de l'investi actuel, sinon le 1er achat est bloqué).
- Ex. total 1000 $, expo max 30 %, BTC 60 %, ETH 40 % => BTC <= 180 $, ETH <= 120 $.
- Actif sans plafond = libre. Option désactivée par défaut.
- Garde-fou de concentration : aucun gain attendu ; coût à mesurer au simulateur.

Ouvert : plafond atteint => achat bloqué seul (reco) ou vente forcée (penchant d'octobre).
