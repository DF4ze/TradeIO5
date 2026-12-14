---
statut: courant
sujet: Lecture du marché (BTC + macro) : règles, note, rapport journalier, texte vulgarisé, widgets
vérifié_le: 2026-12-13
modifié_le: 2026-12-14
empreinte: 0dbc9f09b3
---
# Lecture du marché

Vérifié le : 2026-12-13 (`service/macro/insight/`, `MarketInsightController`, `MarketReportJob`, `V41__lecture_marche.sql`, `V42__jauges_marche.sql`). La lecture et le rapport sont informatifs ; seule la jauge Macro peut moduler les quantités du Rainbow ([`08d`](08d-rainbow-modulation.md#influence-macro), jamais via `riskCursor`). Décision : [`../decisions/architecture-interface.md`](../decisions/architecture-interface.md).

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

## Jauges continues (`MarketGauges`)
Deux valeurs de -1 (défavorable au BTC) à +1, sans LLM, distinctes de la note. Chaque entrée varie linéairement et sature aux bornes ; une entrée absente sort de la moyenne.

| Jauge | Entrée (poids) : valeur à +1 → valeur à -1 |
|---|---|
| Macro (poids égaux) | VIX 17 → 25 ; taux réel Δ30 j -0,25 → +0,25 pt ; DXY Δ30 j -2 → +2 % ; Nasdaq Δ30 j +6 → -6 % ; S&P 500 Δ30 j +4 → -4 % |
| Crypto / BTC | dérivés (25), moyenne de : funding -0,02 → 0,04 %, long/short 0,9 → 2, Open Interest Δ7 j ≥ 20 % à funding > 0,01 % => -1 (jamais positif) ; stablecoins (25) Δ7 j +1 → -1 % ; Fear & Greed (20, contrarien) 15 → 85 ; murs (15) déséquilibre +0,5 → -0,5 ; avis YouTube (15) score moyen |

Historique : **Macro** rejouée sur un an à la demande (`macroHistory`, sans stockage, sans regard vers le futur) ; **Crypto** relevée avec le rapport journalier (murs et avis non rejouables). Les deux sont archivées dans `market_report`. La Crypto n'est pas raccordée au Rainbow ; la Macro l'est via son historique long (`MacroScoreService`).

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
| GET | `/api/macro/scores/macro` | jauge Macro jour par jour, un an |
| POST | `/api/admin/macro/report` | ADMIN : rédige le rapport du jour |

## Écrans
Page `/app/macro` : « Météo du marché » et « Rapports journaliers » (courbe de la note, détail par jour ; jauges Macro et Crypto sous la note, et leurs courbes ; bouton de rédaction pour l'admin). Widgets d'accueil (catalogue seulement, hors modèles par défaut) : Météo du marché, À surveiller, Murs BTC, Dérivés BTC, Avis YouTube. Rendus partagés : `js/macro-core.js`.
