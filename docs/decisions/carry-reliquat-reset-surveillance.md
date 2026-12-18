---
statut: decision
sujet: carry-reliquat-reset-surveillance
cree_le: 2026-12-18
modifié_le: 2026-12-18
empreinte: 9852a3f466
---
# carry-reliquat-reset-surveillance

> Décisions de Clem (tranchées, 2026-12-18). Ne pas re-questionner sans demande explicite. Le "comment c'est fait" est dans architecture/ (à mettre à jour au fil des lots). Complète [`chemin-achat-execution.md`](chemin-achat-execution.md) (BELOW_MIN => carry ; pas de carry sur `INSUFFICIENT_FUNDS`, inchangé).

## Contexte
Le 15/12 (ETH, One Trading) : carry 8 $ + achat du jour 8 $ = mise 16 $, plafond par ordre 15 $ (15 × `baseAmount` 1 $) => ordre limité, ~14,77 $ dépensés, plan `PARTIAL`, `carry_out = 0` : ~1,2 $ perdus sans trace. Ni bug de carry, ni compréhension possible depuis le Journal.

## 1. Reliquat reporté en carry (« tout écart »)
- `carry_out` = mise effective − montant **réellement dépensé** (plafond, arrondi au lot, `PARTIAL`, `FAILED`). Rien n'est perdu.
- Le carry reste un **état dérivé** (pas de compteur) ; il suit donc l'exécution réelle et non plus seulement le plan.
- Risque assumé : un plafond trop bas fait grossir le carry de jour en jour. Garde-fous : reset (§2) et surveillance Docteur (§3).

## 2. Reset du carry
- **Par lien** et **global** (tous les liens de l'utilisateur).
- Boutons à **trois endroits** : Réglages (liens), Fiche Actif, détail d'une ligne du Journal.
- Le reset ne supprime pas l'historique des plans : il pose un repère, le `carry_in` ignore les lignes antérieures.

## 3. Surveillance Docteur (alarme STRATEGY, par utilisateur et par lien)
Trois signaux, seuils relatifs au `baseAmount` du lien (3 $ de carry sur 3 $ visés est normal, 300 $ ne l'est pas) :
1. carry > N × `baseAmount` ;
2. carry qui **croît** sur k jours consécutifs (ex. 30 → 40 → 50 $) ;
3. carry non nul depuis plus de n jours sans achat passé.
N, k, n = propriétés configurables ; sévérité et notification selon [`docteur-admin-ux.md`](docteur-admin-ux.md) (INFO puis WARN après persistance).

## 4. Journal : messages explicites
- **Carry repris** : « Carry 8,00 $ + achat du jour 8,00 $ = 16,00 $ ».
- **Incident à l'achat alors qu'un ordre est passé** (plafond atteint, exécution partielle) : **orange (warning)**, avec voulu / envoyé / plafond.
- **Ordre non passé** (lecture BTC/ETH impossible, `BELOW_MIN`, etc.) : **rouge** si bloqué.
- Motifs en phrases françaises (fin des `ETH:BELOW_MIN` et `BTC:READING_UNAVAILABLE;…` bruts), un module unique de messages réutilisé partout (entête du jour, ligne, info-bulle, Accueil).
- API : exposer le plafond appliqué (`capUsd`) avec le voulu et l'envoyé.

## Lots
1. Messages Journal (front) + `capUsd` dans l'API.
2. Reliquat => carry (planificateur + exécution), migration Flyway si repère nécessaire.
3. Reset carry (repère en base, endpoints, 3 boutons).
4. Surveillance Docteur (3 signaux, propriétés, alarme STRATEGY).
