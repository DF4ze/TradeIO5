---
statut: decision
sujet: architecture-interface
cree_le: 2026-11-10
origine: memoire-claude-migree
modifié_le: 2026-12-29
empreinte: b54468d772
---
# architecture-interface

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Le "comment c'est fait" est dans architecture/.

- Mobile-first ; admin séparé ; Lightweight Charts ; widgets V1 ; charte style B dark first.
- Pages : Actifs gérés, Journal, Réglages, Fiche actif, Landing publique.
- Logo : wordmark avec pastille "IO" (E3), tuile D2.
- Répartition d'investissement : UX dédiée.
- Onboarding exchanges : comparateur de frais, montants en $ jamais €.
- Accueil (2026-12-06) : le widget « Journal de décisions » (calendrier, un jour par case) est ajouté à la page d'accueil de `/app`.
- Journal de décisions (2026-12-06) : « renforcé » = achat déclenché ×3 (pas un seuil de montant) ; un jour avec un achat (ou renforcé) et une vente = case coupée en diagonale ; « bloqué » est une catégorie à part ; plan expiré / en échec = « sans action ». Le signal persiste désormais `buyKind` / `multZone` pour pouvoir le dire.
- Premier accès (2026-12-06) : un nouvel utilisateur ne doit pas arriver sur une page d'accueil vide. Guide intégré, fenêtre par-dessus l'app, à la toute 1re visite : amène d'abord aux providers (en ajouter un), puis aux actifs, etc. Ensuite, page(s) d'aide pour comprendre le fonctionnement à la demande. Chaque exchange (OKX, Kraken) a son tutoriel de création de clé API (permissions à cocher, retraits désactivés, restriction d'IP).
- Charte (2026-12-11) : **barre = limite, rond = position actuelle** (pistes, bandes, curseurs en lecture seule). **Infobulles préférées aux textes permanents** : légendes, explications et notes passent en infobulle (titre du widget ou libellé), le widget ne garde que l'essentiel.
- Accueil personnalisable (2026-12-11, implémenté 2026-12-12) : tous les widgets proposés au catalogue, sans filtre par mode d'affichage ; un seul layout pour tous les appareils ; une instance par widget, pas d'écran de réglage : c'est la taille (S / M / L) qui fait varier l'information (ex. Exposition : S = camembert + quelques chiffres, M = + détail des actifs, L = + bandes d'exposition et détail par exchange) ; les choix faits dans un widget (période…) sont persistés avec le layout ; layout stocké en base (pas de cookie : il doit suivre l'utilisateur sur tous ses appareils) ; défaut = template commun par mode d'affichage (Simple / Avancé), le changement de mode n'a plus d'effet une fois le layout personnalisé ; contenu par taille à définir widget par widget sur maquettes (Exposition et Zone libre voisins : fusion possible en XL) ; tuiles S en demi-largeur sur tablette, pleine largeur sur mobile (< 600 px, validé au rendu) ; le guide de première visite présente « Personnaliser » ; au tactile (2026-12-29), le déplacement par la poignée est expliqué par un bandeau en mode édition jusqu'à « Compris » (mémorisé en base), pas par une popup. Étude : [`../etudes/etude-accueil-widgets-dynamiques.md`](../archive/etudes/etude-accueil-widgets-dynamiques.md).
- Macro (2026-12-13, **1er jet à valider**) : page dédiée `/app/macro` (onglet du menu) pour le détail ; le widget d'accueil reste un résumé avec un lien. Lecture seule. Pas de score affiché tant que ses poids ne sont pas décidés (poids validés : voir Interprétation du marché). La page montre le Fear & Greed et les avis extraits des vidéos YouTube suivies, à tous les utilisateurs connectés.
- Interprétation du marché (2026-12-13) : **verdict par bloc et note globale pondérée** (poids validés), points à surveiller ; périmètre BTC + macro ; information seule, visible de tous les connectés. **Rapport journalier archivé** (un prompt dédié, pour l'historique) et **version vulgarisée à la demande avec cache** (rafraîchissement contrôlé). Modèle LLM de la veille média. Widgets d'accueil dédiés. Plus-value à évaluer à l'usage. **Deux jauges continues -1 → +1, Macro et Crypto/BTC**, destinées à alimenter le Rainbow ; d'abord en observation. État : [`../architecture/17-lecture-marche.md`](../architecture/17-lecture-marche.md).
- Profil `dev` : liseré rouge de 6 px autour de toutes les pages (`dev-frame.css`, variable Thymeleaf `devFrame`), pour ne pas confondre avec la prod.
