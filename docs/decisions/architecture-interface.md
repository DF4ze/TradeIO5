---
statut: decision
sujet: architecture-interface
cree_le: 2026-11-10
origine: memoire-claude-migree
modifié_le: 2026-12-11
empreinte: 9888cf27d8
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
- Accueil personnalisable (2026-12-06, TODO plus tard) : ajouter, supprimer, déplacer les widgets ; plusieurs formats d'un même widget (compact / moyen / exhaustif).
