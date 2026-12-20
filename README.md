# T'as pensé à ?

Application Android de **rappels récurrents avec confirmation** et de **suivi de stock**.

Elle demande si c'est fait (« fait / reporter / sauter »), surveille ce qui s'épuise et garde un historique en calendrier. Elle sert à tout ce qui se prend, se change ou se renouvelle régulièrement : médicaments, lentilles de contact, croquettes, filtres, vitamines, vermifuge des animaux…

- **Hors ligne et sans compte** : aucune donnée ne quitte le téléphone (pas d'accès à internet, pas d'analytique).
- **Gratuite, sans publicité, libre** : licence GNU GPL version 3 ou ultérieure (voir `LICENSE`). Les icônes viennent en grande partie de Material Design Icons (Pictogrammers, Apache 2.0, voir `android/app/src/main/assets/licenses`).
- **Ajout par une photo** : de l'objet, de sa boîte ou de son code-barres, pour proposer le nom, l'icône et la quantité par lot, avec un cadre sur ce qui est détecté. La lecture se fait sur le téléphone (Tesseract, ZXing, TinyCLIP avec ONNX Runtime), sans réseau, et la photo n'est pas conservée.
- **Base des médicaments embarquée** : le produit est retrouvé d'après le code, le texte lu ou le nom saisi.
- **Listes de rappels** : pour un objet reconnu ou nommé (cafetière, voiture, aquarium…), des rappels d'entretien et des stocks à cocher.
- Interface en français.

## État

Application reconstruite, pas encore publiée. Quatre onglets :

