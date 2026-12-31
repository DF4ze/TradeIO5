---
statut: gap
vérifié_le: 2026-11-08
modifié_le: 2026-12-31
empreinte: 257e0836a0
---
# Front — écarts restants

Vérifié le : 2026-11-08.

| Écart | État |
|---|---|
| Écran **Données** (`asset_provider`, `candleSource`) | bloqué : aucun endpoint ; `AssetInitializer` écrase les valeurs au démarrage (à résoudre avant) |
| Page **Santé** (état des sources, jobs) | aucun back |
| Admin en pages séparées | non fait : `/admin` garde ses onglets, habillés charte |
| Dépôts / retraits (crypto) | non suivis : une vente supérieure aux achats connus est plafonnée (`incomplete`) ; à gérer via un registre de transferts (dépôt = coût d'entrée à renseigner ou prix du jour, retrait = sortie au PRU sans gain, transfert entre wallets du même utilisateur = PRU reporté). Le PnL par actif n'est pas affecté par les dépôts/retraits de stables ; la courbe de patrimoine l'est (« hors dépôts/retraits ») |

## TODO (idées validées, non faites)

| Sujet | Détail |
|---|---|
| **Sélection de profil « puissance »** (Réglages stratégiques) | remplace la tuile « Profil de départ » retirée : choix d'un profil réglant la puissance d'achat/vente, accessible aussi hors mode Avancé (où la bande n'a plus de réglage à l'écran) |
| **Déclarer un bug** | bouton pour envoyer un message directement à Clem |
| **Volet gauche réductible** | flèche en haut à droite du nom de l'app ; réduit => icônes seules |
| **Kill switch (mode admin)** | icône gros interrupteur rouge / vert |
| **Compteur d'alertes** | reporté sur le menu Administration |
| **Gestion des utilisateurs (admin)** | invitation automatique (envoi de la clé par l'ami) à la place du collage manuel ; rôle « lecture seule » |
| **Guide de première visite** | un nouvel utilisateur arrive sur une page d'accueil vide. Fenêtre guide par-dessus l'app : providers (ajout) puis actifs, etc. |
| **Pages d'aide** | une ou plusieurs pages pour comprendre le fonctionnement de l'application à la demande |
| **Tutoriels de création de clé API** | un par exchange (OKX, Kraken) : permissions à cocher (Kraken : y compris « Query ledger entries »), retraits désactivés, restriction d'IP (adresse du serveur) ; à relier au guide de première visite |
| Réglages utilisateur : canal d'alerte | in-app aujourd'hui ; e-mail / Telegram à ajouter : [`notifications.md`](notifications.md) |
| Réglages utilisateur : digest | résumé périodique (quotidien/hebdo) |
| Réglages utilisateur : sécurité | 2FA, sessions actives |
| Réglages utilisateur : export | CSV des ordres et du PnL |
| Réglages utilisateur : suppression du compte | + export RGPD |
| Autres idées | pause par lien, fréquence de passe, stablecoin de passerelle préféré, devise d'affichage, fuseau horaire, mode discret, « revenir aux valeurs du profil » |
| **Date de départ globale du comptage** (à étudier) | un seul réglage utilisateur appliqué à toutes les courbes / stats (accueil, Actifs gérés, fiche…), date exacte libre, pour repartir après des manipulations (transferts entre providers) ; aujourd'hui seule la fiche actif a une date, par lien |
| **Prise en compte des dépôts / retraits** (à étudier) | un transfert manuel d'actif entre providers fausse prix moyen, PnL, etc. : registre de transferts (voir la ligne « Dépôts / retraits » ci-dessus) |
