---
statut: courant
sujet: aide utilisateur, Réglages
id: reglages
titre: Réglages
groupe: Pages
ordre: 8
résumé: Réglages utilisateur et stratégiques.
public: true
modifié_le: 2026-12-30
empreinte: 79b2f4eda1
---
# Réglages

Deux onglets : **Stratégie** (comment TradeIO investit) et **Utilisateur** (votre compte, vos alertes, votre affichage).

# Onglet Stratégie

## Votre profil

Le profil fixe la **bande d'exposition** : la part de votre patrimoine que TradeIO accepte de garder en cryptos (le reste est en stablecoins). TradeIO cherche à rester dans cette bande en achetant ou vendant en conséquence.

| Profil | Bande |
|---|---|
| **Prudent** | 20 – 50 % |
| **Équilibré** | 30 – 70 % |
| **Dynamique** | 40 – 90 % |
| **Full** | 0 – 100 % (toute l'échelle) |

Choisir un profil remplace la bande, mais **conserve** vos réglages de puissance, de biais et de marge. Dès que vous modifiez un réglage à la main, le profil passe en **Custom** (puce « Custom (non enregistré) » tant que vous n'avez pas enregistré). Le plus simple : choisissez le profil qui vous ressemble et laissez faire.

Sous le profil, une note indique le **plafond de baisse (drawdown)** associé : c'est un repère utilisé par le simulateur, il n'a **aucun effet sur les ordres**.

## La modulation (mode d'affichage Avancé)

- **Bande** : bornes Min et Max d'exposition. La bande porte sur votre exposition **tous exchanges réunis** et l'affiche pour que vous placiez les bornes en connaissance de cause. Les curseurs sont en haut ; l'aperçu en dessous est en lecture seule.
- **Marge de régulation** : largeur de la zone de transition près de chaque borne. Plus elle est grande, plus la zone libre (où TradeIO ne corrige rien) est étroite et plus la régulation commence tôt.
- **Puissance** : agit sur tous les montants, achats et ventes. 1× = neutre ; au-dessus, TradeIO investit et vend plus fort ; en dessous, plus doucement.
- **Biais achat / vente** : plus positif = achats favorisés, plus négatif = ventes favorisées. 0 = neutre.

La bande s'applique à l'**exposition globale** : positions ÷ (positions + cash), tous vos exchanges réunis. Aucun argent n'est déplacé entre exchanges : un achat se fait avec le cash de l'exchange concerné, une vente avec ce qu'il détient. Si un exchange est illisible depuis plus de 2 jours, les achats sont suspendus.

Quand le cash d'un exchange diminue, les achats **ralentissent** : un achat ne dépasse pas une fraction du cash restant (1/10 par défaut). La part non achetée n'est pas reportée.

L'**historique** conserve chaque changement (profil choisi ou modification manuelle), avec l'avant et l'après.

## Proportions entre actifs (Avancé)

Facultatif. Vous pouvez donner à chaque actif un **plafond**, en % de votre exposition maximale. Exemple : portefeuille de 1 000 $, exposition max 30 %, BTC 60 % et ETH 40 % => au plus 180 $ de BTC et 120 $ d'ETH (tous exchanges réunis). Un actif laissé vide n'a pas de limite.

Un plafond atteint **bloque les achats** de cet actif (ordres du signal, retour dans la bande et rachat au retour en tendance haussière compris) ; rien n'est vendu pour y revenir. Des plafonds bas peuvent empêcher d'atteindre votre exposition minimale.

## Que se passe-t-il hors de la bande ?

Si l'exposition sort de la bande (par exemple vous avez resserré la bande, ou le marché a beaucoup bougé), TradeIO évite d'acheter quand vous êtes au-dessus de la borne haute (et de vendre sous la borne basse). Un bloc **Retour dans la bande** (s'il est activé par l'administrateur) vous permet de ramener l'exposition dans la bande par des **ordres étalés** sur plusieurs jours, sans attendre un signal. Vous voyez d'abord un **aperçu** (écart, premier ordre, plafonds, durée estimée), puis vous **confirmez**. Le retour s'annule tout seul quand l'exposition est revenue dans la bande, et vous pouvez l'**annuler** à la main. Deux modes : immédiat, ou jusqu'à un **prix limite** que vous fixez.

## Influence macro (Avancé)

Permet au contexte économique de moduler les montants. Quatre modes :
- **Off** : la macro n'agit pas ;
- **A · Frein** : macro défavorable → les achats sont réduits ;
- **B · Frein + vente** : achats réduits et ventes augmentées ;
- **C · Symétrique** : macro défavorable → achète moins et vend plus ; macro favorable → achète plus et vend moins.

Vous réglez aussi l'**intensité** (bornée par l'administrateur) et voyez l'**effet du jour**. Un bandeau précise si la fonction est **coupée par l'administrateur** (aucun effet) ou **en observation** (l'effet est calculé et journalisé, mais les ordres ne changent pas).

## Plafonds de dépense (Avancé)

Vous pouvez fixer un **plafond par ordre** et un **plafond par jour**. Ils ne portent que sur les **achats** (les ventes ne sont jamais limitées), y compris le rachat au retour en tendance haussière. Le plafond par ordre ne peut pas dépasser celui du serveur ; vide = pas de plafond personnel. Utile pour limiter ce qui peut partir en une journée, même si le marché est très favorable. Un avertissement s'affiche si votre plafond limiterait ou bloquerait un rachat au retour en tendance haussière.

**Au changement de tendance**, les ordres partent tout de suite. Une vente totale qui ne passe pas en entier est retentée avec une tolérance de prix de plus en plus large, puis relancée tant que les ordres ne sont pas coupés. Un rachat limité par le plafond du serveur attend la validation de l'administrateur.

## Carry (achats reportés)

Un achat sous le minimum du provider, ou non dépensé en entier (plafond, arrondi), est reporté au prochain achat. Le bouton **Remise à zéro** abandonne ces montants pour tous vos liens, dès le prochain plan. La remise à zéro d'un seul lien se fait sur sa ligne.

## Actifs et exchanges

Un bloc par exchange, une ligne par lien : mode (**Désactivé / Simulation / Actif**), **part vendable** de la position, **achat minimum**. Mêmes contrôles que dans [Actifs gérés](#actifs-geres) ; enregistrés dès que vous lâchez le curseur ou quittez le champ.

# Onglet Utilisateur

## Mode d'affichage

- **Simple** : décisions, profits, montant de base, mode d'exécution, prix moyen.
- **Avancé** : en plus, bande, puissance, biais, plafonds, part vendable, achat minimum, carry.
- **Expert** : en plus, le journal détaillé de modulation et l'[Espace Expert](#expert) (menu visible sur ordinateur).

## Notifications

Un tableau **événements × canaux** : pour chaque type d'événement, choisissez où être prévenu : **dans l'appli** (cloche), **Telegram**, **e-mail** ou dans le **récap quotidien**.
- les événements **critiques** sont toujours dans l'appli (verrouillé) ;
- le **récap quotidien** regroupe les ordres exécutés (heure réglable, 10 h par défaut, dans votre fuseau) ; sur e-mail et Telegram il ne contient ni montants, seulement les comptes et actifs ;
- les **heures calmes** (désactivées par défaut) diffèrent les envois Telegram et e-mail ;
- l'alerte **cash bas** prévient quand le cash d'un exchange ne couvre plus qu'environ 30, puis 14, puis 7 jours d'achats (paliers fixés par l'administrateur) et indique le cash disponible sur vos autres exchanges ;
- un **achat reporté** (carry) est notifié une fois par lien.

## E-mail, mot de passe, accès agents

- **E-mail** : votre adresse et son état de vérification ; « Renvoyer le lien » si elle n'est pas vérifiée. L'e-mail doit être vérifié pour recevoir des notifications par ce canal.
- **Mot de passe** : changez-le avec l'ancien, ou demandez un lien de réinitialisation par e-mail.
- **Accès agents** : créez et révoquez les accès de vos assistants IA ([Connecter un agent](#agents-mcp)).
- **Compte** : déconnexion, assistant de démarrage, accès aux exchanges.

> Vos clés d'exchange se gèrent dans [Exchanges](#exchanges), pas ici.
