---
statut: courant
sujet: aide utilisateur, Gérer mes exchanges
id: exchanges
titre: Gérer mes exchanges
groupe: Pages
ordre: 9
résumé: Clés API (permissions, retraits désactivés, restriction d'IP) et tutoriel par exchange.
public: true
modifié_le: 2026-12-27
empreinte: bd08c55231
---
# Exchanges

Ici, vous reliez TradeIO à vos plateformes d'échange (par exemple Kraken, OKX, One Trading, Revolut X) grâce à des **clés API**. Une clé API est un accès limité que vous créez chez l'exchange et que vous donnez à TradeIO : elle ne permet que ce que vous avez coché.

Pas encore de compte chez un exchange ? Voir [Ouvrir un compte chez un exchange](#ouvrir-compte).

## Les deux clés

- **Clé lecture seule** : permet à TradeIO de **voir** votre solde et vos transactions. Sans elle, rien ne s'affiche.
- **Clé écriture (trading)** : permet de **passer des achats et des ventes**. Sans elle, **aucun ordre n'est possible**, mais TradeIO peut observer et simuler.

Une clé enregistrée est **chiffrée** et n'est plus jamais affichée : seuls les 4 derniers caractères de la clé de lecture restent visibles.

## Créer une clé en sécurité (chez l'exchange)

- cochez **uniquement** lecture et trading ;
- **laissez les retraits désactivés** : TradeIO n'en a jamais besoin ;
- si l'exchange le propose, restreignez la clé à l'**adresse IP de TradeIO** (carte « Adresse IP de TradeIO » sur cette page, avec un bouton Copier) ;
- ne réutilisez pas la même clé ailleurs.

## Ajouter un exchange

Bouton **+ Ajouter un exchange** (parmi ceux qui ne sont pas encore connectés), puis saisissez vos clés dans les formulaires de la page. Un exchange est facultatif tant que vous ne gérez aucun actif.

Pour certains exchanges (aujourd'hui Revolut X), la clé se **génère en trois temps** :
1. **Générer la clé** dans TradeIO ;
2. copier la **clé publique** affichée (avec son empreinte) et l'enregistrer chez l'exchange (valable 24 h, vous pouvez **Régénérer** ou **Annuler**) ;
3. coller la **clé API reçue** et **Valider et enregistrer** : TradeIO vérifie qu'elle fonctionne avant de la stocker.

## Gérer vos clés

Pour chaque exchange, ouvert dans le détail :
- **Tester** : vérifie que la clé fonctionne (utile après une erreur) ;
- **Remplacer** : saisissez la nouvelle clé (par exemple après une rotation) ;
- **Supprimer** (confirmation en deux clics, avec les actifs touchés) : retire la clé. Supprimer la clé de **lecture** **archive** les actifs liés à l'exchange. Supprimer la clé d'**écriture** coupe immédiatement leur exécution réelle.

Les pastilles **Lecture / Écriture** de la liste indiquent d'un coup d'œil ce qui est enregistré, avec les actifs liés.

## Actifs disponibles

La carte liste les actifs que cet exchange permet d'acheter (volume sur 24 h, badges d'éligibilité, « Déjà géré »). **Lancer la découverte** relit le catalogue public de l'exchange pour mettre la liste à jour. Au-delà de 12 actifs, une recherche par symbole apparaît. Un lien vous mène vers l'ajout d'un actif ([Actifs gérés](#actifs-geres)).

## Supprimer un exchange

**Supprimer cet exchange** (confirmation en deux clics) retire l'exchange et **archive** tous ses liens : ils ne passeront plus d'ordres. L'historique reste consultable.

## Questions fréquentes

**Mes soldes n'apparaissent pas.** Vérifiez que la clé de **lecture** est enregistrée et utilisez **Tester**. Vérifiez aussi que la restriction d'IP chez l'exchange inclut bien celle de TradeIO.

**Une clé a été rejetée.** Les droits sont souvent en cause : lecture et trading doivent être cochés, les retraits non. Recréez la clé et remplacez-la.

**TradeIO peut-il retirer mon argent ?** Non : la clé ne doit jamais avoir le droit de retrait, et c'est ce que vous cochez chez l'exchange qui compte.
