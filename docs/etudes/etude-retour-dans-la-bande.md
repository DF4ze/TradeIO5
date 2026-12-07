---
statut: journal
sujet: Retour dans la bande d'exposition (mécanismes A et C) : état des lieux, conception, plan par lots
modifié_le: 2026-12-07
empreinte: dae7b0da91
---
# Étude — Retour dans la bande d'exposition

Statut : **conception, aucun code**. Décisions de Clem : [`../decisions/modulation-exposition-puissance.md`](../decisions/modulation-exposition-puissance.md) (non re-décrites ici). Contexte : [`etude-protocole-calibrage-couches.md`](etude-protocole-calibrage-couches.md) §5.

## 1. État des lieux (vérifié le 2026-12-06, code + VPS)

- **Cœur** : `SizingCore.decide` est l'unique point de dimensionnement, appelé par le live (`LiveSizing`) et par le rejeu (`MultiLinkReplayEngine`). La modulation ne fait que mettre à l'échelle les quantités du signal ; plafond dur `achat ≤ max·V − P`, `vente ≤ P − min·V` ; signal ramené à 0 ⇒ `NONE` + `BAND_LIMIT`. Aucun ordre de bande n'existe, ni code (`REBALANCE` n'est pas exploité côté ordres), ni bouton, ni endpoint.
- **Précédent réutilisable : les ordres de switch** (`LiveDemand#withSwitch`, journal `switch: FULL_EXIT|REBUY`) : écrits dans le bloc live à 23:55, hors puissance, biais et bande (le rachat reste borné par `capBuyToBand`), puis traités comme tout ordre par le plan et l'exécution. Le rejeu a le sien (`SwitchCut`, avec coûts via `OrderReplay`).
- **Plan / exécution** : `OrderPlanner` ne lit que `actionType`, `actionAmountUsdc`, `actionQuantity` du bloc. Plafonds par ordre (`min(maxOrderMultiplier × baseAmount, perso, absolu 30 USD)`, ordre réduit, `ORDER_CLAMPED`) et par jour (absolu 100 USD, bloquant). Carry : achat seulement. Kill switch relu avant chaque étape. Hash des entrées ⇒ idempotence.
- **Parité** : `ParityReport` compare le rejeu aux runs enregistrés (wallet recalé sur les snapshots, décision du jour) ; acceptation = 0 écart inexpliqué.
- **Prod** : service actif, mode `LIVE` déverrouillé, crons 23:55 / 23:58 / 23:59 UTC, dernière passe 05/12 sans erreur, 18 étapes `FILLED` au total, **aucun `SELL` jamais produit** par les liens (confirme que l'exposition ne redescend pas seule). Bande de l'utilisateur 1 : 0–30 %, marge 15 %. Schéma prod à V27 (le repo est à V28, non déployé) ; la migration du retour sera V29. Exposition actuelle non lue (journal NULL), à relever avant un cas réel. Kill switch levé.
- À surveiller : `application-dev.properties` est aussi en `LIVE` déverrouillé (clé TRADE locale non vérifiée).

## 2. Conception

### 2.1 Principe : un ordre hors signal, comme le switch
Le retour est calculé **au 23:55, dans le bloc live du lien**, par une fonction pure `ReturnCore` (sans I/O, comme `SizingCore` / `OrderCore`) appelée par `SizingCore`. Le plan, le Fee Test, la route, le carry (côté achat), le kill switch et l'audit restent inchangés : un ordre de retour est un `SELL` ou `BUY` ordinaire pour eux. Seules différences : l'origine (`RETURN`) portée par le journal et le plafond dédié.

### 2.2 Demande de retour (C), état persisté
Table `return_request` (V29, **jamais supprimée**, historique conservé pour le rejeu) : user, wallet, sens, mode (`IMMEDIATE` / `LIMIT_PRICE`), prix de départ `P0`, prix limite `X`, bande demandée, `f_max` (avancement maximal atteint), statut `ACTIVE|DONE|CANCELLED`, dates. Une seule demande active par (user, wallet).

Calcul quotidien à la clôture D1 (cible recalculée sur l'exposition **réelle** du jour, rien n'est consommé à l'avance) :
- avancement `f = clamp((P0 − P) / (P0 − X), 0, 1)` côté vente (symétrique à l'achat, X au-dessus du cours) ; `f_max = max(f_max, f)` (cliquet : un prix qui revient ne rachète rien) ; mode immédiat ⇒ `f = 1` ;
- cible = interpolation entre la quantité de départ et la quantité qui ramène l'exposition à la borne à `X` ; ordre du jour = écart entre quantité détenue et cible, limité par le plafond de retour du jour (« faire le max », le reste est repris le lendemain par le recalcul) ;
- **annulation automatique** (`DONE` ou `CANCELLED`) quand l'exposition est dans la bande ; changement de bande en cours ⇒ ancienne demande annulée, nouvelle proposée avec aperçu.

### 2.3 Cohabitation avec le signal
Retour prioritaire si sens opposé au signal ; même sens : le plus grand des deux, sans cumul. Un achat Rainbow hors bande reste plafonné par la bande. Quand le signal voulait l'inverse : alerte explicite (voir lot notifications).

### 2.4 Bornes décalées (A) et rythme
Rythme commun C immédiat / A : formule de la [décision](../decisions/modulation-exposition-puissance.md) (moitié de l'écart, plancher = marge en USD, plafonné par l'écart et le plafond de retour). A : la borne effective du jour se rapproche d'un pas ; il ne joue que s'il y a un signal Rainbow, C force sinon. A change les quantités de **tous** les ordres Rainbow hors bande : livré après C, éteint par défaut.

### 2.5 Plafonds et sécurité
Plafonds **dédiés** (par ordre et par jour, absolus, éditables dans l'onglet « Plafonds ») distincts du DCA ; valeur de départ = plafonds absolus actuels (phase d'essai), relevés ensuite par l'admin. Exigés : mode `LIVE`, kill switch levé, lien `executionEnabled` et confirmé ; liens en simulation exclus du réel. Journal : bloc `return` dans le journal de modulation (demande, avancement, cible, écart, plafond appliqué), affiché par « Pourquoi ce montant ? ». Déclenchement utilisateur : aperçu (quantité, plafonds, étalement estimé « ≈ Y $ sur X jours », avertissement « dépend du cours ») puis confirmation.

### 2.6 Parité : la façon saine
1. **Un seul code** : `ReturnCore` appelé par le live et par le rejeu (aucune seconde implémentation).
2. **Interrupteur admin** (désactivé par défaut) : tant qu'il est éteint, montants, journaux et hash du plan sont **identiques à aujourd'hui** (test de non-régression, comme « réglages neutres ⇒ montants identiques »). La parité existante ne bouge pas.
3. **Historique rejouable** : le rejeu lit `return_request` (dates, `P0`, `X`, bande) ; en simulation libre, la demande est un paramètre d'entrée de l'Espace Expert.
4. **Écart classé, jamais masqué** : cause `RETURN` explicite dans `ParityReport` ; un ordre de retour live non reproduit par le rejeu reste un écart.
5. **Garde avant allumage** : parité (pinned) à 0 écart inexpliqué avec un retour actif en rejeu, **avant** d'activer l'interrupteur en prod.

### 2.7 Compromis et risques
- C au prix X vend par construction dans la faiblesse (logique de stop, perte figée, exposé à l'aller-retour) : assumé par la décision.
- Plafonds dédiés relevés ⇒ un ordre de retour peut dépasser un ordre DCA : risque réel mesuré par le plafond absolu admin et le kill switch.
- Cible calculée sur le prix de clôture D1 : à 23:55 la bougie est ouverte, le même effet que pour les switchs (provisoire possible).
- Estimation d'étalement approximative (prix futur inconnu) : affichée comme telle.
- Prod en `LIVE` : tout lot touchant ordres ou plan se livre éteint ; migration V29 ⇒ recette sur copie de prod, appli locale arrêtée via MCP JetBrains pendant l'écriture.

## 3. Plan par lots (un à la fois, critères de sortie)

Trois lots de code, tous livrés **éteints** (interrupteur admin), plus un allumage sans code. Chaque lot est séquencé en étapes internes avec points de contrôle (tests verts à chaque étape) ; l'ordre garantit la parité.

| Lot | Contenu (étapes dans l'ordre) | Critères de sortie |
|---|---|---|
| **Lot 1 : moteur + simulateur + parité** (back) | 1) `ReturnCore` pur (rythme, cible, cliquet, annulation, prorata) ; 2) simulateur : `MultiLinkReplayEngine` l'appelle, demande de retour en entrée de l'Espace Expert, coûts via `OrderReplay`, cause `RETURN` dans `ParityReport` ; 3) live : V29 `return_request` (V28 = `notification_carry`, déjà dans le repo), interrupteur admin, plafonds dédiés, intégration `SizingCore` / `LiveSizing`, annulation auto, journal `return` ; 4) plan et exécution : origine `RETURN`, plafonds dédiés, reliquat repris par le recalcul | interrupteur éteint ⇒ bloc, hash, montants, parité **identiques à aujourd'hui** (test de non-régression) ; allumé en test : ordre live = ordre du rejeu, parité pinned 0 écart inexpliqué ; tests d'architecture inchangés ; recette sur copie de prod (V29), déploiement éteint sans effet |
| **Lot 2 : API + écran + notifications** | 1) API : aperçu (dry-run), création, annulation, lecture ; 2) Réglages stratégiques : aperçu, confirmation, état, annulation, « Pourquoi ce montant ? » ; 3) notifications : signal inverse, retour terminé / annulé, ordre limité par le plafond de retour | aperçu = ordres réellement générés sur les mêmes données ; refus kill switch, lien en simulation, bande déjà respectée ; parcours complet sur dev ; déploiement sans recette (aucune modification de DB) |
| **Lot 3 : mécanisme A** (reportable) | câblage live + rejeu de la borne décalée, éteint par défaut, parité | mêmes critères de non-régression et de parité que le lot 1 |
| **Allumage** (sans code) | interrupteur on sur un lien en simulation, puis réel avec ton go ; relevé de l'exposition avant et après | premier retour réel supervisé ; doc d'architecture mise à jour (08d, 10, 14, 11a, `rest-*`) |

