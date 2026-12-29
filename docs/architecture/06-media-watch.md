---
statut: courant
vérifié_le: 2026-12-28
modifié_le: 2026-12-28
empreinte: d8a2afa19b
---
# Veille média (YouTube)

Vérifié le : 2026-12-28 (code ↔ doc complet : crons, retry RSS, Shorts, fenêtres 14 j, découpage 15/30 min, sujets, scoring Macro ; `service/tree/media/{TranscriptExtractionService,TranscriptClaimExtractionService}`, `service/scheduler/{MediaWatchIngestionJob,MediaWatchExtractionJob}`).

## Pipeline en 2 jobs planifiés

1. **Ingestion** (`MediaWatchIngestionJob`, cron par défaut `0 30 9,15,21,3 * * *`, **actif**) : pour chaque `ContentSourceEntity` actif, découverte des nouvelles vidéos par flux RSS (`YoutubeRssClient` : 1 nouvel essai après 3 s sur 4xx/5xx transitoire, corps d'erreur tronqué à 200 caractères dans les logs ; un échec persistant renvoie une liste vide, non comptée dans « source(s) en erreur »), récupération du transcript (`YoutubeTranscriptClient`), écriture en base en statut `PENDING` (`VideoContentEntity`). Les Shorts (lien `/shorts/` dans le flux) sont écartés. Idempotent (`existsBySourceAndVideoId`). Reprise à chaque passage des vidéos `ERROR` publiées depuis moins de 14 j : transcript présent ⇒ `PENDING`, absent ⇒ nouvelle récupération ; exclu : `llm_response_invalid`. Isolation par source : une source en échec (RSS injoignable, pas de transcript disponible) n'empêche pas le traitement des autres. Sans credential `YOUTUBE` résolue, le job se termine sans effet (warning).

   Créneaux revus le 2026-07-15 (avant : `0 0 */6 * * *`) suite à l'observation des horaires réels de publication d'une chaîne suivie (~09h00 et ~18h17 heure de Paris) — l'ancien calage ratait la vidéo du soir de près de 6h.

   Chaînes suivies : amorcées par `ContentSourceInitializer` (pas d'écran d'admin). Transcript : piste `fr` si YouTube en propose une (cas des chaînes anglophones testées), sinon la première ; les prompts imposent des textes rédigés en français dans tous les cas.

2. **Extraction** (`MediaWatchExtractionJob`, cron par défaut `0 45 9,15,21,3 * * *`, **actif**, décalé de 15 min après l'ingestion) : LLM (OpenRouter, `LlmService`) sur les vidéos `PENDING` publiées depuis moins de 14 j (les plus anciennes ne sont jamais extraites) (`TranscriptClaimExtractionService`) : avis (`MediaClaimEntity`), résumé, niveaux clés, scénarios et sujets (`video_contents.digest`, JSON). Au-delà de 30 min de vidéo : un appel par tranche de 15 min puis un appel de consolidation. Aucun avis ⇒ `IRRELEVANT` ; une vidéo rejouée remplace ses avis. LLM indisponible (crédit, quota, clé, réseau, 5xx) ⇒ la vidéo reste `PENDING` ; requête refusée (400 / 413) ⇒ `ERROR`. Journal des jobs : vidéo en échec (attente LLM comprise) ou résumé global non régénéré ⇒ run `PARTIAL`.

**Résumé global** (`MediaGlobalSummaryService`) : après une extraction qui a changé quelque chose (ou s'il n'en existe aucun avec thèmes), un appel LLM rédige résumé et désaccords à partir des vidéos à avis des 14 derniers jours ; stocké daté dans `media_digests` (anciens conservés). Un échec n'affecte pas l'extraction. Le même appel regroupe toutes les étiquettes de sujets en **thèmes** évolutifs (douzaine au plus ; thèmes précédents conservés, création d'un nouveau, fusion des synonymes), stockés avec le résumé : le regroupement le plus récent s'applique rétroactivement, les étiquettes des vidéos ne changent pas.

**Sujets** (`MediaTopicService`) : 5 au plus par vidéo ; la liste des sujets déjà utilisés est donnée au LLM et l'orthographe connue reprise. Les résumés sans sujets sont marqués par lots de 30 à la fin d'une extraction.

Déclenchement manuel des deux étapes, indépendamment : `POST /api/admin/media-watch/ingest` et `/extract` (`MediaWatchAdminController`).

**Un avis par vidéo × symbole × horizon** : demandé par le prompt, garanti par `MediaClaims.unique` (le plus confiant) à l'écriture et à la lecture (page Macro, `MediaMarketOpinion`).

## Consommation en aval

**Suivi YouTube** (`MediaHistoryService`) : un thème apparaît quand 2 chaînes l'ont abordé sur la période et disparaît après 30 j sans mention ; le regroupement du dernier résumé s'applique à tout l'historique.

**Page Macro** (`MacroVideoService.synthesis`) : par actif × horizon sur 14 jours, `score = Σ(signe × poids) / Σpoids` (poids de `MediaMarketOpinion.computeWeight` : confiance × crédibilité × décroissance, demi-vie 3 / 21 / 90 j) ; `|score| < 0,2` ⇒ neutre ; une voix par chaîne × actif × horizon (avis le plus récent) ; désaccord signalé dès qu'une chaîne est haussière et une autre baissière.

`MediaMarketOpinion` (`service/tree/opinion/impl/`) lit le store `MediaClaimEntity` pour produire un `OpinionSignal` de scope `EXTERNAL`. **Rappel important** : ce scope a une 2ᵉ implémentation concurrente, `ExternalMarketOpinion` (conseiller LLM en direct, sans lien avec la veille média) — les deux sont enregistrées sous le même `OpinionScope.EXTERNAL`, la façade n'en résout qu'une (la première trouvée) avec un warning de log. Détail : [`architecture/02-tree-pipeline.md`](02-tree-pipeline.md#3-opinion).
