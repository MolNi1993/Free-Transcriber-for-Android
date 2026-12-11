<p align="center"><img src="docs/images/logo.png" width="112" alt="Transcriber-Logo"></p>

<h1 align="center">Free Transcriber for Android</h1>

<p align="center"><a href="README.md">English</a> · <b>Deutsch</b> · <a href="README.fr.md">Français</a> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.hi.md">हिन्दी</a></p>

<p align="center">Wandelt Audio- und Videodateien in Text um – offline, auf dem Handy, mit <a href="https://github.com/ggerganov/whisper.cpp">whisper.cpp</a>.<br>Kostenlos, ohne Konto, ohne Werbung, ohne Upload deiner Aufnahmen.</p>

<p align="center"><a href="../../releases/latest"><b>⬇ APK herunterladen</b></a></p>

## Inhalt

- [Funktionen](#features)
- [Bildschirmfotos](#screenshots)
- [Download und Installation](#download)
- [Bedienung](#usage)
- [Sprachen](#languages)
- [Hintergrundbetrieb und Fortschritt](#background)
- [Export](#export)
- [Debug-Protokoll](#debug-log)
- [Datenschutz](#privacy)
- [Aus dem Quellcode bauen](#building)
- [Lizenz und Fremdsoftware](#license)

<a name="features"></a>
## Funktionen

**Transkription**
- Audio- und Videodateien: mp3, aac/m4a, wav, ogg, flac, mp4, webm, mkv und weitere
- Läuft vollständig auf dem Gerät mit den Whisper-Modellen von OpenAI (Tiny, Base oder Small)
- 13 Möglichkeiten für die Sprache der Aufnahme, einschließlich automatischer Erkennung
- Wahlweise Zeitstempel und eine grobe Sprechertrennung (Sprecher A/B nach einer Pause)
- Lange Aufnahmen werden in 10-Minuten-Blöcken verarbeitet, der Speicherbedarf bleibt gering

**Komfort**
- Fortschrittsbalken mit Prozent, vergangener Zeit und geschätzter Restzeit
- Arbeitet im Hintergrund und bei ausgeschaltetem Bildschirm weiter (bis zu 6 Stunden pro Vorgang)
- Abbrechen stoppt innerhalb von Sekunden – das bisherige Teilergebnis lässt sich trotzdem speichern
- Das letzte Ergebnis bleibt erhalten, auch wenn Android die App beendet
- Oberfläche in 11 Sprachen, von rechts nach links für Arabisch und Urdu
- Buttons zum Zurücksetzen aller Eingaben und zum Beenden der App

**Export**
- TXT (UTF-8) und PDF mit echter, durchsuchbarer Textebene

<a name="screenshots"></a>
## Bildschirmfotos

| Transkription | Ergebnis | Einstellungen | Erster Start |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/de/1-transcribing.png" width="200" alt="Laufende Transkription"> | <img src="docs/images/de/2-result.png" width="200" alt="Fertiges Transkript"> | <img src="docs/images/de/3-settings.png" width="200" alt="Einstellungen mit Sprachliste"> | <img src="docs/images/de/4-first-start.png" width="200" alt="Sprachwahl beim ersten Start"> |

<a name="download"></a>
## Download und Installation

1. `Transcriber-5.0.apk` aus dem [neuesten Release](../../releases/latest) herunterladen.
2. Die Datei auf dem Handy öffnen. Falls Android nachfragt, die Installation aus dieser Quelle erlauben.
3. Voraussetzungen: Android 8.0 oder neuer, 64-Bit-ARM-Prozessor (arm64-v8a – praktisch jedes Handy der letzten Jahre).

Beim ersten Start öffnet sich die App auf Englisch und lässt dich die Sprache der Oberfläche wählen. Sie lässt sich später jederzeit ändern.

<a name="usage"></a>
## Bedienung

1. **Modell wählen** – Tiny (~75 MB, am schnellsten), Base (~142 MB, Standard) oder Small (~466 MB, am genauesten) – und „Modell prüfen / herunterladen“ tippen. Das Modell wird einmalig geladen; danach arbeitet die App offline.
2. **Audio- oder Videodatei wählen.**
3. **Sprache der Aufnahme wählen** oder „Automatisch erkennen“ lassen. Wahlweise Zeitstempel und Sprechertrennung einschalten.
4. **Transkribieren** tippen. Der Text erscheint unten und lässt sich als `.txt` oder `.pdf` speichern.
5. **Eingaben zurücksetzen** leert Datei, Optionen und Ergebnis (das Modell bleibt). **App beenden** schließt die App – eine laufende Transkription kann im Hintergrund weiterlaufen oder abgebrochen werden.

Tipp: Small liefert deutlich bessere Ergebnisse, braucht aber ein Mehrfaches der Zeit von Base. Für den ersten Versuch ist Base eine gute Wahl.

<a name="languages"></a>
## Sprachen

**Sprache der Aufnahme:** automatisch erkennen, Deutsch, Französisch, Englisch, Luxemburgisch (experimentell, schwache Qualität), Mandarin (Chinesisch), Hindi, Spanisch, Arabisch (Hocharabisch), Bengali, Portugiesisch, Russisch und Urdu. Whisper erkennt automatisch auch viele weitere Sprachen.

**Oberfläche:** Englisch, Deutsch, Mandarin (vereinfachtes Chinesisch), Hindi, Spanisch, Französisch, Arabisch, Bengali, Portugiesisch, Russisch und Urdu – unter ⋮ → Einstellungen → „Sprache der Oberfläche“.

<a name="background"></a>
## Hintergrundbetrieb und Fortschritt

Die Transkription läuft in einem Vordergrunddienst mit einer Benachrichtigung, die Fortschritt, Restzeit und einen Abbrechen-Button zeigt. Sie läuft weiter, wenn du die App wechselst oder den Bildschirm ausschaltest. Android 15 und neuer begrenzen diese Art von Arbeit auf 6 Stunden pro Vorgang; wird die Grenze erreicht, hört die App sauber auf und behält das Teilergebnis. Stoppt dein Handy die App trotzdem, hilft „Akku-Optimierung ausnehmen“ in der App.

<a name="export"></a>
## Export

- **TXT:** UTF-8 mit BOM, überall lesbar.
- **PDF (lateinische Schrift):** mit der Standardschrift Helvetica geschrieben, sodass der Text in jedem PDF-Leser korrekt durchsucht, kopiert und umgebrochen werden kann.
- **PDF (andere Schriften wie Chinesisch, Hindi, Arabisch, Russisch):** mit den Systemschriften des Handys gesetzt, mit korrekter Zeichenformung und Absätzen von rechts nach links. Für die Weiterverarbeitung ist die TXT-Datei die zuverlässigste Form.

<a name="debug-log"></a>
## Debug-Protokoll

Zur Fehlersuche kann die App ein ausführliches Protokoll als `.txt`-Dateien schreiben:

- aktiv in den ersten 24 Stunden nach dem ersten Start, danach nur für einen gewählten Zeitraum nach jedem App-Start (Standard 1 Minute, bis „dauerhaft“);
- „Protokoll sofort aktivieren“ im ⋮-Menü schaltet es ein, bis du es wieder ausschaltest;
- ansehen, teilen oder speichern unter ⋮ → Debug-Protokolle; Protokolle älter als 30 Tage werden automatisch gelöscht.

Die Protokolle sind auf Englisch und enthalten Dateinamen, Schritte, Zeiten, Gerätemodell und Fehler – niemals den Inhalt deiner Aufnahmen. Sie bleiben auf dem Gerät, solange du sie nicht teilst.

<a name="privacy"></a>
## Datenschutz

- Aufnahmen werden **nur auf dem Gerät** verarbeitet. Nichts wird hochgeladen.
- Das Internet wird nur einmal genutzt, zum Herunterladen des gewählten Modells von Hugging Face ([ggerganov/whisper.cpp](https://huggingface.co/ggerganov/whisper.cpp)).
- Kein Konto, keine Analyse, keine Werbung. App-Daten sind von Android-Backups ausgenommen.

<a name="building"></a>
## Aus dem Quellcode bauen

Voraussetzungen: JDK 17+, Android SDK Platform 35 mit Build-Tools 35.0.0, NDK 26.3.11579264, CMake 3.22.1.

```sh
./gradlew assembleRelease                              # unsignierte APK
./gradlew assembleRelease -PsigningDir=/pfad/zu/keys   # signierte APK
./gradlew testReleaseUnitTest                          # Tests (Robolectric)
```

Für einen signierten Build muss der mit `-PsigningDir` angegebene Ordner `github-signing.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) und die dort genannte Schlüsseldatei enthalten.

Die Texte der Oberfläche stehen in `tools/strings_data.py`; nach einer Änderung `python3 tools/gen_strings.py` ausführen. Die Bildschirmfotos dieser README entstehen mit `./gradlew testReleaseUnitTest -PreadmeScreenshots=true`.

**APK prüfen:** Die Release-Notizen nennen die SHA-256-Prüfsumme der APK und den Fingerabdruck des Signaturzertifikats (SHA-256 `96:93:71:19:FC:2E:2C:CF:85:68:DC:B6:89:82:28:0A:84:9C:10:12:A4:E1:BB:84:D1:61:0F:D2:76:A6:02:40`).

<a name="license"></a>
## Lizenz und Fremdsoftware

Die App steht unter der [MIT-Lizenz](LICENSE).

Sie enthält [whisper.cpp](https://github.com/ggerganov/whisper.cpp) 1.5.4 (MIT). Die Whisper-Modelle (MIT, OpenAI) sind nicht Teil der App, sie werden vom Nutzer heruntergeladen. Weitere Bibliotheken: AndroidX, Material Components, Kotlin Coroutines (Apache 2.0). Einzelheiten: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
