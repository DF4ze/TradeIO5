---
statut: courant
vérifié_le: 2026-11-11
modifié_le: 2026-12-16
empreinte: 6d013ab618
---
# Flyway et défauts d'initialisation

Vérifié le : 2026-11-11 (`pom.xml`, `application.properties`, `db/migration/`, `FlywaySchemaTest`, `configuration/initializer/*`).

## État

Flyway est **actif** (local, recette, VPS prod depuis le 2026-11-11 ; prod à la version **V40** au 2026-12-13) : `spring.flyway.enabled=true`, `baseline-on-migrate=true`, `baseline-version=1` (`application.properties`), `spring.jpa.hibernate.ddl-auto=validate` (`application-dev/prod.properties`, gitignorés ; le fichier externe `/home/oklm/TradeIO/application-prod.properties` prime en prod). Les tests gardent `spring.flyway.enabled=false` (H2 `create-drop`).

- Base **vide** : Flyway applique `V1__init.sql` puis les migrations suivantes.
- Base **existante sans historique** (issue de `ddl-auto=update`) : baseline à V1 (aucune exécution de V1), puis migrations `V2+`. Le schéma de ces bases correspondait à V1 au 2026-11-11.
- `V1__init.sql` est généré depuis les entités (Hibernate, dialecte MySQL) : types, `enum` MySQL natifs, unicités, FK `ON DELETE CASCADE`.

## Règles

- Le schéma de référence = **entités JPA**. Toute modification d'entité (table, colonne, contrainte, valeur d'enum) = un **nouveau fichier `V<n>__description.sql`** dans `src/main/resources/db/migration/`. Plus aucun `ALTER` manuel.
- Une migration appliquée n'est **jamais modifiée** (checksum vérifié) ; on corrige par une migration suivante.
- Migration **idempotente** (rejouable en dev/recette) : conditionner chaque DDL par `information_schema` + `PREPARE`/`EXECUTE` (compatible MySQL 8 et MariaDB 10.11).
- Ne jamais supprimer dans une migration ce que le code lit encore : retirer d'abord le code, puis écrire la migration (un `V2` qui supprimait `preset_id` avant le retrait du code a fait échouer la recette du 2026-11-11).
- `ddl-auto=validate` : un écart entité/schéma empêche le démarrage.
- **Appli locale lancée dans JetBrains** : elle redémarre à chaque modif de fichier et applique la migration en cours d'écriture ; modifier ensuite ce fichier fait échouer le checksum au redémarrage suivant. Procédure : arrêter l'appli via le MCP JetBrains, écrire code + migration + tests, puis la relancer dans JetBrains une fois tout prêt.

`V6__base_rates_par_profil.sql` (taux de base par profil + marge k, 9 colonnes de `rainbow_modulation_control` ; appliquée en prod le 2026-11-24 ; les 8 colonnes de taux sont reprises puis supprimées par V9) : [`../architecture/08d-rainbow-modulation.md`](../architecture/08d-rainbow-modulation.md).

`V7__new_asset_proposal.sql` (table `new_asset_proposal`, propositions d'accueil d'un nouvel actif ; appliquée en prod le 2026-11-24) : [`../architecture/15m-pipeline-nouvel-actif.md`](../architecture/15m-pipeline-nouvel-actif.md).

