---
statut: decision
sujet: modulation-exposition-puissance
cree_le: 2026-11-10
origine: memoire-claude-migree
modifié_le: 2026-12-30
empreinte: 426dcba751
---
# modulation-exposition-puissance

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Le "comment c'est fait" est dans architecture/.

- Bande d'exposition min/max ; marge m = 25 % de la largeur de bande.
- Puissance 0.25–2 ; biais β ±0.5 ; G=2 (réglable admin).
- Retour dans la bande (2026-11-14, remplace « aucun ordre REBALANCE » ; mécanisme C codé en lot 1, moteur éteint par défaut : [`08d`](../architecture/08f-rainbow-retour-bande.md) ; API et écran : lot 2 codé, éteint par défaut ; cf. [étude](../etudes/etude-protocole-calibrage-couches.md) §5) : hors bande, deux mécanismes cumulés, à la vente comme à l'achat (sens inverse).
  - **A** bornes du Rainbow décalées selon le dépassement (le Rainbow déclenche plus tôt de lui-même) : **non retenu pour l'instant** (2026-12-08), idée conservée : [chantiers ouverts §13](../known-gaps/rainbow-dca-chantiers-ouverts.md).
  - **C** retour demandé par l'utilisateur au changement de bande, deux modes : **immédiat**, ou **prix limite X** (« à ce prix, je dois être revenu dans l'exposition demandée » : paliers à mesure que le prix va vers X ; s'il s'arrête avant, le reste du bag / du cash est gardé).
  - Pas d'échéance en jours : contraire au principe (on garde tant que la perte maximale acceptée n'est pas atteinte).
  - X vient de l'utilisateur au moment où il modifie sa bande : saisi en prix ou en % de mouvement (une tolérance, comme un slippage sur sa demande). **0 % = régulation immédiate** (le mode immédiat n'est que ce cas).
  - Précisions (2026-12-06) :
    - **Plafonds dédiés** aux ordres de retour (absolus, réglables par l'admin, distincts du DCA). « Faire le max » chaque jour dans ces plafonds, le reste est repris les jours suivants ; pas de stock de reliquat : l'ordre du jour = écart à la cible recalculé à chaque clôture D1 sur l'exposition réelle (une chute du prix n'invalide rien).
    - **Priorité** : le retour l'emporte sur un signal Rainbow de sens opposé ; même sens : le plus grand des deux, sans cumul.
    - **Annulation automatique** quand l'exposition revient dans la bande (élargissement de la bande ou mouvement du prix) ; changement de bande en cours = ancienne demande annulée, nouvelle demande proposée.
    - **Déclenchement** au changement de bande, après un aperçu (quantité, plafonds, étalement estimé « ≈ Y $ sur X jours », estimation dépendante du cours) puis confirmation ; kill switch, lien exécutable et confirmé exigés, liens en simulation exclus du réel.
    - **Notifications** : alerte explicite quand le signal voulait l'inverse (« une vente aura lieu à la place d'un achat, élargissez la bande pour garder l'achat »), retour terminé / annulé.
    - **Répartition** entre liens : au prorata de la valeur tradable. **Cible** du retour = la borne elle-même (le mécanisme des bornes prend ensuite le relais).
    - **Rythme du retour** (C immédiat et A) : vente (ou achat) du jour = `min(plafond de retour du jour, écart à la borne, max(écart / 2, marge en USD))`, écart recalculé chaque jour sur l'exposition réelle. Mode prix limite X : cible par le prix (interpolation vers X), mêmes plafond du jour et plancher.
    - **Petits montants** (2026-12-07) : pas de retour pour un montant trop petit (abandon, jamais de carry côté vente). Seuil de valeur **global admin** (onglet Plafonds, en USD) sur la **valeur tradable du lien** : un lien sous le seuil est **exclu du prorata** ; si aucun lien n'est éligible, la demande est annulée avec notification et motif.
    - **Livraison** : moteur éteint par défaut (interrupteur admin `returnEnabled`) ; le simulateur reproduit le retour avant l'allumage en prod (lots 1 et 2 : back, API, écran des Réglages stratégiques, notifications).
- **Portée de la bande (2026-12-30)** : un réglage unique par utilisateur, appliqué à l'**exposition globale** (tous wallets, avec ou sans lien : positions ÷ (positions + cash USDC)). Le cash reste local, aucun transfert : achat ≤ min(marge globale, cash du wallet), vente ≤ min(excès global, position du wallet) ; marge partagée dans l'ordre de `priority` des liens. Aucune bande sur le détail par exchange.
  - **Wallet illisible** (ou actif détenu sans cours) : dernier instantané de 2 jours au plus, sinon achats bloqués et ventes libres.
  - **Frein cash** : achat = min(signal, cash du wallet ÷ N), N = 10, réglable admin (0 = coupé). Progressif, part freinée non reportée, sous le minimum de l'exchange = pas d'ordre ; achats du signal seulement (ni rachat, ni retour).
  - **Retour dans la bande** : une demande par utilisateur ; un achat de retour reste borné au cash de chaque wallet.
- **Plafonds par actif (2026-12-30)** : option par utilisateur, coupée par défaut ; plafond en % de l'expo **max** ; plafond atteint => **blocage des achats seuls**, jamais de vente forcée.
- **Influence macro (2026-12-14)** : sélecteur Off (défaut) / A frein achat / B frein + vente accentuée / C symétrique + intensité, par utilisateur, Réglages stratégiques en vue Avancée ; pas dans les presets Rainbow. Intensité plafonnée à 50 % au départ (réglable admin). Switchs et retour dans la bande non touchés. Disponible sur **tous les actifs**. Champ dédié (pas `riskCursor`). Ordre : simulateur → mesure → live en observation → activation. Mécanique : [`08d`](../architecture/08d-rainbow-modulation.md#influence-macro). Piste suivante (2026-12-15) : le score module le **plafond d'exposition max** (macro + ⇒ plafond haut, expo min toujours 0), avec ou sans vente immédiate du surplus ; lissage du score à prévoir en prod ; mesure par phases bull/bear plutôt que par années : [bench](../etudes/etude-bench-macro-plafond.md). Le Rainbow doit être paramétré à la main sur chaque actif avant de tester la macro dessus : tester sur un Rainbow approximatif ne donne que de l'approximatif (reste à faire dans l'étude).
- Modulateur loggé en JSON.
- baseAmount côté user.
- Modulation ATH détachée du preset (2026-11-16) : **plafond de mise** utilisateur, global à tous ses liens ; achat : mise (facteur ATH × multiplicateur de zone) ≤ k × base ; vente : facteur ATH de vente plafonné de même ; valeurs de départ par profil de risque (Prudent, Équilibré, Dynamique, Full), réglées par l'admin comme les plafonds de drawdown. Les paramètres ATH du preset restent le signal ; le plafond s'applique par-dessus. Rejeu d'abord, live ensuite ([roadmap](../etudes/roadmap-moteur-optimisation.md)).
- 2 curseurs distincts (2026-10-13) : exposition (actif vs stable) et puissance (amount achats ET ventes). Le curseur statique seul est remis en question (wallet doit "vivre").
