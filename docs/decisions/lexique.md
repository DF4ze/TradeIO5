---
statut: decision
sujet: Lexique UX, vocabulaire unique des textes affichés
cree_le: 2026-12-31
modifié_le: 2026-12-31
empreinte: 6f2026bd30
---
# Lexique UX

> Décisions de Clem (tranchées). Appliquer à tout **texte affiché** (front `/app`, `docs/user/`, messages serveur, mails, notifications). Code, API, DB et tools MCP gardent leurs noms. Renommage de l'existant : [à faire](../known-gaps/priorites.md).

## Termes
| Terme | Sens | Ne pas écrire |
|---|---|---|
| **Exchange** | plateforme qui détient les fonds (Expert compris ; « Exchange de référence » pour la source des cours) | provider, wallet, portefeuille, plateforme |
| **Actif** | BTC, ETH, PAXG… | crypto (comme synonyme) |
| **Lien** | actif × exchange | binding |
| **Preset** | jeu de réglages nommé | jeu de réglages, jeu, jeu de paramètres |
| **Tendance** | régime du marché (onglet Expert compris) | Trend, régime |
| **Report** | montant repoussé au prochain achat | carry, reliquat |
| **Montant** / **Achat minimum** | montant d'un achat / seuil sous lequel il est reporté | mise |
| **Position** | quantité détenue | bag |
| **Prix moyen** | référence du gain | prix de revient |
| **Gain** | résultat | PnL, profit |
| **Réalisé** | gain encaissé (« réel » = ordres réels) | PnL réel |
| **Sans action** | décision du jour sans ordre | Rien à faire |
| **Transaction** | achat ou vente exécuté (ordre = demande envoyée) | trade |
| **Clé de trading** | clé qui permet de passer des ordres | clé écriture, clé TRADE |

## Règles
- **Vouvoiement** partout.
- **Seul cas bilingue** (manque de place), aucun autre sans décision :

| Phrases, aide, titres, libellés de réglages | Tags, puces, légendes, colonnes, boutons compacts |
|---|---|
| Haussier | Bull |
| Baissier | Bear |
| Indécis | Range |

- `UP` / `DOWN` / `RANGE` ne s'affichent jamais. Tag Bull / Bear : même couleur que Haussier / Baissier, avec infobulle.
- « Provider » reste admis en Administration pour les sources de données qui ne sont pas des exchanges.