- **Aujourd'hui** : les rappels du jour, à confirmer (fait, reporter de 30 minutes, ignorer, annuler), avec une carte pour ce qui s'épuise et l'ajout ponctuel d'une prise ou d'une action non prévue.
- **Historique** : calendrier mensuel où chaque jour est un anneau coloré selon l'état de ses rappels, et la correction d'un jour passé.
- **Rappels** : ce qu'on suit (nom, unité, stock, seuils d'alerte) et ses rythmes (quatre types de récurrence, plusieurs horaires avec quantités, période, pause). Un assistant pas à pas guide la création ; une photo ou la base des médicaments peuvent le préremplir, et des listes de rappels en créer plusieurs d'un coup.
- **Plus** : sauvegarde et restauration chiffrées (fichier choisi par l'utilisateur), apparence (système, clair, sombre), autorisations, choix des moteurs (« Avancé »), à propos et textes des licences.

Les rappels sont déclenchés par une alarme exacte unique, réarmée après un redémarrage, un changement d'heure ou de fuseau. La notification persistante revient tant qu'on n'a pas répondu (réglable). Ce moteur est validé sur deux téléphones réels (Android 9 et Android 17) ; la gestion agressive de la batterie de certains constructeurs reste à vérifier.

À faire : réécriture des textes (présentation, à propos, avertissement), signature et optimisation de la version publiée, fiche Google Play.

## Prérequis

- **JDK 21** (le code est compilé pour Java 17).
- **SDK Android**, avec la plateforme `android-36` et les build-tools correspondants. Le chemin du SDK se déclare dans `android/local.properties` (fichier ignoré par git, à créer sur chaque machine) :
  ```
  sdk.dir=/chemin/vers/Android/Sdk
  ```
- `adb` (platform-tools) pour installer sur un appareil.

Rien d'autre à installer : Gradle (8.13) est téléchargé par le wrapper `gradlew`, ainsi que le plugin Android (8.13.2) et Kotlin (2.2.10). Android Studio n'est pas nécessaire.

## Installer les dépendances sans Android Studio

**En une commande** : `scripts/install-deps.sh` fait tout ce qui suit (JDK, outils en ligne de commande, licences, composants du SDK, `android/local.properties`). Il peut être relancé sans risque : ce qui est déjà installé n'est pas touché. `ANDROID_HOME` change le dossier du SDK (défaut : `~/Android/Sdk`), `SKIP_JDK=1` saute le JDK. Le détail manuel :

**JDK 21** : par le gestionnaire de paquets (sous Debian ou Ubuntu : `sudo apt install openjdk-21-jdk`).

**SDK Android** : il s'installe avec les outils en ligne de commande (`cmdline-tools`), qui fournissent `sdkmanager`.

1. Télécharger « Command line tools only » (`commandlinetools-linux-<n>_latest.zip`) sur <https://developer.android.com/studio#command-line-tools-only>.
2. L'extraire pour obtenir `~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager` (le dossier `latest/` est obligatoire) :
   ```
   mkdir -p ~/Android/Sdk/cmdline-tools
   unzip commandlinetools-linux-*_latest.zip -d ~/Android/Sdk/cmdline-tools
   mv ~/Android/Sdk/cmdline-tools/cmdline-tools ~/Android/Sdk/cmdline-tools/latest
   ```
3. Installer les composants et accepter les licences :
   ```
   export PATH=$PATH:~/Android/Sdk/cmdline-tools/latest/bin
   sdkmanager --licenses
   sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0"
   ```
4. Déclarer le chemin dans `android/local.properties` (voir ci-dessus).

Autres commandes utiles : `sdkmanager --list` (installé et disponible), `sdkmanager --update` (mise à jour). Si une plateforme ou des build-tools manquent, Gradle les télécharge de lui-même une fois les licences acceptées.

**Le reste** (Gradle, plugin Android, Kotlin, Compose et leurs bibliothèques) est téléchargé automatiquement au premier build et mis en cache dans `~/.gradle`. La seule bibliothèque absente de Maven Central et de Google (Tesseract4Android, pour la lecture de texte) vient de JitPack, dépôt déclaré dans `android/settings.gradle.kts` et limité à ce seul groupe ; sa donnée de langue française est dans `android/app/src/ocr/assets/tessdata`.

## Construire

### Moteurs optionnels

L'aide à l'ajout d'un rappel repose sur cinq moteurs, tous inclus et actifs par défaut. Chacun peut être désactivé dans l'application (« Plus » puis « Avancé »), ou exclu de la compilation avec ses bibliothèques et ses données :

| Option Gradle | Moteur exclu |
|---|---|
| `-Prappels.barcode=false` | codes-barres et QR codes (ZXing) |
| `-Prappels.bdpm=false` | base des médicaments |
| `-Prappels.lists=false` | listes de rappels proposées d'après l'objet |
| `-Prappels.vision=false` | reconnaissance d'image (TinyCLIP, ONNX Runtime) |
| `-Prappels.ocr=false` | lecture du texte (Tesseract) |

Les mêmes lignes (`rappels.vision=false`) peuvent être placées dans `gradle.properties`.

Tout ce que la compilation génère ou télécharge pour l'application (modèle, base des médicaments) est dans `android/app/build` : `./gradlew clean` le supprime, et la compilation suivante le refait. Seuls les caches partagés des outils (Gradle, `uv`) restent.

### Base des médicaments

Le code lu sur une boîte de médicament, le texte qui y est lu ou le nom saisi sont recherchés dans la [Base de données publique des médicaments](https://base-donnees-publique.medicaments.gouv.fr) (ANSM, HAS, Assurance Maladie, Licence Ouverte Etalab), embarquée dans l'application. Elle n'est pas versionnée : la compilation la télécharge (avec `python3` et un accès à internet) dans `android/app/build/generated` lorsqu'elle manque, qu'elle date de plus d'une semaine, ou avec `-Prappels.bdpm.update=true`. Si une actualisation automatique échoue, la base existante est conservée, avec un avertissement. Avec `-Prappels.bdpm=false`, rien n'est téléchargé.

À la main, depuis la racine du dépôt :

```sh
python3 -I scripts/build_bdpm.py          # télécharge la version publiée
python3 -m unittest discover -s scripts   # tests de la lecture des libellés
```

### Modèle d'image

Le modèle (45 Mo) n'est pas versionné : la compilation le génère dans `android/app/build/generated`, avec [uv](https://docs.astral.sh/uv/), qui doit être installé. Elle le refait quand l'une de ses entrées change (`scripts/vision_model.json`, qui fixe la version du modèle, `vision_prompts.json`, le script et son `.lock`) : un même commit donne le même modèle. La génération télécharge le modèle (environ 340 Mo), conservé dans `android/app/build`, et les outils Python, gardés dans le cache de `uv`. Avec `-Prappels.vision=false`, rien de cela n'est nécessaire.

Pour passer à la version actuellement publiée du modèle, depuis la racine du dépôt, puis commiter `scripts/vision_model.json` :

```sh
uv run scripts/build_vision_model.py --update
```

Les commandes Gradle se lancent depuis le dossier `android/` :

| Commande | Effet |
|---|---|
| `./gradlew assembleDebug` | construit l'APK de debug : `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew installDebug` | construit et installe sur l'appareil connecté |
| `./gradlew testDebugUnitTest` | lance les tests unitaires (JVM, sans téléphone) |
| `./gradlew clean` | supprime les dossiers `build/` |
| `./gradlew tasks` | liste les tâches disponibles |
| `./gradlew --stop` | arrête le démon Gradle |

Le premier build télécharge les dépendances et prend plus de temps ; les suivants sont incrémentaux.

### Choisir l'appareil

Avec plusieurs appareils connectés, `installDebug` installe sur **tous**. Pour en viser un seul, donner son numéro de série (voir `adb devices`) :

```
ANDROID_SERIAL=<série> ./gradlew installDebug
```

`installDebug` n'ouvre pas l'application. Pour la lancer :

```
adb -s <série> shell monkey -p net.grandou.rappels -c android.intent.category.LAUNCHER 1
```

### Version de release

`./gradlew bundleRelease` produit le paquet pour Google Play, `./gradlew assembleRelease` un APK. Ils sont signés si `android/keystore.properties` existe (clés `storeFile`, `storePassword`, `keyAlias`, `keyPassword`), sinon laissés non signés. La clé de signature appartient à l'utilisateur et ne doit jamais être commitée (`keystore.properties`, `*.jks` et `*.keystore` sont ignorés par git). La réduction du code (R8) n'est pas configurée.

## Versions figées

Les plateformes Android 34 et 36 sont celles installées ; AGP 8.13.2 recommande `compileSdk` 36. Le BOM Compose est donc épinglé à `2025.12.00` : les versions plus récentes exigent la plateforme 37 et un AGP plus récent. Ne pas le monter sans installer cette plateforme.

## Identité

- Nom affiché : **T'as pensé à ?** (`@string/app_name`)
- Identifiant du paquet : **`net.grandou.rappels`**
- Code source : <https://github.com/ggrandou/rappels>
- Contact : <gilles.apps@grandou.net>
- Politique de confidentialité : `docs/confidentialite.md`

## Licence

© 2026 Gilles Grandou

Ce programme est un logiciel libre : vous pouvez le redistribuer et le modifier selon les termes de la licence publique générale GNU publiée par la Free Software Foundation, version 3 ou (à votre choix) toute version ultérieure. Il est distribué dans l'espoir qu'il soit utile, mais **sans aucune garantie**. Texte complet : `LICENSE`.
