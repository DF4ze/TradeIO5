---
statut: gap
modifié_le: 2026-12-14
empreinte: a29a57ad65
---
# Rainbow DCA ATR — intentions et idées (rien de codé sauf mention)

Suite de [`rainbow-dca-chantiers-ouverts.md`](rainbow-dca-chantiers-ouverts.md) (numérotation conservée).

## 7. Interface utilisateur : modes et alertes (intentions, pas de code)

- **Modes de réglage** par utilisateur (choix stocké en base, sélecteur déjà présent sur la page) : *Expert* (tous les paramètres, Trend Mix et jeux Bear/Bull éditables) est livré ; restent *Auto*, *Simple* (curseurs seulement) et *Avancé* (paramètres les plus influents). Un bench en ligne (comparable au pinescript sous TradingView) est envisagé pour chacun des modes.
- **Alerte utilisateur** quand le portefeuille devient pleinement exposé (plus de stablecoin disponible) : inviter à ajouter des fonds. Dépend du vrai wallet et du curseur d'exposition.

## 8. Fee Test et jugement des benchs utilisateur (intentions, pas de code)

- **Fee Test** : fait pour le chemin d'achat (étape a du lot B, `FeeTest` + `path-quote`) : coût total (frais réels + demi-spread + slippage) < 0,2 % GREEN, jusqu'à 0,8 % WARNING, au-delà RED. Reste à brancher : test à la sélection d'une paire dans le formulaire, extension aux autres connexions.
- Extensible aux « Bench online » ; à terme, un système qui juge les benchs des utilisateurs, surtout ceux à PnL négatif.
- Contexte chiffré : [`etudes/etude-trading-stablecoin-frais-btc-eth-paxg.md`](../etudes/etude-trading-stablecoin-frais-btc-eth-paxg.md).
- **Token de l'exchange** (OKB chez OKX, KRAKEN chez Kraken…) : détenir ce token donne souvent une remise sur les frais. Le Fee Test le signale à l'utilisateur (palier actuel, économie potentielle). Option plus tard : achat automatique d'une petite quantité du token pour couvrir/réduire les frais — nécessite l'exécution réelle, donc hors lecture seule. Les remises et seuils sont à vérifier par exchange.
- **Liens stratégie / provider / actif : points ouverts.** Nom définitif remplaçant « binding » ; clé du lien (provider, actif) vs (wallet, actif) ; `Strategy` comme entité distincte ; état moteur indépendant par lien (aujourd'hui partagé par Affectation). Cf. [`../etudes/etude-liens-strategie-provider-actif.md`](../etudes/etude-liens-strategie-provider-actif.md) §6.

## 9. Jonglage entre actifs (idée future, non faite)

Au lieu de repasser par USDC, utiliser un actif comme monnaie de cotation d'un autre : acheter BTC avec le Rainbow BTC/USDC, puis PAXG avec le Rainbow **PAXG/BTC** (pas PAXG/USDC). Complexe (capital commun multi-cotations, presets sur ratios) : après la passerelle non stable ([`../etudes/etude-passerelle-actif-non-stable.md`](../archive/etudes/etude-passerelle-actif-non-stable.md)).

Point PAXG (2026-10-12) : pour l'instant le signal et l'exécution PAXG restent sur PAXG/USDC (route `USDC -> BTC -> PAXG` déjà complète). Lire le signal sur PAXG/BTC (cotation de la jambe 2) est un dilemme à traiter dans une étude à part entière ; le Rainbow PAXG se comportant très différemment selon le provider (constat TradingView), cette étude suppose d'abord la source de candles propre au lien ([`../etudes/etude-source-candles-provider-du-lien.md`](../archive/etudes/etude-source-candles-provider-du-lien.md)).

## 11. Chaîner les traitements quotidiens plutôt que des crons indépendants (étude à faire)

Idée de Clem (2026-10-19). Aujourd'hui la chaîne quotidienne repose sur des crons séparés : passe Rainbow `tradeio.rainbow-live.pass-2355-cron` (23:55 UTC), plan d'ordres `tradeio.execution.plan-cron` (23:58), exécution `tradeio.execution.run-cron` (23:59, actif en prod). Chaque étape est calée sur une heure fixe, sans savoir si la précédente est terminée.

Question : vaut-il mieux enchaîner les étapes (la fin de l'une déclenche la suivante) ?

Risque à étudier : si une étape devient plus longue (plus d'actifs, de liens, de providers, candles lentes ; la passe prend déjà ~8 s pour 3 presets), l'étape suivante peut démarrer alors que la précédente n'est pas finie et lire des runs incomplets. Les plans d'ordres expirent 5 min après leur création (`plan-ttl=PT5M`) : un enchaînement par cron doit donc rester dans cette fenêtre, ce que le chaînage garantirait mieux.

À couvrir par l'étude : orchestrateur unique ou événements, comportement en cas d'échec d'une étape (arrêt de la chaîne ou poursuite), reprise, idempotence, observabilité, lien avec le kill switch et le `DecisionOrchestrator` (cron 06:00).

## 12. Bascule automatique fiat → USDC (idée)

Idée de Clem (2026-12-07) : convertir automatiquement le fiat arrivé sur l'exchange en USDC pour engager les virements automatiques dans le moteur. Faisabilité, conception et points à trancher : [`etude-bascule-fiat-usdc`](../etudes/etude-bascule-fiat-usdc.md).

## 13. Retour dans la bande : bornes Rainbow décalées (idée écartée pour l'instant)

Idée de Clem (2026-12-08), non faite, à ne pas oublier : décaler les bornes de prix du Rainbow selon le dépassement de la bande d'exposition, pour que le Rainbow déclenche plus tôt de lui-même (mécanisme « A » de la [décision](../decisions/modulation-exposition-puissance.md)). Le retour actif (mécanisme C) est codé, éteint par défaut : [`08f`](../architecture/08f-rainbow-retour-bande.md).

À cadrer avant tout code : sens exact (bornes de prix du Rainbow, pas marge d'exposition), effet sur le signal (pine `tools/pine/rainbow_dca_v3_atr_moon.pine`, preset), parité live/rejeu, extinction par défaut. Reprise conseillée après le premier retour réel.
