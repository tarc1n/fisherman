# AGENTS.md

`fisherman` (`com.tarc1n.fisherman`) — Android chess analyzer (Kotlin, Jetpack Compose M3E, Stockfish `arm64-v8a`, BYOK Google AI).

## Commands
- Build Stockfish (`libstockfish_lite.so` SF18 + `libstockfish_full.so` SF19):
  `ANDROID_NDK_HOME=~/Android/Sdk/ndk/28.2.13676358 ./scripts/build_stockfish.sh`
- Test & lint (must pass before commits/releases):
  `./gradlew testDebugUnitTest lintDebug`
- Build APKs: `./gradlew assembleDebug` | `./gradlew assembleRelease`

## Hard Boundaries & Landmines
- **Android W^X / SELinux:** Keep `packaging.jniLibs.useLegacyPackaging = true` in `app/build.gradle.kts`. Never execute downloaded binaries from `filesDir` — executables stay in gitignored `app/src/main/jniLibs/arm64-v8a/`, weights (`.nnue`, future `.tflite`) go in `filesDir`.
- **Mittens:** Do not touch anything about `MITTENS` (prompt, settings, visibility, or UI strings).
- **Gemini 4 (`ai/GeminiClient.kt`):** Default model is `gemini-3.5-flash-lite`. On `isGemini4Model` (`gemini-4*`, `gemini-helium*`, `gemini-hydrogen*`, `gemini-neon*`, `gemini-carbon*`, `gemini-argon*`): omit `temperature`, raise `maxOutputTokens` (`65536` commentary / `1024` key test), set `thinkingConfig.thinkingLevel` (`MINIMAL` only on `gemini-helium` in `testKey()`, else `LOW`; Gemini 4 & 3.x only, never Gemma/2.x), skip `"thought": true` parts, **overwrite** (never `+=`) cumulative SSE `candidatesTokenCount` + `thoughtsTokenCount`, and surface `blockReason`/`finishReason`/thought tokens on blank responses.
- **ML security:** Never download, commit, or load PyTorch pickle checkpoints (`.pt`, `.pth`, `.bin`). Use pickle-free formats only (`.tflite`, `.onnx`, `.safetensors`) with SHA-256 verification.
- **Localization & copy (`ui/i18n/AppStrings.kt`):** Maintain EN/TR parity (`LocalizationTest.kt`). Keep `AppStrings` under the JVM 255-parameter constructor limit by grouping new strings into nested data classes (e.g., `CoachStrings`). Avoid developer jargon, use `"device"` (not `"phone"`), and no emojis in general copy.
- **OkHttp cancellation:** Never call `call.cancel()` on the Main thread (`NetworkOnMainThreadException`). Dispatch to `client.dispatcher.executorService`, check `ensureActive()` inside read loops, and guard progress callbacks with a monotonic token.
- **Compose `AnimatedVisibility`:** Never put collapsing `AnimatedVisibility` directly inside `Column(Arrangement.spacedBy(...))` — wrap in a non-spaced `Column` and put `Spacer` inside `AnimatedVisibility`.
- **R8 / ProGuard (`app/proguard-rules.pro`):** Release minification is on — keep all `@Serializable` classes, `Companion` objects, and `$$serializer` classes preserved.

## Git, Releases & Device Testing
- Never run `git add -A` — stage explicit paths only (`test/` and scratch folders stay untracked).
- Release flow: bump `versionCode`/`versionName` in `app/build.gradle.kts` → `testDebugUnitTest lintDebug` → `git fetch origin` → commit + `git tag -a vX.Y.Z` → push `main` and tag **separately** (CI builds & signs on `tags: ["v*"]`) → set notes with `gh release edit/create`.
- Never commit keystores/secrets (`RELEASE_KEYSTORE_*` env vars only). Never uninstall a release-signed app from test devices (wipes API key & history). When asked to install an APK for manual testing, sideload only — do not launch or tap through the UI unless asked.
