---
statut: journal
sujet: Macro : inventaire des sources, historique disponible, périmètre du score de risque V1
modifié_le: 2026-12-13
empreinte: b03f5a3834
---
# Étude — Macro : sources et score de risque V1

Cadre : [spec V1, risque macro via `riskCursor`](spec-rainbow-v1-trend-global-exposition-risque-macro.md). Reste à faire : [`../known-gaps/rainbow-dca-chantiers-ouverts.md`](../known-gaps/rainbow-dca-chantiers-ouverts.md).

## En clair
Le score de risque peut être rejoué sur le passé pour l'essentiel (depuis 2018 environ), sauf les flux ETF. Il manquait deux mesures pour la V1 : la peur du marché actions (VIX) et les taux réels américains.

## Inventaire (2026-12-13)
| Source | Provider | Historique | Vérifié |
|---|---|---|---|
| VIX | Yahoo `^VIX` en live ; FRED `VIXCLS` | depuis 1990 (FRED) | oui |
| Fear & Greed | CoinStats en live ; alternative.me | depuis 02/2018 (alternative.me, sans clé) | oui |
| OI / funding / liquidations | Coinalyze | D1 conservé, intraday purgé | oui |
| Stablecoins | DefiLlama | endpoint `stablecoincharts/all` | profondeur non vérifiée |
| ETF flow | SoSoValue + base | API limitée au dernier mois ; passé = backfill Farside (depuis 2024) | oui (profondeur en base non vérifiée) |
| Taux réels 10 ans `DFII10`, `WALCL`, `NFCI` | FRED | ~2003 / 2002 / 1971 | non |
| DXY, SP500, NASDAQ | Twelve Data / Yahoo | long via Yahoo | non |

- CoinStats et alternative.me ne publient pas forcément les mêmes valeurs : utiliser la même source en backtest et en live.
- FRED/ALFRED restitue les valeurs connues à une date passée (pas de look-ahead sur les séries révisées) ; clé gratuite.

## Proposition V1 (à valider)
- Score : DXY, taux réels, VIX, NASDAQ, stablecoins. Poids simples, peu de paramètres (~2 cycles rejouables).
- « À blanc » (journalisé, sans effet) : ETF flow, dérivés, veille média YouTube.
- Plus tard : liquidité (`WALCL`, `M2SL`), `NFCI`, courbe des taux, CPI, chômage.

## À trancher
Pondérations ; frein à l'achat seul ou aussi accélération de la vente ; score propre au Rainbow ou partagé ; place de la veille YouTube.
