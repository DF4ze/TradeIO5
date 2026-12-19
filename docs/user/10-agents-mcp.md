---
statut: courant
sujet: aide utilisateur, Connecter un agent (MCP)
id: agents-mcp
titre: Connecter un agent (MCP)
groupe: Agents
ordre: 12
résumé: Créer un token et brancher un agent en lecture seule.
public: true
modifié_le: 2026-12-18
empreinte: 978ee7e6bf
---
# Connecter un agent (MCP)

Vous pouvez laisser un assistant IA (un « agent ») **consulter vos données TradeIO** pour répondre à vos questions : « combien ai-je investi ? », « pourquoi pas d'achat hier ? », « quels sont mes frais ? ». Le protocole utilisé s'appelle **MCP**.

L'accès est en **lecture seule** : l'agent regarde, il ne peut ni acheter, ni vendre, ni modifier vos réglages ou vos liens. Il ne voit que **vos** données.

## Donner accès à un agent

1. Ouvrez **Réglages → Utilisateur → Accès agents**.
2. Créez un accès (un par agent ; donnez-lui un nom pour le reconnaître).
3. **Copiez le token tout de suite** : il n'est affiché qu'une seule fois. Un exemple de configuration est proposé, prêt à copier.
4. Collez-le dans la configuration de votre agent, avec l'adresse indiquée sur la page (elle se termine par `/mcp`) et l'en-tête `Authorization: Bearer` suivi de votre token.

Vous pouvez avoir plusieurs accès (un par agent) et les voir listés avec leur date de création.

## Retirer un accès

Dans la même carte, **Révoquer** l'accès (deux clics pour confirmer). L'agent est immédiatement coupé. Si vous perdez un token ou avez un doute : révoquez-le et créez-en un nouveau.

> Traitez le token comme un mot de passe : ne le partagez pas et ne le collez pas dans un message.

## Ce que l'agent peut faire

| Pour répondre à… | L'agent consulte |
|---|---|
| « Combien ai-je en tout ? Combien de jours d'autonomie ? » | vos soldes : cash, actifs, total, dépense journalière, autonomie |
| « Quels actifs gère TradeIO, dans quel mode ? » | vos liens : actif, exchange, mode d'exécution, montant de base, part vendable, route, suspension |
| « Quels frais pour acheter 200 $ de BTC ? » | un devis par exchange : route, frais, coût total estimé |
| « Suis-je trop exposé ? » | l'exposition globale, par exchange et par actif, avec votre bande |
| « Pourquoi cette décision hier ? » | les décisions par lien et par jour : action, montant, raison, état de la stratégie, exécution |
| « Combien ai-je gagné ? » | le gain latent et réalisé (sur 7 j, 30 j, 90 j, 1 an ou tout), les frais, le détail par actif |
| « Quelles transactions ai-je faites ? » | vos trades avec frais, par page |
| « Comment utiliser TradeIO ? » | **cette aide** (pages publiques) |

L'agent peut aussi consulter des outils d'analyse de marché (indicateurs, avis, calendrier macro, simulateur DCA) qui ne dépendent pas de votre compte.

## À savoir pour bien l'utiliser

- **Statut d'exécution** dans les décisions : *REAL_EXECUTED* = au moins une étape réellement exécutée ; *REAL_NOT_EXECUTED* = ordre prévu mais non exécuté ; *SIMULATION* = lien simulé ; *NO_ORDER* = aucun ordre ce jour-là.
- **Exposition** : deux vues existent. Celle de l'appli (actifs hors stables ÷ valeur totale) et celle du moteur à la dernière passe (actifs liés + USDC). Elles peuvent légèrement différer.
- **Limites de lecture** : l'agent n'a pas vos dépôts ni retraits ; la date du « dernier trade connu » n'est pas la date d'import.
- **Protection des exchanges** : les réponses coûteuses sont mises en cache environ une minute et limitées en nombre d'appels par minute ; si l'agent reçoit un refus, qu'il patiente un instant.
- **Montants** : tout est en USD / USDC.
- Si l'agent se trompe, demandez-lui de citer la source (tool utilisé) et vérifiez dans l'appli ([Accueil](#accueil), [Journal](#journal)).

## Exemples de questions utiles

- « Résume mon patrimoine et mon exposition par exchange. »
- « Pourquoi TradeIO n'a rien acheté d'ETH cette semaine ? »
- « Quel est le coût total de mes frais depuis le début ? »
- « Compare ce que j'ai acheté ce mois-ci à mon montant de base. »
- « Explique-moi ce que veut dire "Carry" dans mon Journal. » (l'agent lira cette aide)

Cet agent peut aussi lire cette aide pour vous expliquer l'application, y compris cette page.
