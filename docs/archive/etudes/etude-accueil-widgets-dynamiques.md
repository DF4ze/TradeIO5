---
statut: archivé
sujet: Étude — Accueil personnalisable (widgets dynamiques, tailles, catalogue, animation)
archivé_le: 2026-12-12
raison: Décisions reprises dans architecture/11a-front-pages.md et decisions/architecture-interface.md (accueil personnalisable livré)
cree_le: 2026-12-11
modifié_le: 2026-12-12
empreinte: c71eb7d291
---
# Étude — Accueil personnalisable : widgets dynamiques

> ⚠ **ARCHIVÉ le 2026-12-12** — Décisions reprises dans architecture/11a-front-pages.md et decisions/architecture-interface.md (accueil personnalisable livré). Ne jamais lire comme référence de l'état courant.

Origine : [`../decisions/architecture-interface.md`](../../decisions/architecture-interface.md) (« Accueil personnalisable », TODO) et [`../known-gaps/front-gaps.md`](../../known-gaps/front-gaps.md). Page actuelle : [`../architecture/11a-front-pages.md`](../../architecture/11a-front-pages.md) (`/app`).

## 1. Verdict : faisable, sans refonte

L'accueil est **déjà** un assemblage de widgets indépendants :
- `page-home.js` : une fonction `xxxCard()` par widget, construite via `ui.widget(title, loader, render, opts)` (chargement isolé, erreur isolée, `card.reload()`).
- Liste figée dans `TIO.start` (`cards = [...]`, + 4 widgets si Avancé, `feesCard` en bas) ; grille CSS `.grid--3` (1 / 2 / 3 colonnes), `span-all` = pleine largeur.
- Déjà amorcé : `journalView(cells, format)` isolé pour recevoir un format compact / moyen / exhaustif.

=> Le travail = **remplacer la liste figée par une liste issue d'un layout utilisateur** + un registre de widgets + un mode édition. Aucun changement backend métier ; 1 table, 2 endpoints.

## 2. Modèle

### 2.1 Registre de widgets (front, `home-widgets.js`)
Une entrée par widget : `id` stable, titre, description courte (catalogue), `sizes` supportées, `defaultSize`, `build(size, ctx)` -> nœud `ui.widget`. Pas de filtre par mode d'affichage : tous les widgets sont proposés (décision du 2026-12-11).

| id | Widget actuel | Tailles pressenties |
|---|---|---|
| `patrimoine` | Patrimoine | S : total + variation · M : + courbe · L : + période, notes |
| `profits` | Profits | S : total · M : réalisé / latent / total · L : + période, frais |
| `holdings` | Détail par actif | M : top 5 · L : tout, dépliable |
| `exposure` | Exposition | S : camembert + quelques chiffres · M : + détail des actifs · L : + bandes d'exposition (zone libre) et détail par exchange (décision 2026-12-11) |
| `price-vs-avg` | Prix moyen vs cours | S : 1 ligne / actif · M/L : barres |
| `transactions` | Transactions | M : 5 dernières · L : grille complète + Actualiser |
| `decisions-today` | Décisions du jour | S : compteurs · M : liste groupée |
| `journal` | Journal de décisions | S : 7 j · M : 30 j · L : 30 j + légende + détail |
| `cash` | Cash et autonomie | S : autonomie · M : + camembert |
| `free-zone` | Zone libre | M · L (voisin d'`exposure` : en XL l'un pourrait englober l'autre, à voir sur maquettes) |
| `power`, `bias` | Puissance, Biais | S · M |
| `carry` | Reporté | S · M |
| `fees` | Frais | M · L |

Le tableau est indicatif : le contenu de chaque widget par taille sera défini widget par widget sur maquettes (lot 4) ; une taille **XL** pourra s'ajouter si une fusion (Exposition + Zone libre) le justifie.

Taille = **variante de rendu** (contenu) **et** emprise dans la grille ; pas un simple zoom (logique Android).

### 2.2 Grille
- Grille 12 colonnes logiques, emprises par taille : **S = 1 col** (1/3 sur PC), **M = 2 col**, **L = pleine largeur**. Mobile (< 640 px) : tout en 1 colonne, S peut passer en **demi-largeur** (2 S côte à côte = tuiles chiffres).
- Ordre = **liste ordonnée** (pas de coordonnées x/y libres). `grid-auto-flow: dense` comble les trous => réassemblage automatique, layout identique PC / mobile sans double paramétrage.
- Hauteur : libre (contenu). Pas de redimensionnement vertical (source de bugs, peu de valeur).

### 2.3 Layout utilisateur
```json
{ "version": 1, "widgets": [ { "id": "patrimoine", "size": "L", "params": { "period": "30d" } }, { "id": "journal", "size": "M" }, ... ] }
```
- Absent => **layout par défaut du mode d'affichage** : un template commun Simple, un template commun Avancé (= l'accueil actuel de chaque mode : aucune régression).
- Dès que l'utilisateur a enregistré un layout, changer de mode Simple / Avancé ne touche plus l'accueil. « Réinitialiser » le ramène au template de son mode.
- `params` : choix faits dans le widget (période du Patrimoine, des Profits…) persistés avec le layout. Pas d'écran de réglage de widget : c'est la taille qui fait varier l'information.
- Le mode d'affichage ne filtre jamais l'accueil.
- Widget inconnu (supprimé du code) ignoré ; nouveau widget du code **non ajouté d'office** (pastille « Nouveau » dans le catalogue).
- `version` => migration du JSON côté front si le format évolue.

