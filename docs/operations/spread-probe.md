---
statut: courant
vérifié_le: 2026-12-25
modifié_le: 2026-12-25
empreinte: ccf00a5ea6
---
# Relevé des spreads par exchange (spread-probe)

Compare le coût d'achat (frais taker + ½ spread + slippage) sur OKX, Revolut X et Bitvavo dans la durée : le Fee Test n'est qu'un instantané du carnet.

Script : [`spread_probe.py`](../../tools/spread-probe/spread_probe.py) (Python seul ; carnets publics, aucune clé, aucun ordre, aucun lien avec l'appli ni la base).

- Actifs XRP, BTC, ETH, SOL contre USDC ; achats de 10 et 1000 USDC.
- Frais taker **codés en dur** dans `FEES` (à revoir si le palier du compte change).
- Sortie `data/spread.csv` (gitignoré). `spread_probe.py report` => médiane et p90 du coût total.

## Collecte VPS
Dossier `~/spread-probe` (utilisateur `oklm`), crontab [`crontab.vps`](../../tools/spread-probe/crontab.vps) : relevé toutes les 5 min, rapport quotidien à 15h40 dans `reports/`, arrêt automatique le 2027-01-08 à 17h.

Fin de campagne : retirer la crontab (`crontab -r` si elle ne contient rien d'autre) et le dossier.
