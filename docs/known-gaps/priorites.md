---
statut: gap
sujet: Priorités des chantiers
modifié_le: 2026-12-31
empreinte: 46d17798e6
---
# Priorités

Arrêté avec Clem (2026-12-26) ; ordre indicatif.

0. **EN PREMIER : appliquer le [lexique UX](../decisions/lexique.md)** aux textes affichés (front `/app`, `docs/user/`, messages serveur, mails, notifications ; code/API/DB/MCP inchangés). Transversal : à lancer après le commit du chantier en cours, puis rescanner les textes (nouveaux compris).

1. [Wallet réel](rainbow-dca-chantiers-ouverts.md) : suggestion du base amount par simulation de tous les actifs engagés du wallet (max sans manquer de cash), à l'ajout d'un actif et dans « Actifs gérés ». Constat : `GET …/onboarding/proposals` n'est appelé par aucune page. Idée d'écran : choix du profil puis bouton « Auto » (benchs, champ rempli, popup fermée) ; profil = exposition max visée (Prudent 50 %, Équilibré 66 %, Dynamique 88 %, Full 100 %), compter alors aussi les jours non achetés à cause de ce plafond ; « puissance » pour acheter plus fort. À étudier.
2. Sécurité : [plan de durcissement](securite-plan-durcissement.md).
3. UI : [écarts front](front-gaps.md).
4. [Participation](../decisions/participation.md) : niveaux d'accès, suivi du dû / réglé, exonération par utilisateur, codes promo (idée).
5. Répartition d'investissement entre actifs.
6. Macro : en dernier.

Parqués : Full Autonome ; route à 2 jambes (frais doublés, usage marginal).
