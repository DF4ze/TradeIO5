---
statut: journal
sujet: Bande d'exposition globale, alerte cash par paliers, proportions entre actifs
modifié_le: 2026-12-30
empreinte: d290d6bcae
---
# Étude : bande globale, alerte cash, proportions entre actifs (2026-12-30)

## Constat
Bande appliquée par wallet, actifs fixés par exchange, aucun transfert de cash => l'expo dépend de l'endroit où dort le cash.
Relevé prod (bande 0-20 %) : global 17,4 % ; One Trading 24,2 % (achats BTC/ETH bloqués) ; Bitvavo 2,2 % ; OKX 0 %.

## Lot 1 : bande globale (codé)
Décision : [`../decisions/modulation-exposition-puissance.md`](../decisions/modulation-exposition-puissance.md) ; mécanique : [`../architecture/08d-rainbow-modulation.md`](../architecture/08d-rainbow-modulation.md).

## Lot 2 : alerte cash par paliers (codé)
Décrit dans [`16-notifications.md`](../architecture/16-notifications.md) (« Cash bas »).

## Lot 3 : plafonds par actif (codé)
Décision : [`modulation-exposition-puissance`](../decisions/modulation-exposition-puissance.md) ; description : [`08d`](../architecture/08d-rainbow-modulation.md). Reste à mesurer au simulateur : coût du garde-fou.
