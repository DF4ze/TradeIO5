---
statut: gap
sujet: Études à mener (frais des exchanges, cadre légal / tarification, mentions des API, veille YouTube, tour du MCP, traces d'inscription, logs applicatifs)
modifié_le: 2026-12-25
empreinte: 2eda06dc94
---
# Études à mener

Non commencées.

## 1. Coût réel par exchange et par actif

But : quel exchange coûte le moins, actif par actif (BTC, ETH, PAXG…) ?
- Coût total d'un ordre : frais maker / taker + spread + slippage (+ dépôt / retrait, passerelle éventuelle), à la taille réelle des ordres DCA (petite et grosse).
- Liquidité : quel risque à aller sur un exchange peu liquide mais à frais très bas (ex. One Trading, 0,01) contre un exchange liquide à 0,8 % ? (profondeur du carnet, spread, ordre non exécuté, fiabilité / contrepartie de l'exchange).
- Taux cités à vérifier sur les grilles officielles.

Base existante : [étude frais / liquidité stablecoin](../etudes/etude-trading-stablecoin-frais-btc-eth-paxg.md).

## 2. Cadre légal et tarification de l'application

But : dans les grandes lignes, quel modèle de prix reste du simple éditeur / loueur de logiciel ?
- Commission sur le PnL positif : bascule probable dans la réglementation financière (MiCA, AMF), beaucoup plus stricte.
- Location du logiciel : législation plus souple, mais un prix unique (ex. 20 €/mois) est disproportionné pour 100 € déposés et négligeable pour 100 000 €.
- **Question centrale** : des forfaits par tranche d'argent présent sur les wallets sont-ils possibles sans requalification (assimilation à des frais sur encours) ?
- À couvrir aussi : clés API de trading détenues par le service (conseil / gestion pour compte de tiers ?), alternatives de paliers non liés à l'encours (nombre d'actifs, d'exchanges, montant DCA configuré, fonctionnalités).

Étude ouverte : [monétisation](../etudes/etude-monetisation.md), décision de Clem attendue.

Position antérieure (commission de performance) : [providers](../decisions/providers.md) => à réexaminer selon le résultat.

## 3. Mentions et conditions d'utilisation des sources de données

But : vérifier, pour chaque API utilisée, les obligations d'attribution, de lien, de clause dans les CGU, et les restrictions d'affichage à des tiers.
- Fait : FRED (page Macro + CGU).
- À vérifier : Twelve Data, Yahoo Finance (endpoint non officiel), CoinStats, DefiLlama, SoSoValue, Coinalyze, ForexFactory, Finnhub, exchanges.
- YouTube : la veille récupère les transcriptions hors API officielle (Innertube) et la page Macro montre des avis qui en sont tirés => à confronter aux conditions YouTube avant une ouverture au public.

## 4. Indicateur YouTube (veille média) à réanalyser

Constaté par Clem sur la carte YouTube de la page Macro :
- des vidéos publiées sur YouTube n'apparaissent pas (reprise des erreurs, découpage des longues vidéos et affichage de toutes les vidéos ingérées faits : à revérifier à l'usage) ;
- certaines informations d'une vidéo ne sont pas retranscrites (résumé, niveaux, scénarios ajoutés : à juger à l'usage).
- plus tard : vocal quotidien du résumé global envoyé aux utilisateurs par Telegram.

À examiner sur toute la chaîne : ingestion (RSS), transcription, extraction des avis (couverture), affichage (fenêtre 14 jours).

Pistes OpenRouter : [étude](../etudes/etude-openrouter-features.md).

## 5. Tour du MCP TradeIO pour un usage agentique

But : que le MCP fournisse toutes les infos dont un agent a besoin pour travailler réellement sur les données de l'utilisateur.
- Aujourd'hui ([tools](../api/mcp-tools.md)) : marché (indicateurs, stratégies, opinions, DCA, calendrier macro) et données de l'utilisateur (soldes, liens, frais, exposition, décisions, PnL, transactions).
- Non exposé : détail des ordres (étapes, prix d'exécution), historique de patrimoine.
- Cadrage (Clem) : utilisateurs aussi concernés ; lecture seule, définitivement ; compatible avec tout type d'agent ; v1 = agents locaux uniquement (tunnel SSH).
- Authentification du MCP par token utilisateur : en place ([sécurité](../architecture/07-security.md#mcp-tokens-par-utilisateur)) ; lots 0 à 3 codés ([roadmap](../etudes/etude-mcp-agentique.md), [tests à jouer et reliquats](mcp-reliquats.md)).
- TODO (après v1) : réfléchir à une ouverture sur Internet (tunnel SSH trop contraignant) => HTTPS public, OAuth pour les agents cloud ; à confronter à la décision [accès des amis](../decisions/acces-amis-tunnel-ssh.md).
- Aide utilisateur : faite ([décision](../decisions/aide-utilisateur.md)), 11 pages publiées ; reste la relecture de Clem et les liens depuis l'accueil de démarrage / infobulles.

## 6. Traces des inscriptions : obligations légales

TODO. Faut-il (ou a-t-on le droit de) conserver la trace des inscriptions et des comptes retirés : durée de conservation, droit à l'effacement (RGPD), obligations fiscales sur les transactions et ordres. État actuel : [aucune suppression](../decisions/acces-amis-tunnel-ssh.md).

## 7. Logs applicatifs : niveaux et diagnostic

But : garder des logs qui aident au diagnostic (volume d'INFO conservé), rendre les vrais problèmes visibles.
Constat prod (journald + `/home/oklm/TradeIO/logs`, semaine du 2026-12-18) : ~100 Ko / jour en médiane, 42 Mo au total, rotation 30 j => pas de problème de place.
- Niveaux : situations attendues en `WARN` à chaque passage (`CachingMarketDataApiClient` « Mismatch bougies », `MarketDatasetEngine` « HISTORIQUE COMPLÉTÉ » / « SUBSTITUTION », `OKBUSDT` invalide sur Binance) ; elles pèsent sur le seuil `LOG_ERRORS:WARN` (50 / 24 h).
- Échecs de candles Revolut X répétés (`RevolutXMarketDataApiClient`) : cause à chercher.
- Twelve Data `429` (quota épuisé, DXY invalide).
- Pics : 24 Mo en un jour (2026-12-05), lignes `SizingCore`, probablement le `WARN` « achat ET vente sur la même bougie » émis en boucle de simulation (contraire à [`CODING_RULES`](../CODING_RULES.md), à vérifier).
- Répétitions : dédoublonner les messages identiques.
- Corrélation : aucun MDC (id de run, user).
- Tiers : le client Binance logue chaque URL en `INFO` ; stacktrace complète à chaque erreur `getUpdates` Telegram.