`V8__asset_base_rate.sql` (table `asset_base_rate`, ligne de taux dédiée par actif écrite à la validation d'une proposition ; appliquée en prod le 2026-11-24 avec V6 et V7) : [`../architecture/15m-pipeline-nouvel-actif.md`](../architecture/15m-pipeline-nouvel-actif.md).

`V9__taux_de_base_unifies.sql` (appliquée en prod le 2026-11-24) : copie les 8 taux réels de `rainbow_modulation_control` vers 2 lignes `asset_base_rate` (BTC, ETH, `validated_by` = `migration V9`, `proposal_id` NULL) si elles n'existent pas, insère la table de calage si une ligne manque encore (base neuve), puis supprime les 8 colonnes `base_rate_<btc|eth>_<profil>` (`base_rate_margin_k` reste). Idempotente (information_schema + NOT EXISTS). Détail : [`../architecture/08d-rainbow-modulation.md`](../architecture/08d-rainbow-modulation.md).

`V10__actifs_dynamiques_socle.sql` (appliquée en prod le 2026-11-24, recette sur copie de prod OK) : crée `asset_blocklist` (symbole unique) et `asset_eligibility_settings` (ligne unique, `min_volume_usd`), ajoute `volume_24h_quote` et `volume_read_at` à `exchange_instrument`, copie les 4 taux BTC vers une ligne `asset_base_rate` PAXG (`validated_by` = `migration V10`, `proposal_id` NULL) si PAXG est absent et BTC présent. Idempotente (information_schema + PREPARE/EXECUTE, `IF NOT EXISTS`, `NOT EXISTS`). Détail : [`../architecture/08c-rainbow-chemin-achat-wallet.md`](../architecture/08c-rainbow-chemin-achat-wallet.md).

`V11__alarmes_categorie.sql` : ajoute `doctor_alarm.category` (enum `STRATEGY`/`SYSTEM`, défaut `SYSTEM`) et la valeur `INFO` à l'enum `doctor_alarm.severity` ; rattrape l'historique (`NEW_ASSET_PROPOSAL`, `LINK_SUSPENDED` et les `PLAN_PROBLEMS` « partiel / expiré / CLAMPED » sans motif technique passent STRATEGY, ces dernières rebaptisées `PLAN_STRATEGY` en `check_id` et `alarm_key` pour conserver leur acquittement). Idempotente (information_schema + PREPARE/EXECUTE). Détail : [`../architecture/12-doctor.md`](../architecture/12-doctor.md).

`V18__affectation_systeme.sql` : crée `system_affectation` (une ligne par actif : nom, Trend, Rainbow Up / Down, `updated_by`, `updated_at` ; unique par actif, FK vers `trend_preset` / `rainbow_preset`) ; aucune donnée reprise (absence de ligne = presets de base). Idempotente (`CREATE TABLE IF NOT EXISTS`). Détail : [`../architecture/13-espace-expert.md`](../architecture/13-espace-expert.md).

`V24__reinitialisation_mot_de_passe.sql` : ajoute `users.password_changed_at` et crée `password_reset_token`. Idempotente. Détail : [`../architecture/07-security.md`](../architecture/07-security.md#mot-de-passe).

`V25__source_bougies_one_trading.sql` : ajoute `ONE_TRADING` (en fin d'enum) à `asset_provider.source`, `candle.source` et `rainbow_live_binding_run.live_candle_source`. Idempotente (information_schema + PREPARE/EXECUTE). Détail : [`../architecture/04-market-data.md`](../architecture/04-market-data.md).

`V26__options_switch_rainbow.sql` : ajoute les trois colonnes d'options de switch à `rainbow_preset` et `rainbow_live_run`, et `switch_cooldown` / `virtual_cash` à `rainbow_live_engine_state` (défauts 0). Idempotente. Détail : [`../architecture/08e-rainbow-switch.md`](../architecture/08e-rainbow-switch.md).

`V27__wallet_virtuel_plus_haut.sql` : ajoute `wallet_peak` à `rainbow_live_engine_state` (défaut 0). Idempotente. Détail : [`../architecture/08e-rainbow-switch.md`](../architecture/08e-rainbow-switch.md).

`V28__notification_carry.sql` : ajoute la valeur `CARRY` à l'enum natif `notification.type`. Idempotente. Détail : [`../architecture/16-notifications.md`](../architecture/16-notifications.md).

`V30__retour_dans_la_bande.sql` : tables `return_request` et `return_request_day`, `execution_control` (`return_enabled` défaut 0, plafonds de retour nuls), `rainbow_live_order_plan_asset.origin`. Idempotente. Détail : [`../architecture/08d-rainbow-modulation.md`](../architecture/08f-rainbow-retour-bande.md).

`V32__retour_seuil_petits_montants.sql` : colonne nullable `execution_control.return_min_link_value_usd` (seuil des petits montants du retour, complété par `ExecutionControlInitializer`). Idempotente. Détail : [`../architecture/08f-rainbow-retour-bande.md`](../architecture/08f-rainbow-retour-bande.md).

`V31__notification_retour_bande.sql` : ajoute `RETURN_DONE`, `RETURN_CANCELLED`, `RETURN_SIGNAL_OPPOSITE` à l'enum natif `notification.type`. Idempotente. Détail : [`../architecture/16-notifications.md`](../architecture/16-notifications.md).

`V29__signal_nature_achat_vente.sql` : ajoute à `rainbow_live_run` les colonnes nullables `signal_buy_kind`, `signal_mult_zone`, `signal_sell_kind`, `signal_sell_fraction` (nature du signal du jour : achat déclenché ×3, multiplicateur de zone, vente). Idempotente. Détail : [`../architecture/08a-rainbow-entites.md`](../architecture/08a-rainbow-entites.md).

`V35__source_bougies_bitvavo_gate_eu.sql` : ajoute `BITVAVO` et `GATE_EU` (en fin d'enum) à `asset_provider.source`, `candle.source` et `rainbow_live_binding_run.live_candle_source`. Idempotente (information_schema + PREPARE/EXECUTE). Détail : [`../architecture/04-market-data.md`](../architecture/04-market-data.md).

`V36__user_ui_pref.sql` : crée `user_ui_pref` (préférences d'affichage par utilisateur et par clé, unique `user_id + pref_key`). Idempotente (`CREATE TABLE IF NOT EXISTS`).

## Restes legacy

`V5__nettoyage_legacy.sql` (appliquée en prod le 2026-11-23) a supprimé les restes du modèle d'avant les Affectations (colonnes `preset_id` et leurs FK / uniques, tables `rainbow_live_preset`, `rainbow_live_trend_config`, `rainbow_asset_strategy`, `rainbow_live_user_settings`, colonne `rainbow_live_preset_event.strategy_revision`), idempotente. Restent à nettoyer : [`../known-gaps/nettoyages.md`](../known-gaps/nettoyages.md).

## Base locale (dev)

- Base locale existante : le 1er démarrage pose le baseline V1 tout seul.
- Si une base a appliqué une migration retirée ou modifiée ensuite, `validate` refuse de démarrer : supprimer la ligne correspondante de `flyway_schema_history` (ou `flyway repair`) et remettre à la main le schéma dans l'état attendu. Une migration publiée n'est jamais retirée : on en ajoute une nouvelle.
- Écarts connus de la base locale vis-à-vis de V1 (sans impact tant qu'ils ne bloquent pas un `INSERT`) : colonne héritée `rainbow_modulation_control.rebalance_daily_cap_pct` (`NOT NULL`, sans entité). Une base locale trop dérivée se recrée depuis V1 + initializers.

## Générer / contrôler V1

| Commande | Effet |
|---|---|
| `mvn test -Dtest=FlywaySchemaTest -Dflyway.generate=true` | Réécrit `V1__init.sql` depuis les entités. **Ne plus l'utiliser** : V1 est figé ; une évolution d'entité = nouvelle migration. |
| `FlywaySchemaTest` avec `-Dflyway.check=true` (run configuration IntelliJ) | Échoue si `V1__init.sql` diverge des entités ; valable uniquement tant qu'aucune migration `V2+` ne change le schéma. |
| `test:tradeio-5` | Le schéma généré s'applique sur H2 (test de fumée). |

## Déployer une migration

Procédure complète (recette puis prod, retour arrière) : [`recette.md`](recette.md). Résumé : recette sur copie de la prod → dump prod → arrêt → démarrage (Flyway migre) → surveillance du journal. En cas de problème : lien `tradeio.jar` vers l'ancien jar ; restauration du dump seulement si une migration a modifié des données.

## Règle des défauts d'initialisation (valable dès maintenant)

Tout nouveau « défaut » de l'application (donnée de paramétrage devant exister au premier démarrage) est créé par un **initializer** (`configuration/initializer/`, `CommandLineRunner` + `@Order`), de façon **idempotente et élément par élément** : chaque élément absent est inséré, un élément existant n'est jamais écrasé (seuls les champs de synchronisation explicitement documentés peuvent l'être, ex. `AssetInitializer` pour `AssetProvider`). Pas de test global du type `count() == 0`.

Tables de cache de données publiques (non seedées par un initializer) : `exchange_instrument` (catalogue des paires, rempli à la demande par `InstrumentCatalog`).

Initializers existants : `AssetInitializer` (1), `AssetGroupInitializer` (2, groupe `USD` = USDC seul), `RoleInitializer` (10), `UserInitializer` (20), `HistoricalDataInitializer` (5, recharge `candle` et `etf_flow_snapshot` depuis les fichiers de backup si la table est vide), `ApiCredentialInitializer` (40, tous profils : clés du user System (CoinStats, Coinalyze, Twelve Data, Finnhub, SoSoValue) et clés Binance/Kraken/OKX d'OKlm lues dans les propriétés `tradeio.<fournisseur>.apiKey|secretKey` (OKX : `tradeio.okx.read.*` et `tradeio.okx.trade.*`, avec `passphrase`) des `application-*.properties` (gitignorés) ; clé absente => warning, rien semé), `WalletInitializer` (45), `WebProviderInitializer` (dont OKX, `https://www.okx.com`), `ContentSourceInitializer` (50), `ExecutionControlInitializer` (70, ligne `execution_control` kill switch engagé), `AssetEligibilitySettingsInitializer` (72, ligne `asset_eligibility_settings` à 1 000 000 USD, jamais modifiée ensuite), `RainbowModulationControlInitializer` (71, ligne `rainbow_modulation_control` aux défauts de `ModulationDefaults`, jamais modifiée ensuite), `ExpertBasePresetInitializer` (61, 9 presets système de base Trend / Rainbow Bull / Rainbow Bear, jamais modifiés ensuite), cf. [`../architecture/08-rainbow-live.md`](../architecture/08-rainbow-live.md).

## Données non recréées par les initializers

À sauvegarder avant de supprimer une base :

- Comptes utilisateurs autres que `OKlm` et `System` (créés à la main).
- Clés `api_credentials` dont la propriété correspondante est absente du `application-*.properties` du profil actif (à renseigner pour recréer sans saisie).
- État `enabled` des `provider` modifié manuellement (l'initializer repose `true`).
- Données historiques de marché (`candle`, `etf_flow_snapshot`) : sauvegardées chaque semaine par `HistoricalDataBackupJob` (`tradeio.backup.dir`, défaut `backup/historical`, fichiers `<table>.tsv.gz`, jamais écrasés par une table vide) et rechargées au démarrage par `HistoricalDataInitializer` si la table est vide et le fichier présent. Le dossier de backup doit être conservé hors de la base supprimée.
- Données d'exploitation : `video_contents`/`media_claims`/`llm_call_logs` (coût LLM), `transaction`.
- Branche décisionnelle (`decision_snapshots`, `scenario_snapshots`, `events`) : en pause ; un mécanisme de sauvegarde récurrente reste à définir si elle reprend.

`V37__indicateurs_macro.sql` : ajoute `VIX` et `REAL_YIELD` à l'enum `indicator_parameter_set.indicator_code`, et `FRED` aux enums de provider (`provider.code`, `wallet.web_provider_code`, `exchange_instrument.provider`). Idempotente. Détail : [`../architecture/05-external-providers.md`](../architecture/05-external-providers.md).

`V45__alerte_cash_bas.sql` : valeur `CASH_LOW` de l'enum `notification.type`, colonne `user_trading_settings.cash_alert_days`. Idempotente. Détail : [`../architecture/16-notifications.md`](../architecture/16-notifications.md#cash-bas).

`V44__token_mcp.sql` : crée `mcp_token` (hash unique, FK `users` en `ON DELETE CASCADE`). Idempotente (`CREATE TABLE IF NOT EXISTS`). Détail : [`../architecture/07-security.md`](../architecture/07-security.md#mcp-tokens-par-utilisateur).

`V39__video_digest.sql` : ajoute `video_contents.digest` (résumé, niveaux clés, scénarios en JSON) et repasse en `PENDING` les vidéos traitées ou écartées des 14 derniers jours, pour ré-extraction. Idempotente.

`V40__media_digest.sql` : crée `media_digests` (résumés globaux datés des vidéos). Idempotente.
