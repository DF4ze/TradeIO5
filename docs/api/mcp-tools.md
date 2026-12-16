---
statut: courant
vérifié_le: 2026-12-02
modifié_le: 2026-12-16
empreinte: eeeb5063d3
---
# Tools MCP exposés

Vérifié le : 2026-12-16 (`configuration/McpServerConfig`, `service/tree/api/mcp/TreeAnalysisMcpTools`, `service/dca/DcaMcpTools`, `service/tree/macro/MacroCalendarMcpTools`).

Serveur MCP **Streamable HTTP** (`spring-ai-starter-mcp-server-webmvc`, Spring AI 1.1.x), type `SYNC`, endpoint `/mcp` (pas de SSE).

## Connexion et identité

- Client : transport `http`, URL `http://<hôte>:<port>/mcp` (prod via tunnel SSH : `http://127.0.0.1:9003/mcp`), en-tête `Authorization: Bearer tio_mcp_…`. Agents locaux uniquement.
- **Token** : un par agent, créé / révoqué par l'utilisateur dans Réglages utilisateur, carte « Accès agents » (affiché une seule fois). Sans token valide ⇒ 401 ; détail : [`../architecture/07-security.md`](../architecture/07-security.md#mcp-tokens-par-utilisateur).
- Exemple de configuration : `{"mcpServers":{"tradeio":{"type":"http","url":"http://127.0.0.1:9003/mcp","headers":{"Authorization":"Bearer tio_mcp_…"}}}}`.
- Aucun tool n'expose aujourd'hui de donnée utilisateur ([cadrage](../known-gaps/etudes-a-mener.md)).
- Dans un tool, l'utilisateur appelant est le `McpPrincipal` de `SecurityContextHolder` (thread d'exécution, requête par requête) : seule source du `userId`, jamais un paramètre de tool.

## Tools

Trois groupes de tools, chacun enregistré via son propre `ToolCallbackProvider` dans `McpServerConfig` :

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
