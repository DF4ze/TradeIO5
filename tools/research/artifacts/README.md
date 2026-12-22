# Artefacts des études Trend et Rainbow

Ce dossier conserve les données, réglages figés et résultats produits par les études Trend et Rainbow. Les scripts et tests de recherche restent dans le dossier parent. Les chemins et les formats d'entrée D1 sont détaillés dans le guide des données. [Guide des données D1](../../../docs/etudes/donnees-d1-recherche.md)

## Lire les résultats

| Dossier | Contenu |
|---|---|
| [`exports/`](exports/) | CSV de synthèse en français, graphiques HTML, archives des études, prompts, manifestes et sources des premiers comparatifs |
| [`runs/trend-timing/`](runs/trend-timing/) | Séries externes, comparaisons de timing, variantes adaptatives, SMA, mèches et fragilisation |
| [`runs/rainbow-economic/`](runs/rainbow-economic/) | Rejeux Rainbow, variantes de sortie et rachat, coûts et omissions individuelles |
| [`runs/rainbow-bands/`](runs/rainbow-bands/) | Bandes ATR fixes et adaptatives, témoins, délais et coûts |
| [`runs/rainbow-bull-reentry/`](runs/rainbow-bull-reentry/) | Variantes de rachat après liquidation et leurs coûts |
| [`runs/rainbow-bull-confirmation/`](runs/rainbow-bull-confirmation/) | Confirmation avant le changement de jeu, épisodes et traces de comparaison |
| [`runs/rainbow-bull-risk/`](runs/rainbow-bull-risk/) | Prolongation de l'attente selon le risque, historique SOL/USDC, réglages et résultats |
| [`runs/rainbow-funded-daily/`](runs/rainbow-funded-daily/) | Candidat figé en wallet investi, bougies D1 assemblées et extensions, ventes et coûts par actif |
| [`runs/rainbow-per-asset-calibration/`](runs/rainbow-per-asset-calibration/) | Grille sur six actifs, séries de marché, candidats figés, tests chronologiques et décisions |
| [`runs/rainbow-forced-switch/`](runs/rainbow-forced-switch/) | Grille avec liquidation Bear et rachat Bull forcés, contrôles ON/OFF et bougies TAO spot Binance |

Les CSV de synthèse et les bougies D1 sont directement lisibles. Les CSV à partir de 4 Mio sont stockés en `.csv.zst` dans les dossiers de rejeu. La compression est sans perte. Le [manifeste](manifest.json) donne la taille et l'empreinte SHA-256 du CSV d'origine. Les archives ZIP déjà produites sont conservées avec leurs noms. Les fichiers de compilation Java et les caches Maven restent des sorties de build.

## Restaurer les chemins des scripts

Depuis la racine du dépôt, lister les groupes ou vérifier le contenu complet.

```powershell
python tools/research/artifacts/restore.py list
python tools/research/artifacts/restore.py verify
```

Restaurer un groupe sous `target/` ou indiquer un autre dossier.

```powershell
python tools/research/artifacts/restore.py restore --group rainbow-funded-daily
python tools/research/artifacts/restore.py restore --group rainbow-bull-risk --group trend-timing
python tools/research/artifacts/restore.py restore --group exports
```

L'option `--group` peut être répétée. Sans sélection, la restauration écrit tous les groupes. Les fichiers de rejeu reprennent leurs chemins `target/<groupe>/`. Les fichiers publiés dans `exports/` sont copiés sous `target/research-exports/`. Un contenu local identique est réutilisé. Remplacer un contenu local différent avec `--overwrite`. La décompression utilise la bibliothèque standard de Python 3.14 ou le paquet `zstandard` avec une version antérieure de Python.
