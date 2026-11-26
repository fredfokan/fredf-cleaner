# fredf cleaner

Appli Android (Kotlin / Jetpack Compose, thème cyberpunk néon) pour faire le ménage dans les applis du téléphone.
Avec [Shizuku](https://shizuku.rikka.app/), elle passe par le shell ADB et fait ce qu'une appli normale ne peut pas faire.

## Fonctions
- Liste de toutes les applis : **USER**, **SYSTÈME**, **BLOAT** et **RETIRÉES** (désinstallées pour l'utilisateur, restaurables)
- Onglet **BLOAT** : ~60 applis préinstallées (Samsung, Google, Meta, Microsoft…) avec une explication et un niveau de risque : `SÛR` ou `SI INUTILISÉ` (liste dans [`Bloat.kt`](app/src/main/java/io/github/fredfokan/cleaner/Bloat.kt))
- **Sélection multiple** : appui long sur une appli, puis `TOUT` / `STOP` / `DÉSACTIVER` / `RETIRER` (ou `RESTAURER` dans l'onglet RETIRÉES)
- Taille (apk + données + cache), dernière utilisation, état activée/désactivée
- Tri par taille, inactivité, nom ou date d'installation, et recherche par nom ou paquet
- Espace de stockage total/libre

### Actions par appli
| Action | Sans Shizuku | Avec Shizuku | Commande utilisée |
|---|---|---|---|
| Ouvrir / infos système | ✓ | ✓ | — |
| Désinstaller une appli utilisateur | ✓ (confirmation Android) | ✓ | `pm uninstall` |
| Retirer une appli système (pour l'utilisateur 0) | | ✓ | `pm uninstall --user 0` |
| Restaurer une appli retirée | | ✓ | `cmd package install-existing` |
| Désactiver / réactiver | | ✓ | `pm disable-user` / `pm enable` |
| Forcer l'arrêt | | ✓ | `am force-stop` |
| Vider le cache | | ✓ | `pm clear --cache-only` |
| Effacer les données | | ✓ | `pm clear` |
| Retirer / redonner une permission sensible | | ✓ | `pm revoke` / `pm grant` |
| Sauvegarder l'APK (+ splits) dans `Download/fredf-cleaner/` | | ✓ | `cp` |

Les actions destructives demandent une confirmation. Les paquets vitaux (System UI, téléphone, réglages, Play Services, Shizuku…) sont protégés.
Un mini-terminal affiche chaque commande exécutée et sa sortie.

## Installation
Télécharger `fredf-cleaner.apk` depuis la [dernière release](https://github.com/fredfokan/fredf-cleaner/releases/latest), puis l'ouvrir sur le téléphone (autoriser l'installation depuis cette source).

## Permissions
- **Shizuku** : lance Shizuku puis touche le bandeau « SHIZUKU » dans l'appli pour l'autoriser.
- **Accès à l'utilisation** (dernière utilisation et tailles exactes) : touche le bandeau jaune. Avec Shizuku, l'appli se l'accorde toute seule (`appops set … GET_USAGE_STATS allow`).

## Build
JDK 17, Android SDK (platform 36, build-tools 35), Gradle wrapper :
```
./gradlew assembleDebug     # APK de dev
./gradlew assembleRelease   # APK optimisé (R8), signé si ~/.keys/fredf-cleaner.properties existe
```
Le fichier de clé (hors dépôt) contient `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.
Le build debug inclut un petit kit de diagnostic (`app/src/debug`) : un serveur HTTP local sur `127.0.0.1:8768` pour les logs et captures de l'appli.

Sous Linux arm64 (Termux / PRoot), remplacer aapt2 par une version arm64 et ajouter dans `gradle.properties` :
`android.aapt2FromMavenOverride=/chemin/vers/aapt2`

## Licence
MIT
