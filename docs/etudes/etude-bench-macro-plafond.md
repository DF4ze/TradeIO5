---
statut: journal
sujet: Bench de l'influence macro par phases bull/bear (plafond d'exposition vs prorata des montants)
modifié_le: 2026-12-15
empreinte: 64e6c2077a
---
# Étude — Bench macro : prorata, plafond, vente du surplus

Mécanique des modes : [`08d`](../architecture/08d-rainbow-modulation.md#influence-macro). Simulateur : [`13b`](../architecture/13b-simulateur-complet.md). Score : [étude macro](etude-macro-score-risque.md). Mini bench, simulateur seul (rien de live) ; état au 2026-12-15.

## Question
Le score macro (−1..+1) améliore-t-il le Rainbow ? D'abord en modulant les **montants** (A, B, C), puis en modulant le **plafond d'exposition max** (E à H) : macro + ⇒ plafond haut, macro − ⇒ plafond bas.

## Méthode
- Une seule simulation 2022-01-01 → 2026-12-14 (BTC + ETH, wallet OKX 2 570 $, avec frais) : pas de biais de démarrage. Les variantes sont rejouées sur les mêmes données (`macro.variants[].values` : valeur du wallet par jour).
- Phases = régime Trend de BTC (UP = bull, sinon bear), segments de moins de 40 j fusionnés : 12 phases. Résultat par type = rendement composé des phases de ce type ; drawdown = pire drawdown **dans** une phase.
- Limites : même échantillon 2022-2026 (bear 2022 très pesant), 6 phases par type, régime Trend en retard (une phase « bull » a BTC à −34 %), composé = agrégat et non un rendement réel.
- Lecture par année rejetée : le verdict s'inverse (A/B/C gagnent sur 2022-2026, perdent sur 2025-2026).

## Résultats principaux (intensité 50 %, expo max 60)
| Mode | Bull | Bear | DD bear | Valeur finale |
|---|---|---|---|---|
| Off | +146 % | −24 % | −41 % | 5 123 $ |
| C symétrique | +172 % | −24 % | −38 % | 5 575 $ |
| D contrarien | +120 % | −24 % | −42 % | — |
| **E plafond** | **+176 %** | −22 % | −36 % | **5 931 $** |
| F plafond + vente du surplus | +122 % | **−18 %** | **−29 %** | 4 916 $ |
| G E lissé 10 j | +169 % | −23 % | −37 % | 5 653 $ |
| H F lissé 10 j | +129 % | −22 % | −34 % | 4 794 $ |

## Balayage (intensité 50 %, valeur finale ; Off / E / F)
| Expo max | Off | E | F |
|---|---|---|---|
| 50 | 4 694 | 5 325 | 4 559 |
| 60 | 5 123 | 5 931 | 4 916 |
| 70 | 5 506 | 6 431 | 5 259 |
| 80 | 5 739 | 6 696 | 5 667 |

À intensité 20 %, mêmes sens, gains plus faibles (E : +3 à +10 % de valeur finale selon l'expo max).

## Constats
- **Corrélation score → rendement forward** (BTC/ETH, 30 et 90 j) : |ρ| ≤ 0,13, quasi nulle ; à 30 j le sens est négatif (macro bas ⇒ meilleur rebond), ce qui explique que freiner les achats (A/B) ne gagne pas toujours : le DCA achète déjà les creux. Pas de pouvoir prédictif exploitable sur les montants.
- **E (plafond, sans vente forcée)** : meilleur que Off pour tous les expo max testés et aux deux intensités ; bull ↑, drawdown bear ↓. Le seul mode qui n'améliore pas au prix d'un autre critère.
- **F (vente immédiate du surplus)** : meilleur contre le bear (DD −29 % contre −41 %) mais coupe les hausses quand le score oscille (bull −24 points) et coûte en frais (plus d'ordres). Le lissage 10 j (H) rend 7 à 11 points de bull sans tout perdre de la protection.
- **G (E lissé)** fait un peu moins bien que E : le lissage retarde le signal sans gain ici.
- **D (contrarien)** : mauvais partout, abandonné comme piste.
- Avec expo max = 100, le plafond ne peut que baisser : E perd sur 2025-2026 (−10 %). L'intérêt de « macro + ⇒ expo + » suppose un expo max sous 100.

## Autres actifs (un actif seul, 2022-01 → 2026-12, intensité 50 %)
Valeur finale Off / C / E / F / G / H selon l'expo max. Exposition moyenne d'un actif seul : 16 à 20 % (le plafond ne mord que s'il est bas ; à 80 % de SOL et XRP, E à H = Off). TAO : historique insuffisant pour la plage (1 443 points requis), non testé.
| Actif | Expo max | Off | C | E | F | G | H |
|---|---|---|---|---|---|---|---|
| SOL (−69 % sur la période) | 30 | 3 775 | 3 868 | 3 935 | 3 656 | 3 979 | 3 619 |
| SOL | 40 | 4 208 | 4 478 | 4 125 | 3 976 | 4 138 | 3 898 |
| SOL | 50 | 4 681 | 5 248 | 4 242 | 4 300 | 4 265 | 4 178 |
| SOL | 60 | 4 950 | 5 401 | 4 527 | 4 596 | 4 477 | 4 477 |
| XRP (−12 %) | 30 | 3 685 | 3 578 | 3 533 | 3 450 | 3 693 | 3 637 |
| XRP | 40 | 4 049 | 4 090 | 4 106 | 3 966 | 4 297 | 4 241 |
| XRP | 50 | 4 375 | 4 629 | 4 660 | 4 562 | 4 689 | 4 687 |
| XRP | 60 | 4 925 | 4 961 | 4 765 | 4 753 | 4 791 | 4 784 |

- Le gain de E ne se généralise pas : SOL perd 2 à 9 % dès expo max 40 (le plafond bas bloque des achats sur des rebonds), XRP gagne 1 à 7 % à 40-50 % puis perd à 60 %. Seul BTC + ETH ensemble donne un gain net à tous les expo max.
- C (symétrique) fait mieux que E sur SOL (+6 à +12 % à 40-50 %, drawdown bear −30 % contre −41 %).
- Le lissage 10 j (G) est ici meilleur que E sur XRP (+6 % à 40 %) et neutre sur SOL.
- Conclusion provisoire : l'effet du score macro dépend de l'actif ; E seul n'est pas une règle universelle.
- **Ces résultats sont approximatifs** : SOL, XRP (et TAO) rejouent des jeux Rainbow/Trend prévus pour BTC (« BTC Perso Bull/Bear », « Trend de base »), non paramétrés pour ces actifs. Mesurer un effet macro sur un Rainbow mal réglé ne donne qu'un ordre de grandeur : on ne tire pas de verdict par actif tant que le Rainbow de l'actif n'est pas réglé à la main (position de Clem, 2026-12-15).

## Reste à faire avant de retester d'autres actifs
1. **Paramétrer le Rainbow à la main, actif par actif** (SOL, XRP, TAO, puis les autres) : jeux Bull/Bear et Trend propres à l'actif (aujourd'hui repris de BTC), montant de base, bag %. Le résultat des tests macro n'a de valeur que sur un Rainbow réglé.
2. Fixer d'abord le Off de chaque actif (valeur finale, drawdown, exposition moyenne) comme référence, puis seulement rejouer A à H.
3. TAO : attendre ou charger assez d'historique (1 443 points requis sur la plage testée).
4. Mesurer à exposition moyenne comparable (un plafond bas réduit l'exposition : comparer les drawdowns à exposition proche).
5. Phases bull/bear moins en retard que le régime Trend (ex. écart au plus haut, pente d'une moyenne longue), avec assez de phases par type.
6. Tester le lissage (fenêtre 5/10/20 j) et une hystérésis sur la vente du surplus avant d'envisager du live.
7. Reproduire sur plusieurs actifs réglés : si un mode tient, passage en observation live puis choix d'activation par Clem.

## Suite possible (non décidée)
Tester TAO quand l'historique le permet ; tester d'autres lissages ou une hystérésis pour F ; définition de phases moins en retard que le régime Trend ; si un mode tient sur plusieurs actifs : mode live en observation, puis choix d'activation par Clem.
