---
statut: courant
sujet: Lecture du marché (BTC + macro) : règles, note, rapport journalier, texte vulgarisé, widgets
vérifié_le: 2026-12-13
modifié_le: 2026-12-13
empreinte: 8bd6b26fc0
---
# Lecture du marché

Vérifié le : 2026-12-13 (`service/macro/insight/`, `MarketInsightController`, `MarketReportJob`, `V41__lecture_marche.sql`). Information seule : aucun effet sur les ordres ni sur `riskCursor`. Décision : [`../decisions/architecture-interface.md`](../decisions/architecture-interface.md).

## Règles (`MarketInsightRules`, sans LLM)
Verdict de bloc -1 / 0 / +1, calculé à chaque lecture. Note = Σ(verdict × poids) / Σ(poids disponibles) ; |note| < 0,2 => neutre. Source en panne => bloc hors note.

| Bloc (poids) | +1 favorable / -1 défavorable |
|---|---|
| Macro (30) | moyenne (seuil ± 0,34) de : VIX < 17 / > 25 ; taux réel Δ30 j < -0,10 / > +0,10 pt ; DXY Δ30 j < -1 / > +1 % ; Nasdaq Δ30 j > +3 / < -3 % ; S&P 500 Δ30 j > +2 / < -2 % |
| Dérivés BTC (20) | signe de la somme : funding < -0,005 / > 0,03 % ; long/short < 0,9 / > 2 ; (-1) Open Interest Δ7 j > +10 % avec funding > 0,01 % |
| Liquidité (15) | stablecoins Δ7 j > +0,5 / < -0,5 % |
| Avis YouTube (15) | score BTC moyen des horizons (pondéré par chaînes) ≥ 0,2 / ≤ -0,2 |
| Murs BTC (10) | déséquilibre achat/vente à ± 5 % > 0,2 / < -0,2 |
| Fear & Greed (10) | contrarien : < 25 / > 75 |

Points à surveiller (5 max, dans cet ordre) : évènements US à fort impact sous 48 h (2), divergence avis ↔ autres blocs, funding extrême, Fear & Greed extrême, plus gros mur à moins de 3 %, niveaux BTC des vidéos (2).

## Deux usages du LLM (`MarketPrompts`, niveau `MEDIUM`)
Le LLM commente les faits calculés ; il ne note pas.

| | Rapport journalier | Version vulgarisée |
|---|---|---|
| Service | `MarketReportService` | `MarketBriefService` |
| Déclenchement | `MarketReportJob` (`tradeio.macro.report-cron`, `0 15 22 * * *`) ou admin | à la consultation |
| Entrées | faits, vidéos des 24 h, rapport précédent | faits |
| Table | `market_report` (1 ligne/jour UTC, écrasée si relancé) | `market_brief` (la plus récente est servie) |
| LLM en panne | note et faits archivés sans texte, run `PARTIAL` | ancien texte servi, nouvel essai après 15 min |
| `callSite` | `macro:rapport` | `macro:vulgarisation` |

Cache vulgarisé : régénéré si âge > `tradeio.macro.brief-ttl` (4 h) **et** verdicts ou points à surveiller changés ; une seule génération à la fois, en arrière-plan (l'ancien texte est servi, `pending`).

## API
| Méthode | Route | Rôle |
|---|---|---|
| GET | `/api/macro/insight` | `{assessment, brief, admin}` |
| GET | `/api/macro/reports` | rapports d'un an (avec cours BTC du jour) |
| POST | `/api/admin/macro/report` | ADMIN : rédige le rapport du jour |

## Écrans
Page `/app/macro` : « Météo du marché » et « Rapports journaliers » (courbe de la note, détail par jour ; bouton de rédaction pour l'admin). Widgets d'accueil (catalogue seulement, hors modèles par défaut) : Météo du marché, À surveiller, Murs BTC, Dérivés BTC, Avis YouTube. Rendus partagés : `js/macro-core.js`.
