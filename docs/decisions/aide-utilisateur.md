---
statut: decision
sujet: aide utilisateur (docs/user, page Aide, MCP)
cree_le: 2026-12-18
modifié_le: 2026-12-18
empreinte: 4b9c39435e
---
# Aide utilisateur : une source, deux rendus

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Plan et lots : [étude](../etudes/etude-aide-utilisateur.md).

- **Source unique** : `docs/user/` (markdown, français seul). La page Aide et le MCP lisent le même service ; aucun texte d'aide ailleurs.
- **Page Aide** : rendu par une lib légère (`marked`) ; sommaire à gauche, n° 1 = « À quoi ça sert ? » (qui / quoi / comment / pourquoi, vulgarisé), n° 2 = « Ouvrir un compte chez un exchange », n° 3 = « Comment démarrer ? », puis un menu par type de page.
- **MCP** : tools `list_help` / `get_help`, lecture seule. Tout ce que le MCP renvoie est public : liste blanche `public: true`, jamais `docs/` tel quel (ni sécurité, exploitation, formules, seuils, presets calibrés, gaps, études, décisions, code).
- **Tenue** : toute modif d'écran ou d'usage => mise à jour de la page `docs/user/` concernée dans la même session.
- **Affiliation (2026-12-18)** : la page « Ouvrir un compte chez un exchange » liste les exchanges avec une description courte (familier, Pro, frais bas) et un lien d'inscription. Chaque lien d'affiliation est signalé « lien d'affiliation » (transparence), les liens sans affiliation « lien officiel, sans affiliation ». Les avantages de parrainage sont donnés comme indicatifs et à vérifier sur le site. Les liens viennent de Clem. Liste des prérequis KYC (pièce d'identité, selfie, justificatif de domicile, numéro fiscal) avant inscription.
