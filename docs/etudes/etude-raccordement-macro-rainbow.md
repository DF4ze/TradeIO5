---
statut: journal
sujet: Impacts du raccordement de la jauge Macro au Rainbow (étape 2)
modifié_le: 2026-12-14
empreinte: 0752931036
---
# Étude — Raccorder la jauge Macro au Rainbow

Jauges : [`../architecture/17-lecture-marche.md`](../architecture/17-lecture-marche.md). Chaîne de modulation : [`../architecture/08d-rainbow-modulation.md`](../architecture/08d-rainbow-modulation.md). Design initial : [spec V1 §3](spec-rainbow-v1-trend-global-exposition-risque-macro.md). Analyse préalable à l'implémentation (état au 2026-12-14).

## Rejouabilité
| Entrée | Rejouable | Disponible aujourd'hui dans l'appli |
|---|---|---|
| Macro (VIX, taux réel, DXY, Nasdaq, S&P) | oui, sur des années en théorie | **~11 mois** (Yahoo 1 an, FRED 260 points) : historisation longue à faire |
| Crypto : funding, OI, long/short, Fear & Greed, stablecoins | oui (profondeur inégale) | partiel |
| Crypto : murs du carnet, avis YouTube | non | non |

La jauge Crypto complète n'est pas rejouable ; une jauge Crypto réduite le serait, mais ce serait un autre indicateur.

## Insertion
`signal (23:55 UTC) → montant de base du lien → puissance·(1±biais) × facteur macro → plafond du produit → bande → plafond dur → cash → plan 23:58 (carry, minimum) → exécution 23:59`
- Score lu une fois par passe (avant `ModulationPass` de `RainbowLiveExecutionService#runLinks`), injecté dans `LiveModulation`; `SizingCore` reste pur, partagé live / simulateur.
- Source absente ou périmée ⇒ facteur 1 + alarme Docteur.
- Publication : le taux réel FRED arrive avec 1 à 2 jours de retard ; le rejeu doit décaler de même (sinon regard vers le futur).
- Ordres de switch : la vente totale et le rachat (% du cash) n'utilisent ni puissance ni biais. Proposition : la macro ne les touche pas (ce sont les plus gros ordres).
- Retour dans la bande : non touché.

## Variantes (s = score, k = influence 0..1)
| | Achat | Vente | s=-0,73 ; k=0,5 |
|---|---|---|---|
| A frein achat | ×(1 − k·max(0,−s)) | inchangée | achat −37 % |
| B frein achat + vente accentuée | idem A | ×(1 + k·max(0,−s)) | achat −37 %, vente +37 % |
| C symétrique | ×(1 + k·s) | ×(1 − k·s) | idem B ; s>0 : achète plus, vend moins |

Effets attendus (théorie, non mesurés) :
- **A** : exposition, drawdown et quantité accumulée en baisse. Risque principal : une macro dégradée (VIX haut) accompagne les purges, là où le Rainbow achète le plus.
- **B** : ajoute des ventes en période défavorable ; les signaux de vente arrivent sur force du prix, donc effet rare mais irréversible ; peut vendre tôt un cycle haussier.
- Tout frein baisse l'exposition : comparer avec et sans **à exposition égale** ([`15d`](../architecture/15d-mesure-exposition-egale.md)).

## Interactions
- **Bande** : exposition plus basse ⇒ plus souvent en marge basse, où l'achat est amplifié (compense en partie le frein).
- **Carry / minimum d'ordre** : un achat réduit sous le minimum est reporté puis passé plus tard (le frein devient un délai).
- **Actifs** : lecture faite pour le BTC ; inadaptée à l'or (PAXG). Éligibilité par actif.
- **`riskCursor`** : vaut 5 sur toutes les lignes existantes ; le brancher activerait l'effet chez tous. Préférer un champ neuf, nul = 0.
- **Journal / « Pourquoi ce montant ? »** : score, influence, facteur dans `live_modulation`.
- **Parité du simulateur** : relire le score du jour depuis le journal.
- **Taux de base, plafonds de drawdown, optimiseur, autonomie** : calés sans macro ; inchangés tant que k = 0.
- **Calibrage** : bornes de la jauge posées à la main ; les ajuster sur 11 mois serait du surapprentissage.

## Suite
Retenu (2026-12-14) : [décision](../decisions/modulation-exposition-puissance.md) ; réalisation : [`08d`, Influence macro](../architecture/08d-rainbow-modulation.md#influence-macro). Mesure Off / A / B / C à exposition égale : à faire.
