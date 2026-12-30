---
statut: courant
vérifié_le: 2026-12-16
modifié_le: 2026-12-30
empreinte: 2d70f47a6c
---
# Tools MCP exposés

Vérifié le : 2026-12-16 (`configuration/McpServerConfig`, `service/tree/api/mcp/TreeAnalysisMcpTools`, `service/dca/DcaMcpTools`, `service/tree/macro/MacroCalendarMcpTools`, `service/mcp/PortfolioMcpTools`, `service/mcp/TrackingMcpTools`).

Serveur MCP **Streamable HTTP** (`spring-ai-starter-mcp-server-webmvc`, Spring AI 1.1.x), type `SYNC`, endpoint `/mcp` (pas de SSE).

## Connexion et identité

- Client : transport `http`, URL `http://<hôte>:<port>/mcp` (prod via tunnel SSH : `http://127.0.0.1:9003/mcp`), en-tête `Authorization: Bearer tio_mcp_…`. Agents locaux uniquement.
- **Token** : un par agent, créé / révoqué par l'utilisateur dans Réglages utilisateur, carte « Accès agents » (affiché une seule fois). Sans token valide ⇒ 401 ; détail : [`../architecture/07-security.md`](../architecture/07-security.md#mcp-tokens-par-utilisateur).
- Exemple de configuration : `{"mcpServers":{"tradeio":{"type":"http","url":"http://127.0.0.1:9003/mcp","headers":{"Authorization":"Bearer tio_mcp_…"}}}}`.
- Données utilisateur : 7 tools (cash et suivi), toujours celles du propriétaire du token ; socle commun `McpUserTools` (identité, erreurs).
- Dans un tool, l'utilisateur appelant est le `McpPrincipal` de `SecurityContextHolder` (thread d'exécution, requête par requête) : seule source du `userId`, jamais un paramètre de tool.

## Tools

Six groupes de tools, chacun enregistré via son propre `ToolCallbackProvider` dans `McpServerConfig` :

## PortfolioMcpTools (cash de l'utilisateur)

Montants en USD. Vaut aussi pour `TrackingMcpTools`. Lecture seule : aucun ordre, aucune synchronisation, aucun lien modifié (seules écritures : caches ; test `McpTrackingToolsTest#noToolWrites` sur tous les tools). Erreurs : JSON `{error, tool, message}`, sans pile ni message interne ; wallet d'autrui = wallet inconnu. Tout wallet cité dans une réponse porte `walletId` (pour filtrer), `wallet` (nom) et `exchange` (code de l'exchange) : un agent nomme l'exchange, jamais l'id seul.

| Tool | Réponse |
|---|---|
| `get_holdings(walletId?)` | `readAt`, totaux (`cashUsd` = stablecoins, `assetsUsd`, `totalUsd`, `dailySpendUsd`, `autonomyDays`), mêmes champs par wallet avec ses `assets`, `unreadable` (wallet + raison, hors totaux) |
| `get_links(assetSymbol?)` | liens non archivés : actif, wallet, `bagPercent`, `priority`, `baseAmountUsd` effectif, `executionMode`, `suspended` / `blockReason`, `route` |
| `get_fees(assetSymbol, amountUsd?)` | par wallet activé, lié ou non : `eligible`, `route`, jambes (`makerPct`, `takerPct`, `feeReadAt`, `stale`), `costPct` / `costUsd` (taker + spread + slippage), `unavailable` + raison |

- `get_fees` suppose l'USDC déjà sur le wallet (aucun solde lu, un wallet sans cash reste chiffré). Sans `amountUsd` : montant de base du lien, sinon taux seuls (route résolue sur 100 USD).
- Protection des exchanges (`McpCallGuard` : `get_holdings`, `get_fees`, `get_exposure`, `get_pnl`) : réponse rejouée 60 s, au plus 10 calculs par utilisateur et par minute, budget commun.
- Appels exchange d'un `get_fees`, par wallet : carnet public par jambe de chaque route candidate (non caché) ; frais du compte (cache 24 h, échec non caché) ; catalogue et historique D1 de l'éligibilité (caches existants).

## TrackingMcpTools (suivi de l'utilisateur)

