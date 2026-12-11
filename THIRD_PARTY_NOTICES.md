# Third-party software

| Component | Version | License | Where |
|---|---|---|---|
| whisper.cpp / ggml | 1.5.4 | MIT, © 2023 Georgi Gerganov | bundled source in `app/src/main/cpp/whisper/` (license text: `LICENSE` there) |
| Whisper model weights (ggml format) | – | MIT, © OpenAI | not bundled; downloaded by the user from Hugging Face `ggerganov/whisper.cpp` |
| AndroidX (core, appcompat, activity, lifecycle) | see `app/build.gradle` | Apache License 2.0 | Maven dependency |
| Material Components for Android | 1.12.0 | Apache License 2.0 | Maven dependency |
| Kotlin standard library, kotlinx.coroutines | 1.9.24 / 1.8.1 | Apache License 2.0 | Maven dependency |

Test-only: JUnit 4 (EPL 1.0), Robolectric (MIT), AndroidX Test (Apache 2.0).
