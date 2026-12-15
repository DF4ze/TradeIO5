---
statut: journal
sujet: Bench de l'influence macro par phases bull/bear (plafond d'exposition vs prorata des montants)
modifié_le: 2026-12-15
empreinte: d0b815ea2b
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

## Suite possible (non décidée)
Valider E sur d'autres actifs (SOL, TAO, XRP) ; tester d'autres lissages ou une hystérésis pour F ; définition de phases moins en retard que le régime Trend ; si E tient : mode live en observation, puis choix d'activation par Clem.
