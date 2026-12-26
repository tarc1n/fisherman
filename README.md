<img src="fisherman.svg" width="96" alt="fisherman logo" />

# fisherman
understand chess moves with natural language
> [!NOTE]
> **AI disclosure**: this project was made with Google Antigravity. the code is AI-generated and not thoroughly human-reviewed. things may or may not break in unpredictable ways.
## download
simply go to [Releases](https://github.com/tarc1n/fisherman/releases) page and grab the latest .apk file.
## features
- **on-device engine analysis**: runs Stockfish on your device to analyze your game at chosen engine accuracy/depth.
- **AI commentary**: provide a Gemini API key to get AI commentary on your game. choose between 3 different commentary personas.
- **awesome M3E UI**: sleek interface using Material 3 Expressive, with satisfying board animations.
### see it in action:
![demonstration](./analysis.webp)

## build & test
### requirements
- **JDK 17**
- **Android SDK 36** (`minSdk 26`, `targetSdk 36`, `arm64-v8a`)
- **Android NDK r27c+** (recommended **r28c**) to build Stockfish
1. **build the native Stockfish binary**:
   ```bash
   ANDROID_NDK_HOME=~/Android/Sdk/ndk/28.2.13676358 ./scripts/build_stockfish.sh
   ```
   this installs `app/src/main/jniLibs/arm64-v8a/libstockfish.so`.
2. **run unit tests**:
   ```bash
   ./gradlew testDebugUnitTest
   ```
3. **build the debug APK**:
   ```bash
   ./gradlew assembleDebug
   ```
4. **build the minified release APK**:
   ```bash
   ./gradlew assembleRelease
   ```
## project structure
```text
app/src/main/java/com/tarc1n/fisherman/
├── MainActivity.kt      # entry point, theme/navigation host, incoming PGN intents
├── chess/               # board rules, SAN/UCI conversion, PGN parser, capture/piece tracking
├── engine/              # stockfish UCI runner, multi-worker analyzer, classifier, playback timing
├── ai/                  # Gemini SSE client, prompt/dump parser, retry & error policies
├── data/                # models, local JSON game repository, keystore & usage stores
└── ui/
    ├── Formatters.kt    # shared compact number formatting helpers
    ├── components/      # board panel, eval bar/graph, analysis panel, icons, haptics
    ├── i18n/            # English & Turkish string tables
    ├── screens/         # onboarding, home/history, game review, import sheet, settings
    └── theme/           # Material 3 Expressive color schemes, board palettes, typography
```
## credits & license
- bundled Stockfish built from upstream [Stockfish](https://github.com/official-stockfish/Stockfish) (**GPLv3**).
- assets used for logo: https://www.svgrepo.com/svg/455822/fish-hook and https://thenounproject.com/icon/chess-6249727/
