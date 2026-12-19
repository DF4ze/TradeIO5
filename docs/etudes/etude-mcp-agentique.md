---
statut: journal
sujet: MCP agentique, mini roadmap (données utilisateur en lecture seule)
modifié_le: 2026-12-18
empreinte: 105fa7268a
---
# MCP agentique — roadmap

Cadrage et TODO : [études à mener, tour du MCP](../known-gaps/etudes-a-mener.md). Lots 0 à 3 faits et déployés ; tests réels : [reliquats](../known-gaps/mcp-reliquats.md).

Invariants : lecture seule ; `userId` issu du token, jamais paramètre d'un tool ; aucune clé d'exchange dans une réponse ; réponses compactes.

| Lot | Contenu | Fini quand | DB |
|---|---|---|---|
| 0. Socle | Spring AI 1.0.9 => 1.1.x, SSE => Streamable HTTP ; prototype : identité du user visible dans le thread du tool | Fait : 6 tools OK sur l'appli locale ; prototype concluant (`SecurityContextHolder`) | non |
| 1. Auth | token par user (hashé, révocable), filtre `Bearer`, `/mcp` authentifié, génération / révocation dans les réglages, config des clients | Fait : appel sans token => 401 (`McpSecurityTest`) | oui (`V44` => recette) |
| 2. Cash | `get_holdings`, `get_links`, `get_fees` (+ devis de route) ; cache des soldes | Fait : isolation entre users (`McpPortfolioToolsTest`) ; reste à jouer « comment répartir mon cash ? » avec un agent réel | non |
| 3. Suivi | `get_exposure`, `get_decisions`, `get_pnl`, `get_transactions` (paginés, sans sync) | Fait : `McpTrackingToolsTest` (aucun des 13 tools n'écrit) ; reste à jouer avec un agent réel | non |
| Après v1 | ouverture Internet (HTTPS, OAuth) | à étudier | — |

Ordre strict : 0 => 1 => 2 => 3. Aucune donnée utilisateur exposée avant le lot 1.
