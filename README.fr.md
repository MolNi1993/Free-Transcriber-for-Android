<p align="center"><img src="docs/images/logo.png" width="112" alt="Logo de Transcriber"></p>

<h1 align="center">Free Transcriber for Android</h1>

<p align="center"><a href="README.md">English</a> · <a href="README.de.md">Deutsch</a> · <b>Français</b> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.hi.md">हिन्दी</a></p>

<p align="center">Transforme des fichiers audio et vidéo en texte – hors ligne, sur votre téléphone, avec <a href="https://github.com/ggerganov/whisper.cpp">whisper.cpp</a>.<br>Gratuit, sans compte, sans publicité, sans envoi de vos enregistrements.</p>

<p align="center"><a href="../../releases/latest"><b>⬇ Télécharger l'APK</b></a></p>

## Sommaire

- [Fonctionnalités](#features)
- [Captures d'écran](#screenshots)
- [Téléchargement et installation](#download)
- [Utilisation](#usage)
- [Langues](#languages)
- [Arrière-plan et progression](#background)
- [Export](#export)
- [Journal de débogage](#debug-log)
- [Confidentialité](#privacy)
- [Compiler depuis le code source](#building)
- [Licence et logiciels tiers](#license)

<a name="features"></a>
## Fonctionnalités

**Transcription**
- Fichiers audio et vidéo : mp3, aac/m4a, wav, ogg, flac, mp4, webm, mkv et d'autres
- Fonctionne entièrement sur l'appareil avec les modèles Whisper d'OpenAI (Tiny, Base ou Small)
- 13 choix pour la langue de l'enregistrement, y compris la détection automatique
- Horodatages en option et séparation approximative des locuteurs (locuteur A/B après une pause)
- Les longs enregistrements sont traités par blocs de 10 minutes, la mémoire utilisée reste faible

**Confort**
- Barre de progression avec pourcentage, temps écoulé et temps restant estimé
- Continue en arrière-plan et écran éteint (jusqu'à 6 heures par opération)
- L'annulation s'arrête en quelques secondes – le résultat partiel peut quand même être enregistré
- Le dernier résultat est conservé même si Android ferme l'application
- Interface en 11 langues, de droite à gauche pour l'arabe et l'ourdou
- Boutons pour réinitialiser toutes les saisies et pour quitter l'application

**Export**
- TXT (UTF-8) et PDF avec une vraie couche de texte consultable

<a name="screenshots"></a>
## Captures d'écran

| Transcription | Résultat | Paramètres | Premier démarrage |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/fr/1-transcribing.png" width="200" alt="Transcription en cours"> | <img src="docs/images/fr/2-result.png" width="200" alt="Transcription terminée"> | <img src="docs/images/fr/3-settings.png" width="200" alt="Paramètres avec la liste des langues"> | <img src="docs/images/fr/4-first-start.png" width="200" alt="Choix de la langue au premier démarrage"> |

<a name="download"></a>
## Téléchargement et installation

1. Téléchargez `Transcriber-5.0.apk` depuis la [dernière version](../../releases/latest).
2. Ouvrez le fichier sur votre téléphone. Si Android le demande, autorisez l'installation depuis cette source.
3. Configuration requise : Android 8.0 ou plus récent, processeur ARM 64 bits (arm64-v8a – pratiquement tous les téléphones de ces dernières années).

Au premier démarrage, l'application s'ouvre en anglais et vous permet de choisir la langue de l'interface. Vous pouvez la changer à tout moment.

<a name="usage"></a>
## Utilisation

1. **Choisissez un modèle** – Tiny (~75 Mo, le plus rapide), Base (~142 Mo, par défaut) ou Small (~466 Mo, le plus précis) – et appuyez sur « Vérifier / télécharger le modèle ». Le modèle est téléchargé une seule fois ; ensuite l'application fonctionne hors ligne.
2. **Choisissez un fichier audio ou vidéo.**
3. **Choisissez la langue de l'enregistrement** ou laissez « Détection automatique ». Activez si besoin les horodatages et la séparation des locuteurs.
4. Appuyez sur **Transcrire**. Le texte apparaît en dessous et peut être enregistré en `.txt` ou en `.pdf`.
5. **Réinitialiser les saisies** efface le fichier, les options et le résultat (le modèle est conservé). **Quitter l'application** ferme l'application – une transcription en cours peut continuer en arrière-plan ou être annulée.

Astuce : Small donne des résultats nettement meilleurs mais prend plusieurs fois plus de temps que Base. Pour un premier essai, Base est un bon choix.

<a name="languages"></a>
## Langues

**Langue de l'enregistrement :** détection automatique, allemand, français, anglais, luxembourgeois (expérimental, qualité faible), mandarin (chinois), hindi, espagnol, arabe (standard moderne), bengali, portugais, russe et ourdou. Whisper reconnaît aussi automatiquement de nombreuses autres langues.

**Interface :** anglais, allemand, mandarin (chinois simplifié), hindi, espagnol, français, arabe, bengali, portugais, russe et ourdou – dans ⋮ → Paramètres → « Langue de l'interface ».

<a name="background"></a>
## Arrière-plan et progression

La transcription s'exécute dans un service de premier plan avec une notification qui affiche la progression, le temps restant et un bouton d'annulation. Elle continue si vous changez d'application ou éteignez l'écran. Android 15 et versions ultérieures limitent ce type de travail à 6 heures par opération ; lorsque la limite est atteinte, l'application s'arrête proprement et conserve le résultat partiel. Si votre téléphone arrête quand même l'application, utilisez « Exclure de l'optimisation de la batterie » dans l'application.

<a name="export"></a>
## Export

- **TXT :** UTF-8 avec BOM, lisible partout.
- **PDF (écriture latine) :** écrit avec la police standard Helvetica, de sorte que le texte peut être recherché, copié et remis en forme correctement dans tout lecteur PDF.
- **PDF (autres écritures comme le chinois, le hindi, l'arabe, le russe) :** mis en page avec les polices système du téléphone, avec une mise en forme correcte des caractères et des paragraphes de droite à gauche. Pour un traitement ultérieur, le fichier TXT est la forme la plus fiable.

<a name="debug-log"></a>
## Journal de débogage

Pour le dépannage, l'application peut écrire un journal détaillé sous forme de fichiers `.txt` :

- actif pendant les 24 premières heures après le premier démarrage, ensuite uniquement pendant une durée choisie après chaque démarrage (1 minute par défaut, jusqu'à « en permanence ») ;
- « Activer la journalisation maintenant » dans le menu ⋮ l'active jusqu'à ce que vous le désactiviez ;
- consultez, partagez ou enregistrez les journaux dans ⋮ → Journaux de débogage ; les journaux de plus de 30 jours sont supprimés automatiquement.

Les journaux sont rédigés en anglais et contiennent les noms de fichiers, les étapes, les durées, le modèle de l'appareil et les erreurs – jamais le contenu de vos enregistrements. Ils restent sur l'appareil tant que vous ne les partagez pas.

<a name="privacy"></a>
## Confidentialité

- Les enregistrements sont traités **uniquement sur l'appareil**. Rien n'est envoyé.
- Internet n'est utilisé qu'une fois, pour télécharger le modèle choisi depuis Hugging Face ([ggerganov/whisper.cpp](https://huggingface.co/ggerganov/whisper.cpp)).
- Pas de compte, pas d'analyse, pas de publicité. Les données de l'application sont exclues des sauvegardes Android.

<a name="building"></a>
## Compiler depuis le code source

Prérequis : JDK 17+, Android SDK Platform 35 avec Build-Tools 35.0.0, NDK 26.3.11579264, CMake 3.22.1.

```sh
./gradlew assembleRelease                                 # APK non signé
./gradlew assembleRelease -PsigningDir=/chemin/vers/cles  # APK signé
./gradlew testReleaseUnitTest                             # tests (Robolectric)
```

Pour une compilation signée, le dossier indiqué avec `-PsigningDir` doit contenir `github-signing.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) ainsi que le fichier de clés qui y est nommé.

Les textes de l'interface se trouvent dans `tools/strings_data.py` ; après une modification, exécutez `python3 tools/gen_strings.py`. Les captures d'écran de ce README sont créées avec `./gradlew testReleaseUnitTest -PreadmeScreenshots=true`.

**Vérifier l'APK :** les notes de version indiquent la somme de contrôle SHA-256 de l'APK et l'empreinte du certificat de signature (SHA-256 `96:93:71:19:FC:2E:2C:CF:85:68:DC:B6:89:82:28:0A:84:9C:10:12:A4:E1:BB:84:D1:61:0F:D2:76:A6:02:40`).

<a name="license"></a>
## Licence et logiciels tiers

Cette application est publiée sous [licence MIT](LICENSE).

Elle contient [whisper.cpp](https://github.com/ggerganov/whisper.cpp) 1.5.4 (MIT). Les modèles Whisper (MIT, OpenAI) ne font pas partie de l'application ; ils sont téléchargés par l'utilisateur. Autres bibliothèques : AndroidX, Material Components, coroutines Kotlin (Apache 2.0). Détails : [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
