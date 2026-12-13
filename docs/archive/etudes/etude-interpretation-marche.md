---
statut: archivé
sujet: Interprétation du marché (BTC + macro) : verdicts par bloc, note globale, points à surveiller, widgets
remplacé_par: docs/architecture/17-lecture-marche.md
archivé_le: 2026-12-13
raison: reprise dans architecture/17 et decisions
modifié_le: 2026-12-13
empreinte: 38010cb271
---
# Étude — Interprétation du marché

> ⚠ **ARCHIVÉ le 2026-12-13** — reprise dans architecture/17 et decisions. Remplacé par `docs/architecture/17-lecture-marche.md`. Ne jamais lire comme référence de l'état courant.

Décision : [`../decisions/architecture-interface.md`](../../decisions/architecture-interface.md). Sources : [`etude-macro-score-risque.md`](../../etudes/etude-macro-score-risque.md). Information seule, sans effet sur les ordres ni sur `riskCursor`.

## Pipeline
`relevés → règles (verdict + phrase par bloc) → note pondérée → points à surveiller → texte LLM (à partir des faits, ne calcule rien)`

## Proposition (poids et seuils à valider)
| Bloc | Entrées | Poids |
|---|---|---|
| Macro | VIX, taux réel, DXY, Nasdaq, S&P 500 | 30 |
| Liquidité | stablecoins Δ30 j | 15 |
| Dérivés BTC | OI, funding, long/short | 20 |
| Murs BTC | distance, déplacement | 10 |
| Sentiment | Fear & Greed (extrêmes contrariens) | 10 |
| Média | consensus YouTube | 15 |

- Verdict de bloc : -1 / 0 / +1. Note = Σ(verdict × poids) / Σ(poids des blocs disponibles) ; |note| < 0,2 => neutre.
- Points à surveiller (5 max) : évènement fort < 48 h, mur à < 3 %, funding ou Fear & Greed extrême, divergence média ↔ indicateurs, niveaux clés des vidéos.

## Cache (à la demande)
- Règles : calculées à la lecture (données déjà en cache).
- Texte LLM : persisté en base ; périmé => servi tel quel (avec sa date) et régénéré en arrière-plan.
- Régénération si âge > TTL (proposé : 4 h) **et** empreinte des verdicts + points changée ; un seul calcul concurrent.
- Sans consultation => aucun appel LLM. Aucun historique de la note hors consultations (à revoir si une courbe est voulue : relevé des règles dans `MacroHistorizationJob`).

## Lots
1. Règles + note + points, API, page Macro.
2. Texte LLM + cache.
3. Widgets d'accueil : météo marché, à surveiller, murs BTC, dérivés, avis YouTube.

## Limites
Murs : carnet Binance seul, spoofing possible, un relevé par jour.
