---
statut: courant
sujet: Endpoints REST : limites, modulation, taux de base, actifs admin, optimiseur, retour dans la bande
vérifié_le: 2026-11-07
modifié_le: 2026-12-15
empreinte: 617826d1d5
---
# Endpoints REST — Modulation, limites, taux de base, nouveaux actifs, retour dans la bande

Suite de [`rest-rainbow-live.md`](rest-rainbow-live.md) (liens, wallet, décisions, run).

## Modulation Rainbow (paramètres admin et réglages utilisateur)

Les réglages module les quantités des achats/ventes du Rainbow (cf. [`../architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md)) ; aucun ordre n'est créé par la modulation.

| Méthode | Chemin | Rôle | Description |
|---|---|---|---|
| GET | `/api/admin/limits` | ADMIN | `{parameters{maxOrderMultiplier, maxDayMultiplier, absoluteMaxOrderUsd, absoluteMaxDayUsd, feeWarnPct, feeRedPct : {value, defaultValue, max}}, updatedAt, updatedBy}` |
| PUT | `/api/admin/limits` | ADMIN | Corps = jeu complet des 6 valeurs ⇒ même forme que le GET ; valeur absente, ≤ 0 ou au-delà du maximum, jour < ordre, avertissement > bloquant ⇒ 400 `{error}` ; journal `LIMITS` |
| GET / PUT | `/api/admin/return-limits` | ADMIN | `{enabled, maxOrderUsd, maxDayUsd, minLinkValueUsd}` : interrupteur du retour dans la bande (défaut coupé), plafonds dédiés par ordre / par jour et seuil des petits montants (valeur tradable minimale d'un lien, USD, ≥ 0, 0 = aucun filtre ; champ absent au PUT ⇒ inchangé) ; PUT validé (jour ≥ ordre, 400 sinon), journal `LIMITS` cible `execution-return-limits` |
| GET | `/api/admin/rainbow-modulation` | ADMIN | `{parameters{<nom>{value, defaultValue, min, max}}, updatedAt, updatedBy}` (12 paramètres dont les 4 plafonds de drawdown `drawdownCap{Prudent,Balanced,Dynamic,Full}Pct`, bornes absolues incluses) |
| PUT | `/api/admin/rainbow-modulation` | ADMIN | Corps = jeu complet `{regulationMarginPct, sellBoostMax, biasMax, powerMin, powerMax, minBandWidthPts, modulationProductMax, autonomyDays, drawdownCapPrudentPct, drawdownCapBalancedPct, drawdownCapDynamicPct, drawdownCapFullPct}` (plafonds en % négatifs, ordre Prudent ≤ Équilibré ≤ Dynamique ≤ Full en amplitude) ⇒ même forme que le GET ; hors bornes ou `powerMin ≤ 1 ≤ powerMax` violé ⇒ 400 `{error}` ; journal `MODULATION` |
| GET / PUT | `/api/admin/rainbow-modulation/macro` | ADMIN | `{state OFF\|OBSERVE\|ACTIVE, intensityMax, historyFrom, todayScore}` ; PUT `{state, intensityMax}` (0 à 1) ; journal `MODULATION` ([`08d`](../architecture/08d-rainbow-modulation.md#influence-macro)) |
| GET / PUT | `/api/user/modulation-settings/macro` | authentifié | `{mode OFF\|BRAKE\|BRAKE_SELL\|SYMMETRIC\|CONTRARIAN, intensity, state, intensityMax, score}` ; PUT `{mode, intensity}`, intensité au-delà du plafond admin ⇒ 400 |
| GET | `/api/admin/base-rates` | ADMIN | `{rateMin, rateMax, marginK{value, defaultValue, min, max}, assets[{asset, prudent, balanced, dynamic, full, calibre, dedicated, fallbackAsset}]}` : taux par jour / cash alloué au lien (le front affiche $ pour 1 000 $ = taux × 1 000) ; `calibre` faux = repli BTC « non calibré » (`fallbackAsset` = `BTC`) ; `dedicated` = ligne propre en base |
| PUT | `/api/admin/base-rates/{asset}` | ADMIN | Corps `{prudent, balanced, dynamic, full}` ⇒ crée / remplace la ligne de l'actif, renvoie l'actif ; taux < 1e-5 ou > 1e-2, ou non croissants Prudent → Full ⇒ 400 `{error}` ; journal `MODULATION` |
| POST | `/api/admin/base-rates/{asset}/defaults` | ADMIN | BTC / ETH : table de calage réécrite ; autre actif : ligne dédiée supprimée (retour au repli BTC) ; journal `MODULATION` |
| PUT | `/api/admin/base-rates/margin-k` | ADMIN | Corps `{marginK}` (1 à 3) ⇒ `{value, defaultValue, min, max}` ; journal `MODULATION` |
| GET | `/api/admin/new-asset-proposals` | ADMIN | Propositions de nouvel actif à valider (`PROPOSE`) ; `?all=true` = historique. Par proposition : `{id, asset, status, presetSource, historySource, candle{FirstDay,LastDay,Count,Checksum}, historyMonths, blockCount, switchCount, flags[], marginK, rates[{profile, capPct, multiplier, baseRate, status, worstWindow}], warning, nonTradable, presetPlan APPLIQUE_BTC\|DEDIE_CONSERVE, presetPlanText, canValidate, validateBlockedReason, requestedBy, createdAt, decidedAt, decidedBy}` |
| POST | `/api/admin/new-asset-proposals/{id}/validate` | ADMIN | Écrit la ligne de taux dédiée de l'actif (+ presets BTC copiés si aucun preset dédié) ; même forme que le GET ; déjà décidée, sans taux ou taux invalides ⇒ 400 `{error}` ; journal `MODULATION` ([`../architecture/15m-pipeline-nouvel-actif.md`](../architecture/15m-pipeline-nouvel-actif.md)) |
| POST | `/api/admin/new-asset-proposals/{id}/refuse` | ADMIN | Refuse : rien n'est écrit, repli BTC « non calibré » conservé ; même forme ; déjà décidée ⇒ 400 |
| POST | `/api/admin/new-asset-proposals/recompute?asset=` | ADMIN | Relance le calcul D1b de l'actif (refus, calcul dégradé, recalibrage) : `202 {asset, status: "EN_FILE", message}`, calcul asynchrone qui remplace la proposition (ligne de taux validée intacte) ; symbole invalide ou aucun lien actif ⇒ 400 `{error}` ; calcul déjà en cours ou pipeline désactivé ⇒ 409 `{error}` ; journal `MODULATION` cible `new-asset-recompute:<ACTIF>` ([`../architecture/15m-pipeline-nouvel-actif.md`](../architecture/15m-pipeline-nouvel-actif.md)) |
| GET | `/api/admin/assets` | ADMIN | Onglet admin « Actifs » : `{assets[{asset, linkCount, userCount, calibration CALIBRE\|EN_ATTENTE_VALIDATION, proposalStatus PROPOSE\|REFUSE\|VALIDE\|null, blocked, blockReason, volumes[{provider, volumeUsd, verified}], suspendedLinks, recomputeRunning}], minVolumeUsd, defaultMinVolumeUsd, recomputeEnabled}` : actifs ayant au moins un lien non archivé + actifs en liste noire ; `volumeUsd` nul et `verified` faux = « volume non vérifiable » (éligible, non vérifié) |
| GET | `/api/admin/assets/blocklist` | ADMIN | Liste noire : `[{asset, reason, createdBy, createdAt}]` |
| POST | `/api/admin/assets/blocklist` | ADMIN | Corps `{asset, reason?}` ⇒ 201 `{asset, reason, createdBy, createdAt}` ; symbole normalisé (majuscules, 2 à 16 lettres ou chiffres), motif ≤ 255 ; invalide ou déjà listé ⇒ 400 `{error}` ; effet immédiat (nouveaux liens refusés, liens existants suspendus + alarme) ; journal `MODULATION` cible `asset-blocklist:<SYM>` |
| DELETE | `/api/admin/assets/blocklist/{asset}` | ADMIN | 204 ; absent ⇒ 400 `{error}` ; journal `MODULATION` cible `asset-blocklist:<SYM>` |
| GET | `/api/admin/assets/settings` | ADMIN | `{minVolumeUsd, defaultMinVolumeUsd, updatedBy, updatedAt}` : volume spot 24 h minimum (USD), défaut 1 000 000 |
| PUT | `/api/admin/assets/settings` | ADMIN | Corps `{minVolumeUsd}` (≥ 0, 0 = aucun seuil) ⇒ même forme que le GET ; négatif ou absent ⇒ 400 ; journal `MODULATION` cible `asset-settings:min-volume`, payload `{action, before, after}` |
| POST | `/api/admin/optimizer/runs` | ADMIN | Lance un run d'optimisation asynchrone (202) ; corps `{asset, walletId, cash0, endDate, profile, baseAmount?, seed?, sobolSamples?}` ⇒ `{id, state, progress, stage}` ; un seul run à la fois (409) ; **désactivé par défaut** (`tradeio.optimizer.enabled`, sinon 404) ; journal `RUN` — [`15-optimiseur.md`](../architecture/15-optimiseur.md) |
| GET | `/api/admin/optimizer/runs/{id}` | ADMIN | `{id, state RUNNING\|DONE\|FAILED\|CANCELLED, progress, stage, error, reportJson}` ; 404 si inconnu ou expiré (30 min) |
| DELETE | `/api/admin/optimizer/runs/{id}` | ADMIN | Annule le run ; même forme que le GET |
| GET | `/api/user/modulation-settings` | authentifié | `{settings{exposureMin, exposureMax, power, bias, regulationMarginPct} (stockés ou neutres 0/100/1/0 ; `regulationMarginPct` nul = défaut admin), limits{drawdownCapsPct{PRUDENT, BALANCED, DYNAMIC, FULL}, minBandWidthPts, powerMin, powerMax, biasMax, marginDefaultPct (défaut admin), marginMinPct, marginMaxPct (5–50)}}` |
| PUT | `/api/user/modulation-settings` | authentifié | Corps `{exposureMin, exposureMax, power, bias, regulationMarginPct?}` (les quatre premiers obligatoires ; la marge de régulation, en % de la largeur de bande dans [5, 50], est facultative : absente = inchangée) ⇒ même forme que le GET ; validation contre les limites admin courantes, 400 `{error}` sinon ; `riskCursor` inchangé. Pris en compte à la passe suivante (valeurs clampées aux bornes admin à ce moment-là) |
| POST | `/api/user/return-requests/preview` | authentifié | Corps `{walletId, mode IMMEDIATE\|LIMIT_PRICE, limitPct?}` ⇒ aperçu sans écriture `{direction, bande, exposurePct, gapUsd, marginUsd, firstDayUsd, dayCapUsd, orderCapUsd, capped, estimatedDays (nul en prix limite), estimatedTotalUsd, legs[], warnings[], minLinkValueUsd, excludedLinks[{asset, valueUsd}], noEligibleLink}` ; 409 `{code, error}` : `RETURN_DISABLED`, `KILL_SWITCH` (création seulement : l'aperçu passe avec un avertissement), `NO_REAL_LINK`, `ALREADY_ACTIVE`, `NO_SNAPSHOT`, `IN_BAND`, `NO_ELIGIBLE_LINK` (création seulement) ; 400 si requête invalide |
| POST | `/api/user/return-requests` | authentifié | Même corps, mêmes refus ; crée la demande `ACTIVE` (201) avec la bande et le sens de l'aperçu |
| DELETE | `/api/user/return-requests/{id}` | authentifié | Annule une demande `ACTIVE` du user (400 sinon) |
| GET | `/api/user/return-requests?walletId=` | authentifié | `{enabled, active, history[]}` : demandes (plus récente d'abord) avec leurs jours `{day, amountUsd, fmaxJson}` |