## 3. Stockage / API

En base (décision 2026-12-11) : un layout unique pour tous les appareils exclut cookie et `localStorage` (propres à un navigateur ; cookie envoyé à chaque requête, ≤ 4 Ko).
- Table **générique** `user_ui_pref` (`user_id`, `pref_key`, `value_json` TEXT, `updated_at` ; PK `user_id + pref_key`) — migration Flyway `V36__user_ui_pref.sql` (idempotente). Clé `home.layout` ; réutilisable pour d'autres préférences d'affichage à synchroniser entre appareils.
- `GET /api/user/ui-prefs/{key}` -> valeur ou 404 (=> template du mode). `PUT` : clés en liste blanche ; pour `home.layout`, validation (ids connus, tailles supportées, pas de doublon, ≤ 30 entrées, `params` bornés, JSON ≤ 8 Ko) ; 400 `VALIDATION` sinon. `DELETE` = « Réinitialiser l'accueil ».
- Écriture seulement au « Terminé » (et au changement d'un `params`, temporisé). Copie locale en `localStorage` pour un affichage immédiat, remplacée par la réponse serveur.
- Mode démo (`?demo=1`) : en mémoire de page, jamais persisté.

## 4. UX

### 4.1 Entrée en mode édition
- Bouton **« Personnaliser »** (icône crayon) dans l'en-tête de page + **appui long** sur un widget (mobile, 500 ms, vibration `navigator.vibrate` si dispo).
- Mode édition : widgets légèrement réduits (`scale(.98)`), contour pointillé, **légère oscillation** désactivée si `prefers-reduced-motion`. Données toujours visibles (on voit ce qu'on range), interactions internes (périodes, dépliage) **neutralisées**.
- Barre fixe en bas : `Annuler` · `+ Ajouter un widget` · `Terminé`. Sauvegarde au `Terminé` (pas à chaque geste) ; `Annuler` restaure l'ordre d'entrée.

### 4.2 Par widget (en édition)
- Poignée de déplacement (⋮⋮) en haut à gauche ; tout le widget est glissable.
- Sélecteur de taille **S · M · L** (segmenté, seulement les tailles supportées) : changement immédiat, animé.
- **✕ Retirer** (pas de confirmation : `Annuler` + toast « Widget retiré · Annuler » 5 s).
- Accessibilité : poignée focusable, **flèches ↑ ↓** = monter / descendre, `Espace` = prendre / déposer, annonce `aria-live` (« Journal, position 3 sur 9 »). Obligatoire : le glisser n'est pas accessible seul.

### 4.3 Catalogue (« + Ajouter un widget »)
- **Tiroir** (feuille en bas d'écran sur mobile, panneau latéral droit sur PC) plutôt qu'une page : l'utilisateur garde son accueil sous les yeux.
- Une carte par widget : titre, 1 phrase, **aperçu à données fictives** par taille (réutiliser les jeux `demo.js` : mêmes formes que l'API, zéro appel réseau) ; onglets S / M / L sur l'aperçu.
- Ajout : clic « Ajouter » (en fin de grille, scroll + flash) **ou** glisser depuis le tiroir vers une position (PC).
- Widgets déjà présents : badge « Déjà sur l'accueil » (une seule instance par widget, pas de multi-instances).

### 4.4 Animation de réassemblage
- Technique **FLIP** maison (First / Last / Invert / Play) : mémoriser `getBoundingClientRect()` de chaque carte, appliquer le nouvel ordre / la nouvelle taille, calculer le delta, `transform` inverse puis transition vers 0 (`transform 220ms cubic-bezier(.2,.8,.2,1)`). Les autres widgets glissent vers leur nouvelle place à chaque survol de position.
- Alternative native : **View Transitions API** (`document.startViewTransition` + `view-transition-name` par widget) ; Chrome/Edge/Safari récents, Firefox partiel => FLIP comme base, VT éventuellement en bonus. Recommandation : FLIP seul (une seule implémentation, ~120 lignes, contrôle total).
- Widget en cours de glisse : « fantôme » qui suit le doigt (`position: fixed`, ombre, léger tilt), emplacement réservé = carte vide pointillée de même taille.
- Glisse via **Pointer Events** (souris + tactile + stylet unifiés), `touch-action: none` sur la poignée seule (le scroll de page reste possible ailleurs), **auto-scroll** quand le fantôme approche du bord.
- `prefers-reduced-motion` : pas d'oscillation, transitions réduites à un fondu court.

### 4.5 Lib ou maison ?
| Option | + | − |
|---|---|---|
| **Maison (Pointer Events + FLIP)** | 0 dépendance, règles du projet respectées (pas d'`innerHTML`), sur mesure grille dense + tailles | ~300 lignes à écrire / tester |
| SortableJS (MIT, ~45 Ko, vendor local) | robuste, tactile éprouvé, animation intégrée | animation moins fine avec emprises variables ; une dépendance de plus |
| Gridstack.js | resize, coordonnées x/y | lourd, modèle x/y incompatible avec le choix « liste + dense », style à surcharger |

Recommandation : **maison**. Repli : SortableJS en `vendor/` si le tactile pose problème.

## 5. Impact code

- `page-home.js` : chaque `xxxCard()` -> `build(size)` ; extraction des variantes S/M/L (le gros du travail, widget par widget, livrable progressivement : un widget sans variante n'expose que sa taille actuelle).
- `ui.widget` : nouvel `opts.size` -> classe `w-s|w-m|w-l` (remplace `span`/`hero` pour l'accueil) ; `dataset.widgetId`.
- Nouveaux : `home-widgets.js` (registre + défaut), `home-editor.js` (mode édition, drag, FLIP, tiroir), CSS (`.w-*`, `.editing`, fantôme, tiroir).
- Sélecteur de portefeuille : reste global en tête (hors widgets) ; `onSelect` inchangé.
- Back : entité + repo + service + contrôleur + V36 + tests (validation, défaut, isolation user).
- `AppPageControllerTest` (interdiction `innerHTML`…) couvre déjà les nouveaux fichiers.
- Doc à mettre à jour à l'implémentation : `11a-front-pages.md` (`/app`), `11-front-app.md` (code statique), `api/rest-expert-portfolio.md` (endpoints préférences), `inventaire-options-affichage.md`.

## 6. Plan par lots

| Lot | Contenu | Valeur |
|---|---|---|
| 1 | Registre + layout persisté (table, API) + rendu depuis le layout ; défaut = accueil actuel ; mode édition **sans glisser** : ↑ ↓, ✕, réinitialiser | personnalisation utilisable, accessible |
| 2 | Glisser-déposer Pointer Events + FLIP + auto-scroll + appui long mobile | le « effet Android » |
| 3 | Catalogue en tiroir avec aperçus démo | découverte des widgets |
| 4 | Tailles S/M/L : variantes widget par widget (commencer par Patrimoine, Profits, Journal, Cash, Exposition) | modulations |

## 7. Tranché (2026-12-11) — détail dans [`../decisions/architecture-interface.md`](../../decisions/architecture-interface.md)
Tous les widgets proposés (pas de filtre de mode) · un layout pour tous les appareils, stocké en base · pas de multi-instances ni d'écran de réglage : la taille porte l'information · `params` du widget persistés · défaut = template commun par mode d'affichage, sans effet du mode une fois le layout personnalisé · tuiles S en demi-largeur sur mobile (à valider au rendu) · le guide de première visite présente « Personnaliser ».

## 8. Reste ouvert
1. Contenu de chaque widget par taille : maquettes widget par widget (dont Exposition / Zone libre : fusion en XL ?).
