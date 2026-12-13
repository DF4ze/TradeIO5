---
statut: journal
sujet: Features OpenRouter exploitables par TradeIO (veille YouTube en priorité)
modifié_le: 2026-12-13
empreinte: 93f21e5c1b
---
# Étude — Features OpenRouter

Lecture doc OpenRouter du 2026-12-13, aucun test réel. Rien de tranché.

## Existant
`LlmService` : chat completions, tiers LOW/MEDIUM/HIGH, JSON demandé dans le prompt puis parsé à la main. Veille : une seule extraction sur transcript entier ([veille média](../architecture/06-media-watch.md)).

## « Classifiers » : deux choses
- **Classifiers** (bêta) : étiquetage asynchrone des appels du workspace, pour le reporting. Inutile ici (`callSite` + `LlmCallLog` suffisent).
- **Decisions API** (`POST /api/alpha/decisions`) : modèles de classification (Jev, Clef, Mercury Decide, Liquid D1). Questions typées `noul` (oui/non), `choice`, `score`, avec probabilités. Sans usage dans la veille : plus de passe de filtrage.

## Veille YouTube
| Feature | Apport | Coût / limite | Avis |
|---|---|---|---|
| Structured outputs (`response_format` json_schema) | enums garanties => moins de `llm_response_invalid` | selon le modèle ; aucune erreur en base de dev | si besoin |
| Fallback `models[]` | modèle KO => suivant | facturé au modèle qui répond | faire |
| Vidéo YouTube en entrée (Gemini AI Studio) | lit les graphiques affichés (niveaux non dits) ; se passe du transcript Innertube | 30 min : ~0,15 $ (basse résolution) à ~0,40 $ (estimation) ; URL YouTube limitée à AI Studio | non (Clem, 2026-12-13 : quelques infos en plus ne changent pas la moyenne multi-YouTubeurs) |
| STT (`/audio/transcriptions`) | vidéo sans sous-titres | suppose de télécharger l'audio | non (la vidéo directe couvre) |
| Batch (-50 %) | | jusqu'à 24 h, volume faible | non |
| Embeddings, rerank, web search, caching | | pas de besoin : unicité déjà assurée par `MediaClaims.unique` | non |

## Hors YouTube
- Plafond de dépense sur la clé (dashboard) : faire.
- Server tool `web_search` : utile seulement si `ExternalMarketOpinion` est conservé.
- Decisions : tri d'événements / news macro, si un besoin apparaît.
- Presets OpenRouter : non (la config reste dans le repo).

## Plan proposé
Rien d'urgent : fallback `models[]` et plafond de dépense, à l'occasion.

Lié : [veille média](../architecture/06-media-watch.md), [études à mener §4](../known-gaps/etudes-a-mener.md).

## Sources
- https://openrouter.ai/docs/guides/features/decisions
- https://openrouter.ai/docs/guides/features/structured-outputs
- https://openrouter.ai/docs/guides/overview/multimodal/videos
- https://openrouter.ai/blog/announcements/classifiers/
- https://openrouter.ai/typesafe/jev-1.14
