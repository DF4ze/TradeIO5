---
statut: gap
sujet: MCP agentique, tests à jouer et reliquats
modifié_le: 2026-12-16
empreinte: d830c22b96
---
# MCP agentique : reliquats

Exposé aujourd'hui : [`../api/mcp-tools.md`](../api/mcp-tools.md). Lots et suite : [roadmap](../etudes/etude-mcp-agentique.md).

## Tests à jouer (sur le poste de Clem)

1. Lancer l'appli locale (JetBrains) ; vérifier que `V44` s'est appliquée.
2. Réglages utilisateur, carte « Accès agents » : créer un token.
3. Configurer le plugin `tradeio5-mcp` : transport `http`, URL `/mcp`, `Authorization: Bearer …` (le token n'est écrit ni dans le repo ni dans une doc).
4. Demander à l'agent : « comment répartir mon cash entre mes plateformes ? » => soldes, liens et coût par plateforme obtenus par le MCP seul.
5. Comparer `get_holdings` à l'accueil (cash, total, autonomie) et `get_fees` au devis de l'appli sur un lien.
6. Vérifier : aucun wallet en erreur de chargement (données MySQL réelles), `get_fees` répété => réponse rejouée, puis refus au-delà du budget.

Les tests automatiques (`McpPortfolioToolsTest`) simulent les exchanges : aucun appel réel n'a encore été joué.

## Déploiement

Lots 0 à 2 non déployés. `V44__token_mcp` => recette obligatoire ([recette](../operations/recette.md)), suite complète avant la prod.

## Reliquats pour le lot 3

- Sortir l'identification de l'appelant et la gestion d'erreur de `PortfolioMcpTools` dans une base commune.
- `get_pnl` lit les soldes live => le faire passer par `McpCallGuard`.
- `get_transactions` : le service plafonne à 300 lignes sans pagination.

## Limites connues (lot 2)

- `McpCallGuard` borne par utilisateur, en mémoire ; pas de plafond global tous utilisateurs.
- `autonomyDays` suit le calcul de l'appli : liens désactivés compris ; avec un wallet illisible, l'autonomie globale est sous-estimée (sa dépense compte, pas son cash).

## Outil doc

- `doc_police.py index` ajoute un second en-tête à `architecture/08d-rainbow-modulation.md` au lieu de mettre à jour l'existant : cause à corriger.
