---
statut: decision
sujet: providers
cree_le: 2026-11-10
origine: memoire-claude-migree
modifié_le: 2026-12-06
empreinte: 1b28792bb1
---
# providers

> Décisions de Clem (tranchées). Ne pas re-questionner sans demande explicite. Le "comment c'est fait" est dans architecture/.

- Providers : OKX, Binance, Kraken ; planifiés : One Trading, Bitvavo, Revolut X, Gate EU.
- Revolut X : paires de clés par user (READ/TRADE), chiffrées ; BTC-USDC / ETH-USDC.
- Monétisation/ouverture légale : étude juridique, commission de performance en %, amis d'abord.

## Protocole d'ajout d'un provider (ordre imposé)

Décidé par Clem (2026-12-06), après le rejet du `client_id` One Trading (UUID v3 au lieu de v4), visible seulement sur un ordre réel.
1. **Base du connecteur** : code `WebProviderCode`, déclaration du provider dans l'onglet Providers de `/admin` (URL de base), authentification (`TradeCredentialService`), catalogue d'instruments (`lotSz`, `tickSz`, `costMin`), lecture des soldes.
2. **Lecture des bougies** : client de données de marché (H1 et D1, cotation USDC), branché sur le cache DB.
3. **Port d'ordres** : `SpotOrderPort` (submit / query / cancel / fills), validateur local, tests sur serveur HTTP local (aucun appel réel).
4. **Test d'ordre réel** (testeur de `/admin`) : demander à Clem de le faire, ordre minimal sous les plafonds, kill switch levé le temps du test. Il confirme le fonctionnement et les formats exigés par l'exchange (identifiant client, statuts, frais).
5. **Après le test réel** : corriger ce qu'il révèle, retirer de `architecture/14a-ports-exchanges.md` les mentions « jamais passé d'ordre réel » / « à confirmer sur un ordre réel », et mettre `architecture/` à jour.
