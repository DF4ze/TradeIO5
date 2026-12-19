---
statut: gap
sujet: MCP agentique, tests à jouer et reliquats
modifié_le: 2026-12-18
empreinte: 66c551a1c1
---
# MCP agentique : reliquats

Exposé aujourd'hui : [`../api/mcp-tools.md`](../api/mcp-tools.md). Lots et suite : [roadmap](../etudes/etude-mcp-agentique.md).

## Tests réels joués (2026-12-18, MCP de prod via redirection de port)

Tools appelés par le plugin `tradeio5-mcp` (Bearer) : `get_holdings`, `get_links`, `get_exposure`, `get_decisions`, `get_pnl`, `get_transactions`, `get_fees`.

- Aucun « Erreur interne » ; aucun wallet illisible (`unreadable` vide) : chargements paresseux OK.
- Cohérence interne : total = somme des wallets, cash et dépense quotidienne = somme des wallets, exposition = actifs / total, quantités `get_pnl` = holdings.
- Rejeu 60 s : `get_holdings` et `get_fees` répétés => même `readAt` / `feeReadAt`.
- Un agent répond « répartir mon cash », « pourquoi ce montant » et « où en est mon PnL » par le MCP seul.

Non vérifié par l'agent (comparaison à l'interface) : `get_holdings`/`get_pnl` vs accueil, `get_fees` vs devis appli, `get_decisions` vs Journal ; refus au-delà du budget d'appels `get_fees`.

## Déploiement

Lots 0 à 3 déployés (`V44__token_mcp`).

## Limites connues

- `McpCallGuard` borne par utilisateur, en mémoire ; pas de plafond global tous utilisateurs.
- `autonomyDays` suit le calcul de l'appli : liens désactivés compris ; avec un wallet illisible, l'autonomie globale est sous-estimée (sa dépense compte, pas son cash).
- Date du dernier import des trades non stockée : `get_transactions` ne donne que le dernier trade connu (l'ajouter demande une modif DB).

## TODO : suivi des dépôts et retraits

Constat (2026-12-18) : `get_pnl` signale `incomplete` pour ETH, BTC, BNB et PAXG, car des ventes dépassent les achats connus. Cause : les dépôts et retraits (transferts entre plateformes, cf. migration des actifs) ne sont pas suivis => quantités / prix moyen / PnL faussés.

À étudier puis décider (avec Clem) :
- source des mouvements (API exchange : historique dépôts/retraits, saisie manuelle, ou les deux) ;
- impact sur prix moyen d'achat et PnL (un transfert ne doit être ni un achat ni une vente) ;
- impact sur `get_transactions`, `get_fees` (frais de retrait) et le flag `incomplete` ;
- lien avec les chemins d'achat / passerelles ([exécution réelle](../architecture/14-execution-reelle.md)).
