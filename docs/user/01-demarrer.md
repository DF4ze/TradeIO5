---
statut: courant
sujet: aide utilisateur, Comment démarrer ?
id: demarrer
titre: Comment démarrer ?
groupe: Démarrer
ordre: 3
résumé: Ajouter un exchange, choisir ses actifs, régler son profil.
public: true
modifié_le: 2026-12-18
empreinte: a4dfd3f520
---
# Comment démarrer ?

TradeIO achète pour vous, chaque jour, de petits montants d'actifs sur vos exchanges, selon une stratégie. Vous gardez la main : vos fonds restent chez vos exchanges et TradeIO ne peut pas retirer. Comptez une vingtaine de minutes pour tout mettre en place.

## Avant de commencer

Il vous faut :
- un compte chez au moins un exchange pris en charge (par exemple Kraken, OKX, One Trading ou Revolut X). Pas encore de compte ? Voir [Ouvrir un compte chez un exchange](#ouvrir-compte) ;
- de l'argent déjà présent sur ce compte, de préférence en **USDC** : c'est lui qui servira aux achats ;
- quelques minutes pour créer une clé API chez l'exchange.

## 1. Ajouter un exchange

Rendez-vous sur [Gérer mes exchanges](#exchanges) et créez une clé API chez votre exchange :
- cochez **uniquement** les droits de **lecture** et de **trading** ;
- laissez les **retraits désactivés** : TradeIO n'en a jamais besoin ;
- si l'exchange le permet, **limitez la clé à l'adresse IP de TradeIO** (affichée sur la page, avec un bouton Copier).

Collez ensuite la clé dans TradeIO et utilisez **Tester** pour vérifier qu'elle fonctionne. Vous pouvez commencer avec la seule clé de **lecture** : TradeIO voit alors votre compte et peut simuler, mais ne passera aucun ordre tant que la clé d'**écriture** n'est pas enregistrée.

## 2. Choisir les actifs

Dans [Actifs gérés](#actifs-geres), utilisez le bouton d'ajout :
1. choisissez la crypto (BTC, ETH…) ;
2. choisissez l'exchange où l'acheter : TradeIO compare les frais de chaque route et présélectionne la moins chère ;
3. fixez le **montant de base par jour** (10, 25, 50 ou 100 $, ou un montant libre).

Chaque couple actif + exchange s'appelle un **lien**. Un lien nouvellement créé n'envoie pas encore d'ordres réels.

## 3. Régler votre profil

Dans [Réglages](#reglages), choisissez un profil : **Prudent**, **Équilibré**, **Dynamique** ou **Full**. Il fixe la part de votre argent que TradeIO peut investir en cryptos. En cas de doute, commencez par Prudent ou Équilibré : vous pourrez changer plus tard.

## 4. Vérifier en simulation

Sur la ligne de votre lien (dans Actifs gérés), passez le mode sur **Simulation** : TradeIO joue toute la chaîne (décision, montant, frais) et l'affiche dans le [Journal](#journal), **sans rien envoyer à l'exchange**. Laissez tourner quelques jours pour comprendre comment il se comporte.

## 5. Passer en réel

Quand vous êtes à l'aise, passez le mode sur **Actif**. TradeIO calcule alors les frais de la route d'achat et vous demande **une validation** (exchange, route, frais). Une fois confirmée, le premier ordre réel peut partir à la prochaine passe.

À tout moment, vous pouvez repasser en **Simulation** ou **Désactivé** : le lien s'arrête immédiatement pour les prochains jours.

## 6. Suivre

- **[Accueil](#accueil)** : votre patrimoine, vos profits, la décision du jour. Vous pouvez réorganiser l'écran.
- **[Journal](#journal)** : une case par jour, avec le détail de chaque décision.
- **[Macro](#macro)** : le contexte du marché, expliqué simplement.
- **Notifications** : la cloche (en haut) ou votre pseudo (en bas du menu) vous alerte si besoin ; réglez-les dans [Réglages](#reglages).

## Questions fréquentes

**Rien ne s'est passé aujourd'hui, c'est normal ?** Oui, très souvent. TradeIO n'achète pas tous les jours : si le marché ne s'y prête pas, la décision est « Sans action ». Le Journal indique pourquoi.

**Combien dois-je mettre ?** C'est vous qui décidez. Le montant de base par jour est celui d'une journée « normale » : TradeIO l'ajuste ensuite selon le marché. Plus votre cash est important par rapport à ce montant, plus vous avez de jours d'autonomie (visible sur l'Accueil).

**Et si je n'ai plus de cash ?** Les achats sont bloqués (décision « Bloqué », avec la raison indiquée dans le Journal) et vous êtes prévenu par une alerte « cash bas ». Ajoutez des fonds sur l'exchange, TradeIO reprend tout seul.

**Puis-je tout arrêter ?** Oui : passez chaque lien en Désactivé, ou supprimez la clé d'écriture dans [Exchanges](#exchanges).
