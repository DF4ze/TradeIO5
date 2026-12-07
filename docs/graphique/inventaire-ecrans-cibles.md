---
statut: courant
sujet: Écrans cibles ↔ données disponibles ; backs à implémenter pour les maquettes
vérifié_le: 2026-11-06
modifié_le: 2026-12-07
empreinte: beb3c249f0
---
# Inventaire GUI — écrans cibles et backs à implémenter

Suite de [`inventaire-options-affichage.md`](inventaire-options-affichage.md) : les renvois « §1 » à « §4 » de ce document désignent ses sections.

## 5. Écrans cibles ↔ données disponibles

État des maquettes (Accueil, Actifs gérés, Fiche actif, Journal, Réglages, Onboarding) : [`../etudes/etude-architecture-interface.md`](../etudes/etude-architecture-interface.md).

| Élément de maquette | Données | État |
|---|---|---|
| Bandeau mode / simulation | `execution-state`, `snapshot.status`, `tradability` | [OK] |
| Alertes agrégées (en-tête Accueil) | dérivables des statuts ci-dessus | [Prévu] (agrégation côté front ou endpoint dédié) |
| Patrimoine + PnL (courbe, périodes) | `/api/portfolio/summary` (PnL hors dépôts/retraits) | [OK] dès que des instantanés existent |
| Exposition (jauge dans la bande), cash | `modulation.exposureBefore/After`, `snapshot.cashUsd` | [OK] par lien ; total multi-liens à calculer côté front |
| Autonomie courante | `autonomyDays` de `/api/portfolio/summary` ; à la demande : `proposals` (onboarding) | [OK] |
| Décisions du jour | `live-wallet` (action par lien), `lastRun` | [OK] |
| Carte actif : statut, position, dernière décision | `BindingDto`, `snapshot`, `lastRun` | [OK] |
| Carte actif : valeur, latent, réalisé, total | `/api/portfolio/assets` | [OK] |
| Graphique : achats/ventes réels, prix moyen d'achat | `/api/rainbow-live/bindings/{id}/transactions` | [OK] (prix : candles en base, endpoint de série à prévoir avec les bandes, §6 #7) |
| Graphique : achats/ventes **virtuels** du moteur (marqueurs « V », bascule « Achats/ventes virtuels », activée par défaut) | `action` de chaque point de `/api/rainbow-live/bindings/{id}/bands` (bandes figées ; en simulé, `action` est rejoué par le moteur sur toute la période affichée) | [OK] (position virtuelle, indépendante du wallet ; distincts des achats/ventes réels et des actions simulées « S ») |
| Graphique : bandes Rainbow historiques (figées / simulées `simulate`) | blocs de signal des runs, non exposés | **[À implémenter]** (§2.2) |
| Frise Signal → Modulation → Plafonds → Plan → Exécution → Résultat | `lastRun`, `modulation`, `plan.steps`, `events` | [OK] (données réparties sur 4 endpoints) |
| Journal : plans, exécutions, frais réels, slippage, Fee Test, carry | plans (`from`/`to`), `events` | [OK] |
| Journal : un jour repliable par date, une ligne par lien (actif × exchange) fusionnant décision, plan et état de la stratégie (`strategyState` de `/api/rainbow-live/decisions`) | décisions + plans + `bindings` | [OK] |
| Journal : filtres (alertes seulement, masquer « Rien à faire », actif, provider, état, période) | — | [OK] (côté navigateur, sur la période chargée) |
| Réglages : mode, bande/puissance/biais | §1.1, §1.5 | [OK] |
| Réglages : clés lecture, plafonds utilisateur, alertes | — | **[À implémenter]** |
| Modes Simple / Avancé / Expert | préférence `displayMode` | [OK] — contenu : [`../architecture/11-front-app.md`](../architecture/11-front-app.md) |

### Composants communs

Pastille de statut unique (OK / ATTENTION / BLOQUÉ / INCONNU, pointillé si données indisponibles), carte actif, frise de décision, jauge d'exposition, étiquettes de mode (AVANCÉ / EXPERT).

---

## 6. À implémenter (back) pour réaliser les maquettes

### Décisions de cadrage (Lot 0)

- **Widgets V1** : Patrimoine, Exposition, Décisions du jour, Journal de décisions (calendrier 30 j), Puissance, Biais, Prix moyen vs cours, Reporté (carry), Cash et autonomie, Prochaine passe, Zone libre. Les autres widgets du catalogue ne sont pas construits (V2).
- Modes Simple / Avancé : répartition du §5.
- Historisation : les instantanés démarrent au premier jour de passe après déploiement, sans reconstruction rétroactive ; avant, l'affichage est « — ».
- Répartition affichée = répartition **réelle** (aucune dépendance à l'étude de répartition cible).
- Hors périmètre : alertes e-mail/notification, i18n (français seul), PWA. L'édition des presets et de l'Affectation est dans l'Espace Expert (`/app/expert`).
- **Profits** : *réalisé* (gains des ventes, net de frais, contre le prix moyen d'achat — PRU, calculé par wallet × actif en rejouant les trades), *latent* (quantité détenue × (cours − PRU)), *total* = réalisé cumulé + latent. Accueil : carte « Profits » (réalisé sur la période choisie, latent, total depuis le début). Actifs gérés / fiche d'un lien : latent, réalisé, total du provider du lien. Carte « Frais » : frais cumulés, en % du capital investi, du volume échangé et des gains bruts (total + frais), répartis par provider et par actif. La courbe de patrimoine garde sa variation de valeur « hors dépôts/retraits » (libellée « variation du patrimoine »).
- Mode démo : jeu de données fictif séparé ; ne touche ni au kill switch ni à l'exécution (en prod le kill switch est engagé).

### Disponible

Endpoints `GET /api/portfolio/summary` (patrimoine, PnL de période hors dépôts/retraits, autonomie courante agrégée), `GET /api/portfolio/assets` (valeur, réalisé, latent par actif), `GET /api/portfolio/pnl` (profits réalisés/latents par période), `GET /api/rainbow-live/bindings/{id}/transactions` (achats/ventes réels et prix moyen), `GET /api/rainbow-live/next-pass` (prochaine passe), `GET /api/rainbow-live/bindings/{id}/bands` (bandes Rainbow figées) : cf. [`../api/rest-endpoints.md`](../api/rest-endpoints.md).

Instantané quotidien immuable du patrimoine par (user, wallet, jour UTC) : stable, actifs, patrimoine, exposition, bande en vigueur, une ligne par actif — cf. [`../architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md). Démarre au premier jour de passe après déploiement ; avant : « — ».

### Backends manquants

| # | Besoin | Lot | DTO / endpoint cible | Source en base | Volume | Utilisé par |
|---|---|---|---|---|---|---|
| 12 | Édition des `asset_provider` + exposition de `candleSource` / `candleSourceSubstituted` (résoudre l'écrasement par `AssetInitializer` avant) | 8 | endpoints admin | `asset_provider`, snapshot | — | Admin « Données » |

Sans back à créer : Exposition (jauge), Décisions du jour, Puissance, Biais, Zone libre (dérivée de la bande et de l'exposition), Reporté (`carryIn/Out` des plans).

Écrans construits (`/app/**`, [`11-front-app.md`](../architecture/11-front-app.md)) : Accueil, Actifs gérés, fiche actif, Journal, Réglages, Ajouter un actif (comparateur de frais), Exchanges (clés lecture/écriture), modes Simple / Avancé / Expert. Restent à construire : Données, Santé, Stratégies (cf. [`known-gaps/front-gaps.md`](../known-gaps/front-gaps.md)).
