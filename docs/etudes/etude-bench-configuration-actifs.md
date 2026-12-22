---
statut: journal
sujet: Bench relançable Trend x jeux Rainbow par actif (BTC, ETH, PAXG, TAO, SOL, XRP)
modifié_le: 2026-12-22
---

# Bench de configuration par actif

## En clair
Pour chaque actif, on essaie toutes les Trend et tous les jeux Rainbow disponibles, et on regarde si une autre combinaison aurait mieux fait que l'actuelle, à la fois sur le passé ancien et sur les deux dernières années. BTC, ETH, SOL, XRP : garder l'actuel. PAXG, TAO : des pistes, fragiles. Rien n'est appliqué.

## Relancer (après réglage des presets Rainbow ou des Trend)
1. Base locale à jour : `devsync:tradeio-5` (écrase la base DEV, application locale arrêtée).
2. Bougies : `python3 tools/bench-data/fetch_binance_d1.py tools/rainbow-replay/data-asset-config BTC ETH PAXG TAO SOL XRP`.
3. Gateway : `manual:tradeio-5`, args `asset-config`.
4. Résultats : `target/asset-config-bench.md` (synthèse) et `.csv` (toutes les configurations).

Code : `AssetConfigBench` (tests, `service/optimizer`). Les presets et Trend sont relus en base à chaque lancement (Affectations de l'utilisateur). Boucle conseillée : régler les jeux Rainbow -> relancer -> changer la Trend si elle gagne -> régler à nouveau.

## Méthode
- Moteur Java réel, un actif isolé, capital 1000, modulation ATH coupée, base = `asset_base_rate` BALANCED.
- Candidats : Trend des Affectations + SMA {50, 75, 100} x bande ATR {1,25 ; 1,75} ; jeux (Bear/Bull) distincts des Affectations.
- Δ = gain - DCA fixe à exposition moyenne égale (points de capital).
- Règle fixée avant lecture : choix sur les blocs de 24 mois anciens (médiane), contrôle sur le plus récent ; candidat si meilleur au choix ET pas pire au récent, DD max <= actuel + 1 point, exposition >= moitié de l'actuelle. Moins de 2 blocs -> provisoire (historique complet).
- Non couvert : bande ATR asymétrique (non gérée par le moteur), capital partagé entre actifs.

## Résultats du 22/12/2026 (base locale, Binance USDT jusqu'au 21/12/2026)
Δ notés « choix / récent ».

| Actif | Actuel | Δ | DD % | Piste | Δ | DD % | Verdict |
|---|---|---|---:|---|---|---:|---|
| BTC | SMA100/1,25 + BTC | +10,9 / +10,1 | 10,5 | aucune | | | garder |
| ETH | SMA100/1,25 + ETH | +3,1 / +33,3 | 14,3 | aucune (SMA50/1,00 + SOL : +5,4 / +13,0) | | | garder |
| PAXG | SMA100/1,25 + PAXG | +0,2 / +0,4 | 2,8 | SMA50/1,25 + BTC | +1,0 / +7,1 | 3,4 | candidat, 2 blocs |
| SOL | Trend SOL 3 (SMA50/3,4) + SOL | +13,2 / +15,3 | 17,6 | aucune | | | garder |
| XRP | SMA100/1,25 + générique | +0,4 / +2,3 | 9,3 | SMA50/3,4 (Trend SOL) + PAXG : +1,8 / +2,2 | | | garder (SMA75/1,25 : +1,6 / +2,9, écart trop faible) |
| TAO | SMA50/1,00 + TAO | +2,2 (1 bloc) | 2,1 | SMA75/1,75 + TAO | +2,7 | 2,6 | provisoire, écart dans le bruit |

Hors règle de risque : sur SOL et TAO, les jeux BTC donnent un Δ ancien bien plus haut (SOL +33,8 ; TAO +11,2) avec une exposition 2 à 4 fois plus forte (SOL récent : +4,5 contre +15,3). Le Δ en points de capital croît avec l'exposition : autre profil de risque, pas un meilleur réglage.

## Limites
- 35 candidats par actif sur des historiques déjà utilisés : un gagnant peut être dû au hasard.
- Réglages de la base locale alignés sur le VPS au 22/12/2026 (jeux, Trend et Affectation SOL compris).
