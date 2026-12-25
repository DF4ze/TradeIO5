---
statut: charte
sujet: Charte de conservation de la documentation
modifié_le: 2026-12-25
empreinte: b3d7b1f1b8
---
# Charte de conservation

## Types (`statut` en en-tête)
| statut | Rôle | Cycle de vie |
|---|---|---|
| `courant` | état vérifié (architecture/, api/, operations/) | mis à jour avec le code ; contenu obsolète supprimé |
| `decision` | position tranchée de Clem (decisions/) | modifiée seulement sur nouvelle décision |
| `gap` | reste à faire (known-gaps/) | retiré une fois fait |
| `journal` | étude/calibration datée | archivée une fois sa décision reprise ailleurs |
| `archivé` | historique | jamais référence ; indexé dans `archive/README.md` |
| `index`/`charte` | README, CHARTE | — |

## En-tête
Géré par script (`doc_police.py index`) : `modifié_le`, `empreinte` (ne pas éditer). Par défaut, `index` ne réécrit que les docs modifiés ou non suivis (git) ; `index --all` réécrit tout. `index` ne sert pas à chercher. Géré à la main : `statut`, `sujet`, `vérifié_le` (jamais automatique : atteste un contrôle code ↔ doc), `remplacé_par`.

## Règles
- Pas de doc orpheline : tout `.md` est accessible depuis `docs/README.md` en ≤ 3 clics.
- Pas de lien cassé. Déplacer = `doc_police.py archive` (réécrit les liens).
- Taille cible 3–15 Ko ; > 20 Ko => à scinder. Profondeur max 2.
- Pas d'historique dans les docs courants. Une décision n'est écrite qu'à un seul endroit.
- Étude : archivée quand elle n'est plus modifiée depuis > 60 j et que sa décision est reprise.
- Un `vérifié_le` > 60 j est signalé (STALE).

## Police hebdomadaire
Commence par `doc_police.py index --all` (docs déjà commités : datés du dernier commit).

Le `README.md` racine (vitrine du projet) est relu à chaque passage : ses affirmations (stack, périmètre, exécution des ordres, licence, démarrage) doivent rester conformes à `architecture/`, `decisions/` et au `pom.xml` ; il renvoie vers `docs/README.md` sans dupliquer. Tout écart => correction de la phrase fausse (cadrage minimal) ou proposition numérotée.

Les corrections (liens, archivage, scission, correction d'un fait périmé) sont appliquées directement sur `master` (seul développeur). **Exception : doc récente** (`modifié_le` < 7 j ou modification non commitée), possiblement en cours d'usage dans une autre conversation => ne pas la toucher (ni la réécrire, déplacer ou scinder), proposer. Aucune suppression de doc ; `vérifié_le` seulement après contrôle code ↔ doc ; baseline sur accord de Clem. Baseline : `.doc-police/baseline.json`.