| Tool | Réponse |
|---|---|
| `get_exposure(assetSymbol?, walletId?)` | exposition live globale, par wallet et par actif ; réglages de modulation effectifs (`bandMinPct` / `bandMaxPct`…) ; par lien : montant de base, preset, jeu actif, régime, `baseRates` (indicatifs, sans effet sur les ordres), `lastPassExposurePct` ; `nextPassAt`. La bande porte sur l'exposition globale, celle par wallet est indicative |
| `get_decisions(from?, to?, assetSymbol?, walletId?, limit?, page?)` | par lien et par jour : action, montant, raison de blocage, `why` (état stratégie, zone, multiplicateurs, journal de modulation), `execution` |
| `get_pnl(walletId?, period?)` | latent, réalisé (cumulé et période `7d`/`30d`/`90d`/`1y`/`all`), frais, détail par actif, `notCovered` |
| `get_transactions(walletId?, assetSymbol?, from?, to?, page?)` | trades avec frais, 50 par page, `total` / `nextPage`, `lastKnownTradeAt` |

- Défaut : 30 derniers jours UTC ; `get_decisions` 50 lignes (max 200).
- `execution` (dernier plan d'ordres du jour) : `REAL_EXECUTED` (au moins une étape exécutée), `REAL_NOT_EXECUTED`, `SIMULATION` (lien simulé ou mode global ≠ `LIVE`), `NO_ORDER`.
- `exposurePct` = actifs hors stables / valeur totale live ; `lastPassExposurePct` = vue du moteur (actifs liés + USDC, cf. [modulation](../architecture/08d-rainbow-modulation.md)). Les deux peuvent différer.
- Limites : dépôts / retraits non suivis ; `lastKnownTradeAt` = date du dernier trade connu, pas de l'import.

## HelpMcpTools (aide d'utilisation)

| Tool | Réponse |
|---|---|
| `list_help()` | `pages` : `id`, `titre`, `groupe`, `resume` des pages publiques |
| `get_help(id)` | `id`, `titre`, `markdown` ; `id` inconnu => erreur JSON |

Même source que la page Aide : `HelpService` (pages `public: true` de `docs/user/`, copiées sous `help/` au build). Aucune donnée utilisateur ; contenu public, donc jamais `docs/` tel quel (contrôles dans `HelpParser`). Décision : [aide utilisateur](../decisions/aide-utilisateur.md).

## TreeAnalysisMcpTools

| Tool | Description |
|---|---|
| `get_indicator` | Lit la valeur d'un indicateur pour un symbole |
| `evaluate_strategy` | Évalue une strategy |
| `get_opinion` | Calcule une `Opinion` pour un symbole+scope — même chemin que `GET /api/admin/decision/opinion` (`TreeAnalysisFacade` partagée) |

## DcaMcpTools

| Tool | Description |
|---|---|
| `calculate_dca` | Calcul DCA (`DcaCalculatorService`). Référence : `docs/etudes/etude-dca-tool-mcp.md` |

## MacroCalendarMcpTools

Patron commun aux deux tools : retour `String` JSON sérialisé à la main (jamais de `Map` directe), exceptions capturées via `toJsonOrError` (jamais d'exception qui remonte au client MCP), horloge injectée (`DomainClock`, jamais `Instant.now()` en dur).

| Tool | Description |
|---|---|
| `get_macro_calendar(fromDate, toDate, minImpact?)` | Liste les événements macro sur une fenêtre de dates (`toDate` inclusif jusqu'à 23:59:59.999 UTC), filtrable par impact minimal (`HOLIDAY`/`LOW`/`MEDIUM`/`HIGH`) |
| `check_macro_risk_window(windowHours, minImpact)` | Indique si une fenêtre à risque est active maintenant |

Sans credential résolue pour le calendrier, retourne une liste vide (pas une erreur). Erreurs de parsing de date → JSON `error:true`, jamais d'exception qui remonte (`MacroCalendarException` dédiée, distincte de `DcaException` malgré un patron de validation identique).

**Non branché automatiquement dans le pipeline de décision** au-delà de `MacroRiskWindowModulator` (modulation de confidence, voir [`architecture/05-external-providers.md`](../architecture/05-external-providers.md)) — ces deux tools sont avant tout un accès en lecture à la demande pour un agent externe.
