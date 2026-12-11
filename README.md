<p align="center"><img src="docs/images/logo.png" width="112" alt="Transcriber logo"></p>

<h1 align="center">Free Transcriber for Android</h1>

<p align="center"><b>English</b> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.hi.md">हिन्दी</a></p>

<p align="center">Turns audio and video files into text – offline, on your phone, with <a href="https://github.com/ggerganov/whisper.cpp">whisper.cpp</a>.<br>Free, no account, no ads, no upload of your recordings.</p>

<p align="center"><a href="../../releases/latest"><b>⬇ Download the APK</b></a></p>

## Contents

- [Features](#features)
- [Screenshots](#screenshots)
- [Download and installation](#download-and-installation)
- [How to use](#how-to-use)
- [Languages](#languages)
- [Background work and progress](#background-work-and-progress)
- [Export](#export)
- [Debug log](#debug-log)
- [Privacy](#privacy)
- [Building from source](#building-from-source)
- [License and third-party software](#license-and-third-party-software)

## Features

**Transcription**
- Audio and video files: mp3, aac/m4a, wav, ogg, flac, mp4, webm, mkv and more
- Runs completely on the device with OpenAI's Whisper models (Tiny, Base or Small)
- 13 options for the language of the recording, including automatic detection
- Optional timestamps and a rough speaker separation (speaker A/B after a pause)
- Long recordings are processed in 10-minute blocks, so memory use stays low

**Comfort**
- Progress bar with percentage, elapsed time and estimated remaining time
- Keeps working in the background and with the screen off (up to 6 hours per run)
- Cancelling stops within seconds – the partial result so far can still be saved
- The last result survives when Android closes the app
- Interface in 11 languages, right-to-left for Arabic and Urdu
- Buttons to reset all inputs and to exit the app

**Export**
- TXT (UTF-8) and PDF with a real, searchable text layer

## Screenshots

| Transcribing | Result | Settings | First start |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/en/1-transcribing.png" width="200" alt="Transcription in progress"> | <img src="docs/images/en/2-result.png" width="200" alt="Finished transcript"> | <img src="docs/images/en/3-settings.png" width="200" alt="Settings with language list"> | <img src="docs/images/en/4-first-start.png" width="200" alt="Language choice on first start"> |

## Download and installation

1. Download `Transcriber-5.0.apk` from the [latest release](../../releases/latest).
2. Open the file on your phone. If Android asks, allow installing apps from this source.
3. Requirements: Android 8.0 or newer, 64-bit ARM processor (arm64-v8a – practically every phone from the last years).

On the first start the app opens in English and lets you choose the interface language. You can change it later at any time.

## How to use

1. **Choose a model** – Tiny (~75 MB, fastest), Base (~142 MB, default) or Small (~466 MB, most accurate) – and tap “Check / download model”. The model is downloaded once; after that the app works offline.
2. **Choose an audio or video file.**
3. **Choose the language of the recording** or leave “Detect automatically”. Optionally switch on timestamps and speaker separation.
4. Tap **Transcribe**. The text appears below and can be saved as `.txt` or `.pdf`.
5. **Reset inputs** clears the file, the options and the result (the model stays). **Exit app** closes the app – a running transcription can keep running in the background or be cancelled.

Tip: Small gives clearly better results but takes several times longer than Base. For a first try, Base is a good choice.

## Languages

**Language of the recording:** detect automatically, German, French, English, Luxembourgish (experimental, low quality), Mandarin Chinese, Hindi, Spanish, Arabic (Modern Standard), Bengali, Portuguese, Russian and Urdu. Whisper also detects many more languages automatically.

**Interface:** English, German, Mandarin Chinese (simplified), Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian and Urdu – under ⋮ → Settings → “App language”.

## Background work and progress

The transcription runs in a foreground service with a notification that shows the progress, the remaining time and a cancel button. It continues when you switch apps or turn off the screen. Android 15 and newer limit this kind of work to 6 hours per run; when the limit is reached, the app stops cleanly and keeps the partial result. If your phone still stops the app, use “Exclude from battery optimization” in the app.

## Export

- **TXT:** UTF-8 with BOM, readable everywhere.
- **PDF (Latin script):** written with the standard font Helvetica, so the text can be searched, copied and reflowed correctly in every PDF reader.
- **PDF (other scripts such as Chinese, Hindi, Arabic, Russian):** laid out with the phone's system fonts, with correct shaping and right-to-left paragraphs. For further processing, the TXT file is the most reliable form.

## Debug log

For troubleshooting, the app can write a detailed log as `.txt` files:

- active during the first 24 hours after the first start, afterwards only for a chosen period after each app start (1 minute by default, up to “permanently”);
- “Enable logging now” in the ⋮ menu switches it on until you switch it off;
- view, share or save the logs under ⋮ → Debug logs; logs older than 30 days are deleted automatically.

Logs are written in English and contain file names, steps, timings, device model and errors – never the content of your recordings. They stay on the device unless you share them.

## Privacy

- Recordings are processed **only on the device**. Nothing is uploaded.
- Internet is used only once, for downloading the chosen model from Hugging Face ([ggerganov/whisper.cpp](https://huggingface.co/ggerganov/whisper.cpp)).
- No account, no analytics, no ads. App data is excluded from Android backups.

## Building from source

Requirements: JDK 17+, Android SDK Platform 35 with Build-Tools 35.0.0, NDK 26.3.11579264, CMake 3.22.1.

```sh
./gradlew assembleRelease                              # unsigned APK
./gradlew assembleRelease -PsigningDir=/path/to/keys   # signed APK
./gradlew testReleaseUnitTest                          # tests (Robolectric)
```

For a signed build, the folder given with `-PsigningDir` must contain `github-signing.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) and the keystore file named there.

The interface texts are in `tools/strings_data.py`; after a change run `python3 tools/gen_strings.py`. The screenshots in this README are produced with `./gradlew testReleaseUnitTest -PreadmeScreenshots=true`.

**Verifying the APK:** the release notes list the SHA-256 checksum of the APK and the fingerprint of the signing certificate (SHA-256 `96:93:71:19:FC:2E:2C:CF:85:68:DC:B6:89:82:28:0A:84:9C:10:12:A4:E1:BB:84:D1:61:0F:D2:76:A6:02:40`).

## License and third-party software

This app is released under the [MIT License](LICENSE).

It contains [whisper.cpp](https://github.com/ggerganov/whisper.cpp) 1.5.4 (MIT). The Whisper models (MIT, OpenAI) are not part of the app; they are downloaded by the user. Further libraries: AndroidX, Material Components, Kotlin coroutines (Apache 2.0). Details: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
