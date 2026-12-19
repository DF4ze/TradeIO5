---
statut: courant
sujet: aide utilisateur, Fiche actif
id: fiche-actif
titre: Fiche actif
groupe: Pages
ordre: 6
résumé: Graphique, bilan et marqueurs d'un actif.
public: true
modifié_le: 2026-12-18
empreinte: 658693d8f0
---
# Fiche actif

La page détaillée d'une crypto : tout ce qui concerne **un** actif sur **un** exchange. On y arrive depuis [Actifs gérés](#actifs-geres) (icône graphique) ou depuis le [Journal](#journal) (clic sur le symbole, ou « Voir sur la courbe »). Si l'actif est acheté sur plusieurs exchanges, un sélecteur permet de passer de l'un à l'autre.

## Le graphique

Il montre :
- le **cours** de l'actif ;
- vos **achats** (▲) et vos **ventes** (▽) réels ; plusieurs exécutions du même sens à moins de cinq minutes sont regroupées en un seul repère « ×N » ;
- votre **prix moyen** d'achat (ligne horizontale) ;
- les **bandes** colorées : la fourchette autour de la moyenne du cours, dans laquelle TradeIO situe le prix. Plus le cours est bas dans les bandes, plus l'achat est favorisé ; plus il est haut, plus la vente l'est. Les bandes peuvent être « figées » (telles qu'elles étaient au moment des décisions) ou « simulées » ;
- les **actions simulées**, marquées « S » (couleur cyan), quand le lien est en simulation ;
- des repères « V » : les achats et ventes **virtuels** du moteur (ce qu'il aurait fait dans sa logique interne).

Interactions utiles : **Maj + clic** pour mesurer l'écart entre deux points ; le bouton **A** (en bas à droite) remet l'échelle automatique des axes.

## Le bilan

Sous le graphique, calculé depuis vos transactions réelles :
- **Total investi** (achats moins ventes), **achats**, **ventes** ;
- **Valeur de la position restante** (quantité × cours) ;
- **Gain total** (ventes + position − achats) ;
- **PnL réel et latent** par rapport à votre prix moyen, frais compris ;
- une **comparaison avec un DCA fixe** : ce que vous auriez obtenu en investissant le même capital, réparti à montant constant chaque jour depuis votre premier achat. C'est le moyen de voir si l'intelligence de TradeIO « bat » un simple achat régulier.

## La frise de décision

Pour chaque décision, une frise en six étapes explique comment on est arrivé au montant :
**Signal → Modulation → Plafonds → Plan → Exécution → Résultat.**
- *Signal* : ce que dit le marché (tendance, zone, distance au plus haut historique) ;
- *Modulation* : l'effet de vos réglages (bande, puissance, biais, influence macro) ;
- *Plafonds* : les limites de dépense appliquées ;
- *Plan* : l'ordre prévu, avec le carry éventuel (« Carry X + achat Y = Z ») ;
- *Exécution* et *Résultat* : ce qui a vraiment été envoyé et le montant réellement dépensé.

La liste des décisions en dessous détaille chaque jour. Le lien **« Pourquoi ce montant ? »** résume en phrases : signal, carry repris, plafond atteint, report. En mode Avancé, il montre en plus la tendance, la zone, la distance au plus haut historique, les coefficients et l'état de la machine.

## Actions possibles

- changer de lien (sélecteur d'exchange) ;
- remettre le **carry à zéro** pour ce lien ;
- naviguer vers le Journal du jour concerné.

> Un graphique qui montre peu de repères ne signifie pas que TradeIO est inactif : il n'achète que lorsque le marché s'y prête.