Documentation d'architecture mise à jour dans chaque lot, décision liée sans recopie. Prompt du lot suivant rédigé après vérification de la dérive du lot précédent.

## 4. Lot 3 : petits montants + mécanisme A
Constat (prod 2026-12-07) : le wallet 5 (One Trading, 19 $, 60,6 % pour une bande 0–30 %) donnerait des ventes d'environ 2,9 $ puis moins, vraisemblablement sous le minimum du provider : `BELOW_MIN` chaque soir sans carry, retour jamais abouti. Décision prise (seuil admin global sur la valeur tradable du lien, exclusion du prorata, annulation si aucun lien éligible) : voir la [décision](../decisions/modulation-exposition-puissance.md). Le lot 3 porte ce seuil et le mécanisme A.

## Annexe — Procédure du premier retour réel (à dérouler avec Claude)
Prérequis : interrupteur de retour allumé (onglet Plafonds), plafonds de retour réglés, kill switch levé en temps normal (les crons 23:55 / 23:58 / 23:59 UTC s'enchaînent sans pause).
1. Dans la journée : lire l'exposition du wallet, créer la demande dans Réglages stratégiques avec l'aperçu sous les yeux (écart, premier ordre, plafonds, étalement) ; vérifier le minimum du provider (écart ou ordre sous le minimum ⇒ `BELOW_MIN`, pas de retour).
2. Avant 23:55 UTC : engager le kill switch.
3. Après 23:58 UTC : contrôler dans la console admin que le plan porte l'origine `RETURN`, le sens, le montant, la route et le niveau Fee Test ; contrôler le bloc `return` du journal (« Pourquoi ce montant ? »).
4. Si conforme : lever le kill switch puis « Exécuter » (il se réengage seul en sortie). Sinon : réinitialiser le plan ou annuler la demande.
5. Lendemain : relever l'exposition après ordre, l'état de la demande (`ACTIVE` / `DONE`), la notification reçue, les fills.
Repli : agir à la main sur l'exchange.
