---
statut: gap
sujet: MCP agentique, tests à jouer et reliquats
modifié_le: 2026-12-16
empreinte: a81fc012a0
---
# MCP agentique : reliquats

Exposé aujourd'hui : [`../api/mcp-tools.md`](../api/mcp-tools.md). Lots et suite : [roadmap](../etudes/etude-mcp-agentique.md).

## À tester en local (poste de Clem)

1. Lancer l'appli locale (JetBrains) ; vérifier que `V44` s'est appliquée.
2. Réglages utilisateur, carte « Accès agents » : créer un token.
3. Configurer le plugin `tradeio5-mcp` : transport `http`, URL `/mcp`, `Authorization: Bearer …` (le token n'est écrit ni dans le repo ni dans une doc).
4. Demander à l'agent : « comment répartir mon cash entre mes plateformes ? » => soldes, liens et coût par plateforme obtenus par le MCP seul.
5. Comparer `get_holdings` à l'accueil (cash, total, autonomie) et `get_fees` au devis de l'appli sur un lien.
6. Vérifier : aucun wallet en erreur de chargement (données MySQL réelles), `get_fees` répété => réponse rejouée, puis refus au-delà du budget.
7. Demander : « pourquoi ce montant aujourd'hui, et où en est mon PnL ? » => réponse par le MCP seul ; aucun « Erreur interne » (chargements paresseux) sur `get_exposure`, `get_decisions`, `get_pnl`, `get_transactions`.
8. Comparer `get_pnl` à l'accueil et `get_decisions` au Journal.

Les tests automatiques (`McpPortfolioToolsTest`, `McpTrackingToolsTest`) simulent les exchanges : aucun appel réel n'a encore été joué.

## Déploiement

**TODO (Clem)** : jouer le test MCP local ci-dessus avant la prod.

Lots 0 à 3 non déployés. `V44__token_mcp` => recette obligatoire ([recette](../operations/recette.md)), suite complète avant la prod.

## Limites connues

- `McpCallGuard` borne par utilisateur, en mémoire ; pas de plafond global tous utilisateurs.
- `autonomyDays` suit le calcul de l'appli : liens désactivés compris ; avec un wallet illisible, l'autonomie globale est sous-estimée (sa dépense compte, pas son cash).
- Date du dernier import des trades non stockée : `get_transactions` ne donne que le dernier trade connu (l'ajouter demande une modif DB).
