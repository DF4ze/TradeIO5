---
statut: journal
sujet: Étude — Faire payer les utilisateurs (cadre MiCA, modèles de prix, encaissement)
cree_le: 2026-12-13
modifié_le: 2026-12-13
empreinte: d867fe6d09
---
# Étude — Faire payer les utilisateurs

> Pas un avis juridique. À valider par un avocat (ou contact AMF Fintech) avant tout encaissement.

## En clair
Le problème n'est pas la façon de facturer, c'est que le serveur passe seul les ordres sur le compte d'autrui. Abonnement ou commission, l'activité reste la même. Deux sorties : le robot tourne chez l'utilisateur, ou un prestataire agréé porte le service.

## Qualification
- Depuis le 01/07/2026 : service sur crypto-actifs en France => agrément PSCA ([AMF, MiCA](https://amf-france.org/sites/institutionnel/files/pdf/73017/fr/Le_reglement_europeen_Markets_in_Crypto-Assets_(MiCA).pdf)).
- Copy / auto trading : ESMA renvoie à la doctrine MiFID II, au cas par cas ([Q&A 2463](https://www.esma.europa.eu/publications-data/questions-answers/2463)). Exécution sans intervention du client => gestion de portefeuille (lecture de cette doctrine, à confirmer).
- TradeIO : presets système, calage d'exposition par profil, ordres LIVE automatiques => risque élevé de gestion de portefeuille. Confirmation manuelle de chaque ordre => resterait conseil ou réception-transmission (régulés aussi).
- Agrément en propre : personne morale, 50 k€ de fonds propres minimum (classe 1 MiCA), test d'adéquation, relevés périodiques. Hors de portée en solo.
- Agréé : interdiction de garder des avantages de tiers en gestion de portefeuille ([art. 81](https://www.springlex.eu/fr/packages/mica/mica-regulation/article-81/)).

## Forfaits par tranche d'encours
Aucune règle trouvée qui les interdise ou les requalifie à eux seuls. Mais ils ne protègent de rien et ressemblent à des frais sur encours (indice défavorable). Paliers préférables : nombre d'actifs, d'exchanges, fonctionnalités (expert, simulateur, notifications).

## Modèles
| Modèle | Risque réglementaire | Effort | Remarque |
|---|---|---|---|
| Licence du logiciel auto-hébergé (clés et serveur chez l'utilisateur) | le plus faible, à confirmer | packaging, mises à jour, support | presets poussés par l'éditeur à examiner |
| SaaS + abonnement | élevé | faible | activité inchangée |
| SaaS + commission sur gains | très élevé | high-water mark, mesure PnL | position antérieure, à abandonner |
| Partenariat avec un PSCA agréé (gestion de portefeuille) | porté par lui | contrat, partage de revenus, intégration | seule voie pour SaaS public + % |
| Rétrocommission broker ([OKX : jusqu'à 50 %](https://www.okx.com/en-eu/agent-tradekit/builder)) | ajoute une rémunération par ordre | code broker sur les ordres | invisible pour l'utilisateur, conflit d'intérêts ; pas en premier |

## Encaissement
- Statut (micro-entreprise ou société), CGV, facturation : préalables.
- Abonnement en euros via un prestataire de paiement, hors des flux de trading (règle « aucun nœud fiat » non touchée). Acceptation de ce type d'activité par Stripe : non vérifiée.
- USDC on-chain : suivi des échéances à développer, comptabilité crypto en plus.

## Positions de Clem (2026-12-13)
- Auto-hébergement écarté : synchronisation des paramètres à gérer, service 24/7 trop lourd pour l'utilisateur.
- Objectif : couvrir les frais à court terme, source de revenu à long terme.

## Trajectoire proposée
1. Court terme : gratuit, amis seulement. Participation aux frais ou parrainage exchange : à faire valider avant (rémunération => « à titre professionnel » possible).
2. En parallèle : sonder des PSCA agréés pour la gestion de portefeuille (partage de revenus, TradeIO = fournisseur technique).
3. Long terme : SaaS public sous l'agrément du partenaire.

Écarté : faire payer seulement le simulateur / la macro en offrant l'exécution => offre liée, risque de requalification ; redistribution des données tierces non vérifiée.

## Questions ouvertes
- Aucune sur les frais : VPS 15 €, Claude 20-25 €, OpenRouter 10 € => 45-50 €/mois (+ électricité, négligeable). Équilibre : ~10 € à 5 payeurs, ~5 € à 10.
