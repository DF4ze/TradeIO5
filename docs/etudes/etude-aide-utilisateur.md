---
statut: journal
sujet: aide utilisateur, plan technique et lots
cree_le: 2026-12-18
modifié_le: 2026-12-18
empreinte: d1cfbc5bf9
---
# Étude : aide utilisateur (docs/user)

Décisions : [aide utilisateur](../decisions/aide-utilisateur.md). Contexte : [premier accès](../decisions/architecture-interface.md), [MCP](../known-gaps/etudes-a-mener.md).

## Architecture

```
docs/user/*.md  -- build (`<resources>` Maven, targetPath help/) -->  jar
        HelpService (seul lecteur, liste blanche public: true)
          |-- REST  GET /api/help, /api/help/{id}  --> page /app/help (marked)
          '-- MCP   list_help / get_help
```

- Pas de copie dans le repo : le `pom.xml` (`<resources>`, vu aussi par le build IntelliJ) embarque `docs/user/*.md` (hors `README.md`) sous `help/`.
- En-tête de chaque page : `statut: courant`, `sujet`, `id`, `titre`, `groupe`, `ordre`, `résumé`, `public`. `public: false` = brouillon, jamais servi.
- `docs/user/README.md` = index pour la charte, jamais servi.

## Lots
État (2026-12-18) : lots 1 à 4 faits et testés (`HelpParserTest`, `HelpServiceTest`, `HelpContentGuardTest`, `HelpMcpToolsTest`) ; lot 5 : les 11 pages (dont l'Espace Expert) sont rédigées en détail et `public: true` (page « Ouvrir un compte » publiée ; liens d'affiliation OKX / One Trading / Revolut X à fournir par Clem, d'ici là liens officiels marqués « sans affiliation » ; relecture de Clem à faire ; reste : liens depuis l'accueil de démarrage et les infobulles).
1. `HelpService` (lecture classpath, parsing en-tête, liste blanche) + tests de garde : en-tête valide, `id` unique, aucun lien vers `docs/` hors `user/`, aucun HTML brut, liste de mots interdits (formules, seuils, presets calibrés).
2. REST lecture (utilisateur connecté) : liste (id, titre, groupe, ordre, résumé) et contenu markdown.
3. Page `/app/help` : sommaire gauche groupé (1 = À quoi ça sert ?, 2 = Ouvrir un compte, 3 = Comment démarrer ?), contenu rendu par `marked` (copie locale dans `static/assets/vendor`, pas de CDN), ancres internes, mobile = sommaire repliable.
4. MCP `list_help` / `get_help` (+ [mcp-tools](../api/mcp-tools.md), même service, mêmes tests de garde).
5. Rédaction des pages (`public: true` après relecture de Clem) ; liens depuis le guide de premier accès et les infobulles.

Pas de modif DB (pas de Flyway). Vérifier que `doc_police index` conserve les clés d'en-tête propres à `docs/user/`.

## Pages prévues
| ordre | id | groupe |
|---|---|---|
| 1 | `demarrer` | Démarrer |
| 2 | `accueil` | Pages |
| 3 | `actifs-geres` | Pages |
| 4 | `fiche-actif` | Pages |
| 5 | `journal` | Pages |
| 6 | `reglages` | Pages |
| 7 | `exchanges` | Pages |
| 8 | `macro` | Pages |
| 9 | `agents-mcp` | Agents |
