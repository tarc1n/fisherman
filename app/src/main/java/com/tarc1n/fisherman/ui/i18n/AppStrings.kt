package com.tarc1n.fisherman.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.AppThemeMode
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.data.CoachingTone
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.data.MoveClassification
import com.tarc1n.fisherman.data.PlaybackSpeed

data class CoachStrings(
    val boardEditorTitle: String,
    val boardEditorEntryLabel: String,
    val manualCoachTitle: String,
    val openCoachModeBtn: String,
    val sideToMoveLabel: String,
    val whiteLabel: String,
    val blackLabel: String,
    val castlingRightsLabel: String,
    val startPositionLabel: String,
    val clearBoardLabel: String,
    val pasteFenLabel: String,
    val copyFenLabel: String,
    val fenCopiedLabel: String,
    val invalidFenError: String,
    val eraserLabel: String,
    val lowConfidenceBanner: String,
    val fenErrMissingWhiteKing: String,
    val fenErrMissingBlackKing: String,
    val fenErrMultipleWhiteKings: String,
    val fenErrMultipleBlackKings: String,
    val fenErrPawnBackRank: String,
    val fenErrTooManyPawns: String,
    val fenErrTooManyPieces: String,
    val fenErrOpponentInCheck: String,
    val fenErrInvalidFormat: String,
    val candidateLinesTitle: String,
    val analyzingPosition: String,
    val noCandidateLines: String,
    val checkmateLabel: String,
    val stalemateLabel: String,
    val undoMoveLabel: String,
    val redoMoveLabel: String,
    val resetPositionLabel: String,
    val backToMainLineLabel: String,
    val editPositionLabel: String,
    val toggleBestArrowLabel: String,
    val explainPositionBtn: String,
    val explainingPositionLabel: String,
    val explainPositionPlaceholder: String,
    val explainPositionStaleNote: String,
    val choosePromotionTitle: String,
    val queenLabel: String,
    val rookLabel: String,
    val bishopLabel: String,
    val knightLabel: String,
    val manualAnalysisBtn: String,
    val boardEditorChip: String,
    val invalidPgnOrFenHint: String,
    val rotateBoardLabel: String
)

data class VisionStrings(
    val analyzeSheetTitle: String,
    val scanOptionTitle: String,
    val scanOptionDesc: String,
    val importOptionTitle: String,
    val importOptionDesc: String,
    val scanTitle: String,
    val cameraPermissionTitle: String,
    val cameraPermissionDesc: String,
    val allowCameraBtn: String,
    val pickFromGalleryBtn: String,
    val captureBtn: String,
    val useNowBtn: String,
    val scanHintUnified: String,
    val moveAroundBoardHint: String,
    val tiltSlightlyHint: String,
    val diagramDetectedHint: String,
    val scanningImageLabel: String,
    val nothingDetectedError: String,
    val confirmBoardTitle: String,
    val confirmBoardSubtitle: String,
    val turnOnFlashDesc: String,
    val turnOffFlashDesc: String
)

data class AppStrings(
    val language: AppLanguage,
    // Common
    val back: String,
    val skip: String,
    val continueLabel: String,
    val getStarted: String,
    val cancel: String,
    val settings: String,
    val deleteGame: String,
    val apiKey: String,
    val saveKey: String,
    val testKey: String,
    val paste: String,
    val pgnFile: String,
    // Onboarding
    val welcomeTitle: String,
    val welcomeSubtitle: String,
    val englishSubtitle: String,
    val turkishSubtitle: String,
    val chooseCoachTitle: String,
    val chooseCoachSubtitle: String,
    val engineDepthSubtitle: String,
    val testingDeviceSpeed: String,
    val reTest: String,
    val runSpeedTest: String,
    val apiKeyTitle: String,
    val apiKeySubtitle: String,
    val verifyAndLoadModels: String,
    val modelLabel: String,
    val depthSliderFaster: String,
    val depthSliderStronger: String,
    val depthExplanation: String,
    val engineAccuracyHeader: String,
    val evaluationModeHeader: String,
    val modeStatic: String,
    val modeDynamic: String,
    val modeStaticExplanation: String,
    val modeDynamicExplanation: String,
    val evalDepthHeader: String,
    val minEvalDepthHeader: String,
    val depthSlowWarning: String,
    val presetRecommended: String,
    val presetCustom: String,
    val recommendedEngineNote: String,
    val notTestedYet: String,
    val testDevice: String,
    // Home
    val analyzeShort: String,
    val historyLabel: String,
    val emptyHeroTitle: String,
    val emptyHeroSubtitle: String,
    val aiChip: String,
    // Import sheet
    val importPgnTitle: String,
    val importPgnSubtitle: String,
    val pgnTextLabel: String,
    val operaGameChip: String,
    val optionalApiKeyLabel: String,
    val analyzeGameBtn: String,
    val engineOnlyBtn: String,
    val apiKeyNeededTitle: String,
    val apiKeyNeededMessage: String,
    val addApiKeyBtn: String,
    val engineAnalysisOnlyBtn: String,
    // Analysis progress
    val analysisFailed: String,
    val unexpectedError: String,
    val backToLibrary: String,
    val stageEngineTitle: String,
    val stageCommentaryTitle: String,
    val onDeviceBadge: String,
    val cloudBadge: String,
    val runningLocallyStatus: String,
    val engineSpecLabel: String,
    val nnueNetworkLabel: String,
    val accuracyStyleSection: String,
    val evalDepthSpecLabel: String,
    val modelSpecLabel: String,
    val statusConnecting: String,
    val statusThinking: String,
    val statusStreaming: String,
    val startingEngine: String,
    val analysisCancelled: String,
    // Game Review
    val gameOverview: String,
    val overviewPlaceholder: String,
    val generateAiCommentary: String,
    val noAiCommentaryYet: String,
    val noNoteForMove: String,
    val bestPrefix: String,
    val gameSummary: String,
    val aiSummarySection: String,
    val accuracySection: String,
    val accuracyExplanation: String,
    val bestMovesLabel: String,
    val mistakesLabel: String,
    val blundersLabel: String,
    val analysisDetailsSection: String,
    val positionsEvaluatedLabel: String,
    val avgCentipawnLossLabel: String,
    val engineTimeLabel: String,
    val aiModelDetailLabel: String,
    val coverageLabel: String,
    val analyzedAtLabel: String,
    val notGeneratedLabel: String,
    val noSummaryYet: String,
    val keyTurningPoints: String,
    val refreshCommentary: String,
    val fullText: String,
    val hideText: String,
    val aiCommentaryTextTitle: String,
    val copyFullText: String,
    val copiedLabel: String,
    val firstMove: String,
    val previousMove: String,
    val play: String,
    val pause: String,
    val nextMove: String,
    val lastMove: String,
    val flipBoard: String,
    val previousShort: String,
    val nextShort: String,
    val playbackSettingsTitle: String,
    val dynamicPlaybackLabel: String,
    val dynamicPlaybackSubtitle: String,
    val playbackSpeedLabel: String,
    val playbackSpeedSubtitle: String,
    val speedSlower: String,
    val speedDefault: String,
    val speedFaster: String,
    val holdStepHint: String,
    // Settings
    val generalSection: String,
    val languageSection: String,
    val appThemeSection: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDark: String,
    val boardAnimationsSection: String,
    val animModeFull: String,
    val animModeReduce: String,
    val animModeDisable: String,
    val animModeFullDesc: String,
    val animModeReduceDesc: String,
    val animModeDisableDesc: String,
    val googleAiSection: String,
    val googleAiKeySection: String,
    val googleAiKeySubtitle: String,
    val aiModelSection: String,
    val selectedModelLabel: String,
    val refreshModels: String,
    val saveKeyToLoadModels: String,
    val currentModelPrefix: String,
    val coachingVoiceSection: String,
    val boardThemeSection: String,
    val runSetupAgain: String,
    val toggleKeyVisibility: String,
    // Speed summaries
    val speedVeryFast: String,
    val speedFast: String,
    val speedBalanced: String,
    val speedPowerSaving: String,
    // ViewModel snackbars
    val gameDeleted: String,
    val addApiKeyFirst: String,
    val speedTestFailed: String,
    val couldNotLoadModels: String,
    val verificationFailed: String,
    val connectionFailed: String,
    val invalidPgn: String,
    val analysisSavedAddKey: String,
    // API recovery & streaming & usage
    val quotaReachedTitle: String,
    val modelOverloadedTitle: String,
    val modelUnavailableTitle: String,
    val authErrorTitle: String,
    val switchModelLabel: String,
    val switchModelTitle: String,
    val switchModelSubtitle: String,
    val chooseModelSheetTitle: String,
    val switchAndRetry: String,
    val retrySameModel: String,
    val openWithoutAi: String,
    val writingSummary: String,
    val quotaHitBadge: String,
    val usageSectionTitle: String,
    val usageTodayLabel: String,
    val aiStudioShort: String,
    val usageSubtitle: String,
    val openAiStudioQuotas: String,
    val noUsageToday: String,
    val requestsLabel: String,
    val tokensLabel: String,
    // Lively non-technical analysis status copy
    val sendingGameToCoach: String,
    val coachThinkingTitle: String,
    val switchModelShort: String,
    val coachNotesLabel: String,
    val aiWaitingPhrases: List<String>,
    // App update check & Engine variant (Lite / Full)
    val notifyAppUpdatesLabel: String,
    val notifyAppUpdatesSubtitle: String,
    val updateAvailableTitle: String,
    val updateNoDescription: String,
    val downloadOnGithub: String,
    val notNow: String,
    val dontShowAgain: String,
    val onboardingEngineTitle: String,
    val onboardingEngineSubtitle: String,
    val engineModelHeader: String,
    val engineLiteTitle: String,
    val openGoogleAiStudio: String,
    val engineLiteBadge: String,
    val engineLiteDesc: String,
    val engineFullTitle: String,
    val engineFullSizeBadge: String,
    val engineFullDownloadedBadge: String,
    val engineFullDesc: String,
    val downloadFullEngineBtn: String,
    val deleteFullEngineBtn: String,
    val engineDownloadFailed: String,
    val engineFullReadyNotice: String,
    val engineLiteActiveNotice: String,
    val coach: CoachStrings,
    val vision: VisionStrings
) {
    fun updateVersionTransition(currentVersion: String, latestTag: String): String =
        "v$currentVersion → $latestTag"

    fun downloadingEngineProgress(mbDone: Int, mbTotal: Int): String = if (language == AppLanguage.TURKISH) {
        "İndiriliyor… $mbDone / $mbTotal MB"
    } else {
        "Downloading… $mbDone / $mbTotal MB"
    }

    fun stepCounter(current: Int, total: Int): String =
        if (language == AppLanguage.TURKISH) "$current / $total" else "$current of $total"

    fun depthReadout(depth: Int): String =
        if (language == AppLanguage.TURKISH) "Derinlik $depth" else "Depth $depth"

    fun speedNodesPerSec(formattedNps: String): String =
        if (language == AppLanguage.TURKISH) "$formattedNps konum/sn" else "$formattedNps positions/sec"

    fun speedWithLabel(formattedNps: String): String =
        if (language == AppLanguage.TURKISH) "Hız: $formattedNps konum/sn" else "Speed: $formattedNps positions/sec"

    fun movesCount(plies: Int): String {
        val fullMoves = (plies + 1) / 2
        return if (language == AppLanguage.TURKISH) "$fullMoves hamle" else "$fullMoves moves"
    }

    fun parsedMoves(plies: Int): String {
        val fullMoves = (plies + 1) / 2
        return if (language == AppLanguage.TURKISH) "$fullMoves hamle yüklendi" else "$fullMoves moves loaded"
    }

    fun modelsAvailable(count: Int): String =
        if (language == AppLanguage.TURKISH) {
            "$count model mevcut"
        } else {
            "$count models available"
        }

    fun connectedLoadedModels(count: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Bağlandı • $count model yüklendi"
        } else {
            "Connected • Loaded $count models"
        }

    fun commentaryUpdated(done: Int, total: Int): String =
        if (language == AppLanguage.TURKISH) {
            "AI yorumu güncellendi ($done/$total hamle)"
        } else {
            "AI commentary updated ($done/$total moves)"
        }

    fun streamingMoveProgress(done: Int, total: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Hamle $done / $total yorumlanıyor"
        } else {
            "Commentary $done / $total moves"
        }

    fun suggestedWaitHint(seconds: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Önerilen bekleme: ${seconds} sn"
        } else {
            "Suggested wait: ${seconds}s"
        }

    fun usageSummaryLine(requests: Int, tokensFormatted: String): String =
        if (language == AppLanguage.TURKISH) {
            "$requests $requestsLabel • $tokensFormatted $tokensLabel"
        } else {
            "$requests $requestsLabel • $tokensFormatted $tokensLabel"
        }

    fun sharingMovesWithCoach(total: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Tüm $total hamle ve kritik anlar paylaşılıyor."
        } else {
            "Sharing all $total moves and key turning points."
        }

    fun retryWaitingBusy(seconds: Int, nextAttempt: Int, maxAttempts: Int): String =
        if (language == AppLanguage.TURKISH) {
            "AI servisi şu an yoğun — $seconds sn içinde tekrar deneniyor ($nextAttempt / $maxAttempts)."
        } else {
            "The AI service is busy right now — trying again in ${seconds}s ($nextAttempt of $maxAttempts)."
        }

    fun retryWaitingRateLimit(seconds: Int, nextAttempt: Int, maxAttempts: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Şu an çok fazla istek var — $seconds sn içinde tekrar deneniyor ($nextAttempt / $maxAttempts)."
        } else {
            "Too many requests right now — trying again in ${seconds}s ($nextAttempt of $maxAttempts)."
        }

    fun retryWaitingNetwork(seconds: Int, nextAttempt: Int, maxAttempts: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Bağlantı aksaklığı — $seconds sn içinde tekrar deneniyor ($nextAttempt / $maxAttempts)."
        } else {
            "Connection hiccup — trying again in ${seconds}s ($nextAttempt of $maxAttempts)."
        }

    fun retryingAttempt(attempt: Int, maxAttempts: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Tekrar deneniyor ($attempt / $maxAttempts) — yanıt bekleniyor…"
        } else {
            "Trying again ($attempt of $maxAttempts) — waiting for a response…"
        }

    fun evalDepthValue(depth: Int): String = "${depthTierLabel(depth)} (d$depth)"

    fun evaluationModeName(mode: EvaluationMode): String =
        if (mode == EvaluationMode.DYNAMIC) modeDynamic else modeStatic

    fun playbackSpeedName(speed: PlaybackSpeed): String = when (speed) {
        PlaybackSpeed.SLOWER -> speedSlower
        PlaybackSpeed.DEFAULT -> speedDefault
        PlaybackSpeed.FASTER -> speedFaster
    }

    fun playbackSpeedMultiplierLabel(speed: PlaybackSpeed): String = when (speed) {
        PlaybackSpeed.SLOWER -> "0.75×"
        PlaybackSpeed.DEFAULT -> "1×"
        PlaybackSpeed.FASTER -> "1.5×"
    }

    fun boardAnimationModeName(mode: BoardAnimationMode): String = when (mode) {
        BoardAnimationMode.FULL -> animModeFull
        BoardAnimationMode.REDUCED -> animModeReduce
        BoardAnimationMode.DISABLED -> animModeDisable
    }

    fun boardAnimationModeDescription(mode: BoardAnimationMode): String = when (mode) {
        BoardAnimationMode.FULL -> animModeFullDesc
        BoardAnimationMode.REDUCED -> animModeReduceDesc
        BoardAnimationMode.DISABLED -> animModeDisableDesc
    }

    fun appThemeModeName(mode: AppThemeMode): String = when (mode) {
        AppThemeMode.SYSTEM -> themeSystem
        AppThemeMode.LIGHT -> themeLight
        AppThemeMode.DARK -> themeDark
    }

    fun engineSummaryBadge(depth: Int, mode: EvaluationMode): String =
        if (mode == EvaluationMode.DYNAMIC) {
            "d$depth+ • $modeDynamic"
        } else {
            "d$depth • $modeStatic"
        }

    fun recommendedSetupLabel(depth: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Derinlik $depth+ • $modeDynamic"
        } else {
            "Depth $depth+ • $modeDynamic"
        }

    fun dynamicDepthReadout(minDepth: Int, reachedDepth: Int): String =
        if (reachedDepth > minDepth) {
            "${depthTierLabel(minDepth)} (d$minDepth → d$reachedDepth)"
        } else {
            "${depthTierLabel(minDepth)} (d$minDepth+)"
        }

    fun dynamicDepthSummary(minDepth: Int, avgDepth: Double, maxDepth: Int): String =
        if (maxDepth > minDepth) {
            val formattedAvg = String.format(java.util.Locale.US, "%.1f", avgDepth)
            if (language == AppLanguage.TURKISH) {
                "d$minDepth+ (ort. $formattedAvg • maks d$maxDepth)"
            } else {
                "d$minDepth+ (avg $formattedAvg • max d$maxDepth)"
            }
        } else {
            evalDepthValue(minDepth)
        }

    fun statusRetrying(attempt: Int, max: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Tekrar deneniyor ($attempt/$max)…"
        } else {
            "Retrying ($attempt/$max)…"
        }

    fun positionsEvaluatedValue(plies: Int): String =
        if (language == AppLanguage.TURKISH) {
            "${plies + 1} ($plies yarı hamle)"
        } else {
            "${plies + 1} ($plies plies)"
        }

    fun acplPairValue(whiteAcpl: Int, blackAcpl: Int): String =
        if (language == AppLanguage.TURKISH) {
            "Beyaz $whiteAcpl • Siyah $blackAcpl cp"
        } else {
            "White $whiteAcpl • Black $blackAcpl cp"
        }

    fun coverageValue(commented: Int, total: Int): String =
        if (language == AppLanguage.TURKISH) {
            "$commented / $total yarı hamle"
        } else {
            "$commented / $total plies"
        }

    fun depthTierLabel(depth: Int): String = when (language) {
        AppLanguage.ENGLISH -> when {
            depth <= 12 -> "Quick"
            depth <= 15 -> "Balanced"
            depth <= 17 -> "Strong"
            depth <= 20 -> "Thorough"
            else -> "Maximum"
        }
        AppLanguage.TURKISH -> when {
            depth <= 12 -> "Hızlı"
            depth <= 15 -> "Dengeli"
            depth <= 17 -> "Güçlü"
            depth <= 20 -> "Kapsamlı"
            else -> "Maksimum"
        }
    }

    fun classificationName(classification: MoveClassification): String = when (language) {
        AppLanguage.ENGLISH -> classification.displayName
        AppLanguage.TURKISH -> when (classification) {
            MoveClassification.BOOK -> "Kitap"
            MoveClassification.BEST -> "En İyi"
            MoveClassification.GREAT -> "Harika"
            MoveClassification.EXCELLENT -> "Mükemmel"
            MoveClassification.GOOD -> "İyi"
            MoveClassification.INACCURACY -> "Dikkatsizlik"
            MoveClassification.MISTAKE -> "Hata"
            MoveClassification.BLUNDER -> "Büyük Hata"
        }
    }

    fun toneName(tone: CoachingTone): String = when (language) {
        AppLanguage.ENGLISH -> tone.displayName
        AppLanguage.TURKISH -> when (tone) {
            CoachingTone.COACH -> "Kulüp Koçu"
            CoachingTone.FRIENDLY -> "Samimi"
            CoachingTone.BLUNT_GM -> "Sert Büyükusta"
            CoachingTone.MITTENS -> "Mittens"
        }
    }

    fun toneDescription(tone: CoachingTone): String = when (language) {
        AppLanguage.ENGLISH -> when (tone) {
            CoachingTone.MITTENS -> "😺"
            else -> tone.instruction
        }
        AppLanguage.TURKISH -> when (tone) {
            CoachingTone.COACH -> "Açık, öğretici ve pratik bir koç üslubu. Aday hamlelere, taktiklere ve konumsal fikirlere odaklanır."
            CoachingTone.FRIENDLY -> "Sıcak, cesaretlendirici ve anlaşılır bir üslup. Gelişmekte olan oyuncular için ağır terimlerden kaçınır."
            CoachingTone.BLUNT_GM -> "Doğrudan, keskin ve esprili bir büyükusta üslubu. Hataları yumuşatmadan ama öğretici şekilde gösterir."
            CoachingTone.MITTENS -> "😺"
        }
    }

    fun boardThemeName(theme: BoardThemeId): String = when (language) {
        AppLanguage.ENGLISH -> theme.displayName
        AppLanguage.TURKISH -> when (theme) {
            BoardThemeId.WALNUT -> "Ceviz"
            BoardThemeId.EMERALD -> "Zümrüt"
            BoardThemeId.SLATE -> "Arduvaz"
            BoardThemeId.TERRACOTTA -> "Kiremit"
        }
    }

    fun benchmarkSummaryForDepth(recommendedDepth: Int): String = when {
        recommendedDepth >= 18 -> speedVeryFast
        recommendedDepth >= 16 -> speedFast
        recommendedDepth >= 14 -> speedBalanced
        else -> speedPowerSaving
    }

    fun accuracyFlavorName(flavor: AccuracyFlavor): String = when (language) {
        AppLanguage.ENGLISH -> when (flavor) {
            AccuracyFlavor.LICHESS -> "Lichess"
            AccuracyFlavor.CHESS_COM -> "Chess.com-like"
            AccuracyFlavor.CLASSIC_ACPL -> "Classic (CP)"
        }
        AppLanguage.TURKISH -> when (flavor) {
            AccuracyFlavor.LICHESS -> "Lichess"
            AccuracyFlavor.CHESS_COM -> "Chess.com benzeri"
            AccuracyFlavor.CLASSIC_ACPL -> "Klasik (CP)"
        }
    }

    fun accuracyFlavorDescription(flavor: AccuracyFlavor): String = when (language) {
        AppLanguage.ENGLISH -> when (flavor) {
            AccuracyFlavor.LICHESS ->
                "Combines position volatility and harmonic mean so blunders carry realistic weight."
            AccuracyFlavor.CHESS_COM ->
                "CAPS-inspired weighting that penalizes mistakes hardest in close positions."
            AccuracyFlavor.CLASSIC_ACPL ->
                "Calculated directly from average centipawn loss across all moves."
        }
        AppLanguage.TURKISH -> when (flavor) {
            AccuracyFlavor.LICHESS ->
                "Konum oynaklığı ve harmonik ortalamayı birleştirerek büyük hatalara gerçekçi ağırlık verir."
            AccuracyFlavor.CHESS_COM ->
                "Yakın konumlarda yapılan hataları daha sert cezalandıran CAPS benzeri ağırlıklandırma."
            AccuracyFlavor.CLASSIC_ACPL ->
                "Tüm hamlelerdeki ortalama santipiyon kaybından doğrudan hesaplanır."
        }
    }
}

val EnglishStrings = AppStrings(
    language = AppLanguage.ENGLISH,
    back = "Back",
    skip = "Skip",
    continueLabel = "Continue",
    getStarted = "Get Started",
    cancel = "Cancel",
    settings = "Settings",
    deleteGame = "Delete game",
    apiKey = "API Key",
    saveKey = "Save Key",
    testKey = "Test Key",
    paste = "Paste",
    pgnFile = ".pgn file",
    welcomeTitle = "Welcome!",
    welcomeSubtitle = "Choose your preferred language for the app and AI commentary.",
    englishSubtitle = "Interface and commentary in English",
    turkishSubtitle = "Arayüz ve yorumlar Türkçe",
    chooseCoachTitle = "Commentary Persona",
    chooseCoachSubtitle = "Pick how AI commentary speaks to you. You can change this anytime.",
    engineDepthSubtitle = "We test your device's speed to pick the best balance of accuracy and speed.",
    testingDeviceSpeed = "Testing device speed…",
    reTest = "Re-test",
    runSpeedTest = "Run Speed Test",
    apiKeyTitle = "Google AI API key",
    apiKeySubtitle = "Get a free API key from Google AI Studio to unlock AI commentary. Stored securely on this device. Optional if you only want engine analysis.",
    verifyAndLoadModels = "Verify & Load Models",
    modelLabel = "Model",
    depthSliderFaster = "10 • Faster",
    depthSliderStronger = "22 • Maximum",
    depthExplanation = "Controls how many moves ahead the chess engine looks. Higher values find trickier tactics, but take a little longer per game.",
    engineAccuracyHeader = "Engine Accuracy",
    evaluationModeHeader = "Evaluation Mode",
    modeStatic = "Static",
    modeDynamic = "Dynamic",
    modeStaticExplanation = "Analyzes every move at the exact depth you choose.",
    modeDynamicExplanation = "Never drops below your chosen depth, and searches deeper on faster positions like endgames.",
    evalDepthHeader = "Evaluation Depth",
    minEvalDepthHeader = "Minimum Evaluation Depth",
    depthSlowWarning = "Depth 21–22 is much slower on most devices — best for short or important games.",
    presetRecommended = "Recommended",
    presetCustom = "Custom",
    recommendedEngineNote = "Tuned automatically from your device's speed test. You can fine-tune it anytime in Settings or before analyzing.",
    notTestedYet = "Not tested yet",
    testDevice = "Test Device",
    analyzeShort = "Analyze",
    historyLabel = "History",
    emptyHeroTitle = "Analyze any game\nwith AI commentary.",
    emptyHeroSubtitle = "Paste a PGN to get on-device engine analysis and clear move-by-move coaching.",
    aiChip = "AI",
    importPgnTitle = "Import Game",
    importPgnSubtitle = "Paste a PGN for full game analysis, or a FEN for manual analysis.",
    pgnTextLabel = "PGN or FEN",
    operaGameChip = "Opera Game",
    optionalApiKeyLabel = "Google AI API Key (optional)",
    analyzeGameBtn = "Analyze Game",
    engineOnlyBtn = "Engine Only",
    apiKeyNeededTitle = "API key needed for AI commentary",
    apiKeyNeededMessage = "To get AI commentary for your game, add your Google AI API key in Settings. You can also run on-device engine analysis without a key.",
    addApiKeyBtn = "Add API Key",
    engineAnalysisOnlyBtn = "Engine Analysis Only",
    analysisFailed = "Analysis Failed",
    unexpectedError = "An unexpected error occurred.",
    backToLibrary = "Back to Library",
    stageEngineTitle = "Engine Analysis",
    stageCommentaryTitle = "AI Commentary",
    onDeviceBadge = "On-device",
    cloudBadge = "Cloud",
    runningLocallyStatus = "Running locally",
    engineSpecLabel = "Engine",
    nnueNetworkLabel = "NNUE Network",
    accuracyStyleSection = "Accuracy Style",
    evalDepthSpecLabel = "Evaluation Depth",
    modelSpecLabel = "Model",
    statusConnecting = "Connecting…",
    statusThinking = "Thinking…",
    statusStreaming = "Streaming",
    startingEngine = "Starting engine…",
    analysisCancelled = "Analysis cancelled",
    gameOverview = "Game Overview",
    overviewPlaceholder = "Step through the moves or scrub the evaluation graph to inspect engine analysis and AI commentary for every move.",
    generateAiCommentary = "Generate AI Commentary",
    noAiCommentaryYet = "No AI commentary yet.",
    noNoteForMove = "No commentary note returned for this move.",
    bestPrefix = "Best",
    gameSummary = "Game Report",
    aiSummarySection = "AI Commentary",
    accuracySection = "Accuracy",
    accuracyExplanation = "How closely each player matched the engine's best moves.",
    bestMovesLabel = "Best",
    mistakesLabel = "Mistakes",
    blundersLabel = "Blunders",
    analysisDetailsSection = "Analysis Details",
    positionsEvaluatedLabel = "Positions Evaluated",
    avgCentipawnLossLabel = "Avg. Centipawn Loss",
    engineTimeLabel = "Engine Time",
    aiModelDetailLabel = "AI Model",
    coverageLabel = "Commentary Coverage",
    analyzedAtLabel = "Analyzed",
    notGeneratedLabel = "Not generated",
    noSummaryYet = "AI commentary hasn't been generated. Tap the button below to get an AI overview and move-by-move notes.",
    keyTurningPoints = "Key Turning Points",
    refreshCommentary = "Regenerate AI Commentary",
    fullText = "Full Text",
    hideText = "Hide Text",
    aiCommentaryTextTitle = "AI Commentary Text",
    copyFullText = "Copy text",
    copiedLabel = "Copied",
    firstMove = "First move",
    previousMove = "Previous move",
    play = "Play",
    pause = "Pause",
    nextMove = "Next move",
    lastMove = "Last move",
    flipBoard = "Flip board",
    previousShort = "Previous",
    nextShort = "Next",
    playbackSettingsTitle = "Playback Settings",
    dynamicPlaybackLabel = "Dynamic Reading Time",
    dynamicPlaybackSubtitle = "Stays longer on moves with longer AI notes so you have time to read.",
    playbackSpeedLabel = "Playback Speed",
    playbackSpeedSubtitle = "Applies whether Dynamic Reading Time is on or off.",
    speedSlower = "Slower",
    speedDefault = "Default",
    speedFaster = "Faster",
    holdStepHint = "Tip: Hold Previous or Next to jump to the first or last move.",
    generalSection = "General",
    languageSection = "Language",
    appThemeSection = "App Theme",
    themeSystem = "System",
    themeLight = "Light",
    themeDark = "Dark",
    boardAnimationsSection = "Board Animations",
    animModeFull = "Full",
    animModeReduce = "Reduce",
    animModeDisable = "Disable",
    animModeFullDesc = "Full 3D piece lift and capture animations.",
    animModeReduceDesc = "Simple piece slides and a basic fade on captures.",
    animModeDisableDesc = "Disables all board and capture animations.",
    googleAiSection = "Google AI",
    googleAiKeySection = "Google AI API Key",
    googleAiKeySubtitle = "Get an API key from Google AI Studio. Stored securely on this device and sent only to Google AI.",
    aiModelSection = "AI Model",
    selectedModelLabel = "Selected Model",
    refreshModels = "Refresh models",
    saveKeyToLoadModels = "Save your API key and tap refresh to load the latest available models.",
    currentModelPrefix = "Current",
    coachingVoiceSection = "Commentary Persona",
    boardThemeSection = "Board Theme",
    runSetupAgain = "Run Setup Again",
    toggleKeyVisibility = "Toggle key visibility",
    speedVeryFast = "Very fast device",
    speedFast = "Fast device",
    speedBalanced = "Balanced speed",
    speedPowerSaving = "Quick & power-saving",
    gameDeleted = "Game deleted",
    addApiKeyFirst = "Add your Google AI API key first",
    speedTestFailed = "Speed test failed",
    couldNotLoadModels = "Could not load models",
    verificationFailed = "Verification failed",
    connectionFailed = "Connection failed",
    invalidPgn = "Invalid PGN",
    analysisSavedAddKey = "Analysis saved. Add your Google AI key in Settings for commentary.",
    quotaReachedTitle = "Quota reached",
    modelOverloadedTitle = "Model temporarily busy",
    modelUnavailableTitle = "Model unavailable",
    authErrorTitle = "API key issue",
    switchModelLabel = "Switch to another model",
    switchModelTitle = "Switch AI Model",
    switchModelSubtitle = "Choose another model to generate AI commentary for this game.",
    chooseModelSheetTitle = "Choose AI Model",
    switchAndRetry = "Switch & Retry",
    retrySameModel = "Retry",
    openWithoutAi = "Skip AI Commentary",
    writingSummary = "Writing game summary…",
    quotaHitBadge = "Quota hit",
    usageSectionTitle = "Usage & Quotas",
    usageTodayLabel = "Usage Today",
    aiStudioShort = "AI Studio",
    usageSubtitle = "Google AI doesn't share remaining quota through the API. Below is your local usage today, or open AI Studio to check live limits.",
    openAiStudioQuotas = "Open AI Studio Quotas",
    noUsageToday = "No AI requests today yet.",
    requestsLabel = "requests",
    tokensLabel = "tokens",
    sendingGameToCoach = "Sending game for AI commentary…",
    coachThinkingTitle = "Analyzing the game…",
    switchModelShort = "Switch model",
    coachNotesLabel = "AI notes",
    aiWaitingPhrases = listOf(
        "Reviewing the opening and key turning points…",
        "Looking at where the momentum shifted…",
        "Preparing clear explanations for the biggest mistakes…",
        "Putting together move-by-move notes…",
        "Still working — longer games take a few extra seconds…"
    ),
    notifyAppUpdatesLabel = "Notify on new app updates",
    notifyAppUpdatesSubtitle = "Check GitHub Releases when fisherman starts.",
    updateAvailableTitle = "Update Available",
    updateNoDescription = "A new version of fisherman is ready on GitHub.",
    downloadOnGithub = "Download on GitHub",
    notNow = "Not Now",
    dontShowAgain = "Don't Show Again",
    onboardingEngineTitle = "Chess Engine",
    openGoogleAiStudio = "Open Google AI Studio",
    onboardingEngineSubtitle = "fisherman includes Stockfish 18 Lite so it works offline right away. You can also download Stockfish 19 for deeper, more accurate analysis.",
    engineModelHeader = "Engine Model",
    engineLiteTitle = "Stockfish 18 Lite",
    engineLiteBadge = "Built-in",
    engineLiteDesc = "Lightweight NNUE built into the app. Fast and ready offline.",
    engineFullTitle = "Stockfish 19",
    engineFullSizeBadge = "~94 MB",
    engineFullDownloadedBadge = "Downloaded",
    engineFullDesc = "Full Stockfish NNUE for maximum evaluation accuracy.",
    downloadFullEngineBtn = "Download Stockfish 19 (~94 MB)",
    deleteFullEngineBtn = "Remove Stockfish 19 (~94 MB)",
    engineDownloadFailed = "Download failed. Check your connection and try again.",
    engineFullReadyNotice = "Stockfish 19 is active.",
    engineLiteActiveNotice = "Using built-in Stockfish 18 Lite.",
    coach = CoachStrings(
        boardEditorTitle = "Board Editor",
        boardEditorEntryLabel = "Board Editor & Manual Analysis",
        manualCoachTitle = "Manual Analysis",
        openCoachModeBtn = "Manual Analysis",
        sideToMoveLabel = "Side to Move",
        whiteLabel = "White",
        blackLabel = "Black",
        castlingRightsLabel = "Castling Rights",
        startPositionLabel = "Start Position",
        clearBoardLabel = "Clear",
        pasteFenLabel = "Paste FEN",
        copyFenLabel = "Copy FEN",
        fenCopiedLabel = "FEN copied",
        invalidFenError = "Invalid FEN in clipboard",
        eraserLabel = "Erase",
        lowConfidenceBanner = "Highlighted squares have lower scan confidence. Tap any square to verify or fix.",
        fenErrMissingWhiteKing = "Add a White king to continue.",
        fenErrMissingBlackKing = "Add a Black king to continue.",
        fenErrMultipleWhiteKings = "Only one White king is allowed.",
        fenErrMultipleBlackKings = "Only one Black king is allowed.",
        fenErrPawnBackRank = "Pawns cannot be on rank 1 or rank 8.",
        fenErrTooManyPawns = "A side cannot have more than 8 pawns.",
        fenErrTooManyPieces = "A side cannot have more than 16 pieces.",
        fenErrOpponentInCheck = "The side not to move cannot be in check.",
        fenErrInvalidFormat = "Invalid board position.",
        candidateLinesTitle = "Top Engine Lines",
        analyzingPosition = "Analyzing position…",
        noCandidateLines = "Waiting for engine lines…",
        checkmateLabel = "Checkmate",
        stalemateLabel = "Stalemate",
        undoMoveLabel = "Undo",
        redoMoveLabel = "Redo",
        resetPositionLabel = "Reset",
        backToMainLineLabel = "Back to main line",
        editPositionLabel = "Edit position",
        toggleBestArrowLabel = "Best-move arrow",
        explainPositionBtn = "Explain This Position",
        explainingPositionLabel = "Writing explanation…",
        explainPositionPlaceholder = "Tap below to ask AI to explain the current position using Stockfish's top lines.",
        explainPositionStaleNote = "Position changed — tap to refresh explanation.",
        choosePromotionTitle = "Promote Pawn",
        queenLabel = "Queen",
        rookLabel = "Rook",
        bishopLabel = "Bishop",
        knightLabel = "Knight",
        manualAnalysisBtn = "Manual Analysis",
        boardEditorChip = "Board Editor",
        invalidPgnOrFenHint = "Enter a valid PGN or FEN",
        rotateBoardLabel = "Rotate 90°"
    ),
    vision = VisionStrings(
        analyzeSheetTitle = "Analyze",
        scanOptionTitle = "Scan",
        scanOptionDesc = "Board photo or 2D diagram",
        importOptionTitle = "Import",
        importOptionDesc = "Paste PGN or FEN, or edit a board",
        scanTitle = "Scan",
        cameraPermissionTitle = "Camera access needed",
        cameraPermissionDesc = "Allow camera access to scan a chess board, or pick an image from your gallery.",
        allowCameraBtn = "Allow Camera",
        pickFromGalleryBtn = "Gallery",
        captureBtn = "Capture",
        useNowBtn = "Use Now",
        scanHintUnified = "Point at a chess board or diagram",
        moveAroundBoardHint = "Move slowly around the board",
        tiltSlightlyHint = "Tilt device slightly for a clearer view",
        diagramDetectedHint = "2D diagram detected",
        scanningImageLabel = "Reading image…",
        nothingDetectedError = "No chess board was found. Try clearer lighting or a flatter angle.",
        confirmBoardTitle = "Is this correct?",
        confirmBoardSubtitle = "Tap any square to adjust before analysis",
        turnOnFlashDesc = "Turn on flash",
        turnOffFlashDesc = "Turn off flash"
    )
)

val TurkishStrings = AppStrings(
    language = AppLanguage.TURKISH,
    back = "Geri",
    skip = "Atla",
    continueLabel = "Devam",
    getStarted = "Başla",
    cancel = "İptal",
    settings = "Ayarlar",
    deleteGame = "Oyunu sil",
    apiKey = "API Anahtarı",
    saveKey = "Anahtarı Kaydet",
    testKey = "Anahtarı Test Et",
    paste = "Yapıştır",
    pgnFile = ".pgn dosyası",
    welcomeTitle = "Hoş geldiniz!",
    welcomeSubtitle = "Uygulama ve AI yorumları için tercih ettiğiniz dili seçin.",
    englishSubtitle = "Interface and commentary in English",
    turkishSubtitle = "Arayüz ve yorumlar Türkçe",
    chooseCoachTitle = "Yorum Tarzı",
    chooseCoachSubtitle = "AI yorumlarının nasıl konuşacağını seç. İstediğin zaman değiştirebilirsin.",
    engineDepthSubtitle = "Doğruluk ve hız arasında en iyi dengeyi seçmek için cihazının hızını test ediyoruz.",
    testingDeviceSpeed = "Cihaz hızı test ediliyor…",
    reTest = "Tekrar Test Et",
    runSpeedTest = "Hız Testi Yap",
    apiKeyTitle = "Google AI API anahtarı",
    apiKeySubtitle = "AI yorumlarını açmak için Google AI Studio'dan ücretsiz bir API anahtarı alın. Bu cihazda güvenle saklanır. Yalnızca motor analizi için isteğe bağlıdır.",
    verifyAndLoadModels = "Doğrula ve Modelleri Yükle",
    modelLabel = "Model",
    depthSliderFaster = "10 • Daha hızlı",
    depthSliderStronger = "22 • Maksimum",
    depthExplanation = "Satranç motorunun kaç hamle ilerisini hesaplayacağını belirler. Daha yüksek değerler ince taktikleri daha iyi yakalar, ancak analiz biraz daha uzun sürer.",
    engineAccuracyHeader = "Motor Doğruluğu",
    evaluationModeHeader = "Değerlendirme Modu",
    modeStatic = "Statik",
    modeDynamic = "Dinamik",
    modeStaticExplanation = "Her hamleyi tam olarak seçtiğin derinlikte analiz eder.",
    modeDynamicExplanation = "Seçtiğin derinliğin altına hiç inmez; oyun sonu gibi hızlı konumlarda daha derine iner.",
    evalDepthHeader = "Değerlendirme Derinliği",
    minEvalDepthHeader = "Minimum Değerlendirme Derinliği",
    depthSlowWarning = "Derinlik 21–22 çoğu cihazda çok daha yavaştır — kısa veya önemli oyunlar için idealdir.",
    presetRecommended = "Önerilen",
    presetCustom = "Özel",
    recommendedEngineNote = "Cihaz hız testine göre otomatik ayarlanır. İstediğin zaman Ayarlar'dan veya analiz öncesinde özelleştirebilirsin.",
    notTestedYet = "Henüz test edilmedi",
    testDevice = "Cihazı Test Et",
    analyzeShort = "Analiz Et",
    historyLabel = "Geçmiş",
    emptyHeroTitle = "Her oyunu\nAI yorumuyla analiz et.",
    emptyHeroSubtitle = "Cihaz içi motor analizi ve net hamle hamle yorumlar için bir PGN yapıştır.",
    aiChip = "AI",
    importPgnTitle = "Oyun İçe Aktar",
    importPgnSubtitle = "Tam oyun analizi için PGN veya manuel analiz için FEN yapıştırın.",
    pgnTextLabel = "PGN veya FEN",
    operaGameChip = "Opera Oyunu",
    optionalApiKeyLabel = "Google AI API Anahtarı (isteğe bağlı)",
    analyzeGameBtn = "Oyunu Analiz Et",
    engineOnlyBtn = "Sadece Motor",
    apiKeyNeededTitle = "AI yorumu için API anahtarı gerekli",
    apiKeyNeededMessage = "Oyunun için AI yorumu almak üzere Ayarlar'dan Google AI API anahtarını eklemen gerekir. Anahtar olmadan yalnızca cihaz içi motor analizi de çalıştırabilirsin.",
    addApiKeyBtn = "API Anahtarı Ekle",
    engineAnalysisOnlyBtn = "Yalnızca Motor Analizi",
    analysisFailed = "Analiz Başarısız",
    unexpectedError = "Beklenmeyen bir hata oluştu.",
    backToLibrary = "Listeye Dön",
    stageEngineTitle = "Motor Analizi",
    stageCommentaryTitle = "AI Yorumu",
    onDeviceBadge = "Cihaz içi",
    cloudBadge = "Bulut",
    runningLocallyStatus = "Yerel olarak çalışıyor",
    engineSpecLabel = "Motor",
    nnueNetworkLabel = "NNUE Ağı",
    accuracyStyleSection = "Doğruluk Hesabı",
    evalDepthSpecLabel = "Değerlendirme Derinliği",
    modelSpecLabel = "Model",
    statusConnecting = "Bağlanıyor…",
    statusThinking = "Düşünüyor…",
    statusStreaming = "Aktarılıyor",
    startingEngine = "Motor başlatılıyor…",
    analysisCancelled = "Analiz iptal edildi",
    gameOverview = "Oyun Özeti",
    overviewPlaceholder = "Her hamlenin motor analizini ve AI yorumunu görmek için hamleler arasında gezinin veya değerlendirme grafiğini kaydırın.",
    generateAiCommentary = "AI Yorumu Oluştur",
    noAiCommentaryYet = "Henüz AI yorumu yok.",
    noNoteForMove = "Bu hamle için yorum döndürülmedi.",
    bestPrefix = "En İyi",
    gameSummary = "Oyun Raporu",
    aiSummarySection = "AI Yorumu",
    accuracySection = "Doğruluk",
    accuracyExplanation = "Her oyuncunun motorun en iyi hamlelerine ne kadar yakın oynadığı.",
    bestMovesLabel = "En İyi",
    mistakesLabel = "Hata",
    blundersLabel = "Büyük Hata",
    analysisDetailsSection = "Analiz Detayları",
    positionsEvaluatedLabel = "İncelenen Konum",
    avgCentipawnLossLabel = "Ort. Santipiyon Kaybı",
    engineTimeLabel = "Motor Süresi",
    aiModelDetailLabel = "AI Modeli",
    coverageLabel = "Yorum Kapsamı",
    analyzedAtLabel = "Analiz Tarihi",
    notGeneratedLabel = "Oluşturulmadı",
    noSummaryYet = "AI yorumu henüz oluşturulmadı. AI özeti ve hamle hamle notlar almak için aşağıdaki düğmeye dokun.",
    keyTurningPoints = "Kritik Dönüm Noktaları",
    refreshCommentary = "AI Yorumunu Yenile",
    fullText = "Tam Metin",
    hideText = "Metni Gizle",
    aiCommentaryTextTitle = "AI Yorum Metni",
    copyFullText = "Metni kopyala",
    copiedLabel = "Kopyalandı",
    firstMove = "İlk hamle",
    previousMove = "Önceki hamle",
    play = "Oynat",
    pause = "Duraklat",
    nextMove = "Sonraki hamle",
    lastMove = "Son hamle",
    flipBoard = "Tahtayı çevir",
    previousShort = "Önceki",
    nextShort = "Sonraki",
    playbackSettingsTitle = "Oynatma Ayarları",
    dynamicPlaybackLabel = "Dinamik Okuma Süresi",
    dynamicPlaybackSubtitle = "Uzun AI notları olan hamlelerde okuman için daha uzun bekler.",
    playbackSpeedLabel = "Oynatma Hızı",
    playbackSpeedSubtitle = "Dinamik Okuma Süresi açık veya kapalı olsun her zaman uygulanır.",
    speedSlower = "Yavaş",
    speedDefault = "Normal",
    speedFaster = "Hızlı",
    holdStepHint = "İpucu: İlk veya son hamleye gitmek için Önceki veya Sonraki'ye basılı tut.",
    generalSection = "Genel",
    languageSection = "Dil",
    appThemeSection = "Uygulama Teması",
    themeSystem = "Sistem",
    themeLight = "Açık",
    themeDark = "Koyu",
    boardAnimationsSection = "Tahta Animasyonları",
    animModeFull = "Tam",
    animModeReduce = "Azalt",
    animModeDisable = "Kapalı",
    animModeFullDesc = "Tam 3B taş kaldırma ve alma animasyonları.",
    animModeReduceDesc = "Sade taş kayması ve almalarda basit solma efekti.",
    animModeDisableDesc = "Tüm tahta ve alma animasyonlarını kapatır.",
    googleAiSection = "Google AI",
    googleAiKeySection = "Google AI API Anahtarı",
    googleAiKeySubtitle = "Google AI Studio'dan bir API anahtarı alın. Bu cihazda güvenle saklanır ve yalnızca Google AI'a gönderilir.",
    aiModelSection = "AI Modeli",
    selectedModelLabel = "Seçili Model",
    refreshModels = "Modelleri yenile",
    saveKeyToLoadModels = "Kullanılabilir en güncel modelleri yüklemek için API anahtarınızı kaydedin ve yenileye dokunun.",
    currentModelPrefix = "Seçili",
    coachingVoiceSection = "Yorumcu Kişiliği",
    boardThemeSection = "Tahta Teması",
    runSetupAgain = "Kurulumu Tekrar Çalıştır",
    toggleKeyVisibility = "Anahtarı göster/gizle",
    speedVeryFast = "Çok hızlı cihaz",
    speedFast = "Hızlı cihaz",
    speedBalanced = "Dengeli hız",
    speedPowerSaving = "Hızlı ve tasarruflu",
    gameDeleted = "Oyun silindi",
    addApiKeyFirst = "Önce Google AI API anahtarınızı ekleyin",
    speedTestFailed = "Hız testi başarısız oldu",
    couldNotLoadModels = "Modeller yüklenemedi",
    verificationFailed = "Doğrulama başarısız oldu",
    connectionFailed = "Bağlantı başarısız oldu",
    invalidPgn = "Geçersiz PGN",
    analysisSavedAddKey = "Analiz kaydedildi. Yorum için Ayarlar'dan Google AI anahtarınızı ekleyin.",
    quotaReachedTitle = "Kota doldu",
    modelOverloadedTitle = "Model şu an yoğun",
    modelUnavailableTitle = "Model kullanılamıyor",
    authErrorTitle = "API anahtarı hatası",
    switchModelLabel = "Başka bir modele geç",
    switchModelTitle = "AI Modelini Değiştir",
    switchModelSubtitle = "Bu oyun için AI yorumu üretmek üzere başka bir model seç.",
    chooseModelSheetTitle = "AI Modeli Seç",
    switchAndRetry = "Değiştir ve Tekrar Dene",
    retrySameModel = "Tekrar Dene",
    openWithoutAi = "AI Yorumunu Atla",
    writingSummary = "Oyun özeti yazılıyor…",
    quotaHitBadge = "Kota doldu",
    usageSectionTitle = "Kullanım ve Kotalar",
    usageTodayLabel = "Bugünkü Kullanım",
    aiStudioShort = "AI Studio",
    usageSubtitle = "Google AI kalan kotayı API üzerinden paylaşmaz. Aşağıda bugünkü yerel kullanımını görebilir veya canlı limitler için AI Studio'yu açabilirsin.",
    openAiStudioQuotas = "AI Studio Kotalarını Aç",
    noUsageToday = "Bugün henüz AI isteği yapılmadı.",
    requestsLabel = "istek",
    tokensLabel = "token",
    sendingGameToCoach = "Oyun AI yorumu için gönderiliyor…",
    coachThinkingTitle = "Oyun inceleniyor…",
    switchModelShort = "Model değiştir",
    coachNotesLabel = "AI notları",
    aiWaitingPhrases = listOf(
        "Açılış ve kritik dönüm noktaları inceleniyor…",
        "Oyunun yönünün değiştiği anlara bakılıyor…",
        "Büyük hatalar için anlaşılır açıklamalar hazırlanıyor…",
        "Hamle hamle notlar derleniyor…",
        "Hâlâ çalışıyor — uzun oyunlar birkaç saniye daha sürebilir…"
    ),
    notifyAppUpdatesLabel = "Yeni uygulama güncellemelerini bildir",
    notifyAppUpdatesSubtitle = "fisherman açıldığında GitHub sürümlerini kontrol et.",
    updateAvailableTitle = "Güncelleme Mevcut",
    updateNoDescription = "fisherman'ın yeni bir sürümü GitHub'da hazır.",
    downloadOnGithub = "GitHub'dan İndir",
    notNow = "Şimdi Değil",
    dontShowAgain = "Tekrar Gösterme",
    onboardingEngineTitle = "Satranç Motoru",
    openGoogleAiStudio = "Google AI Studio'yu Aç",
    onboardingEngineSubtitle = "fisherman, çevrimdışı hemen çalışması için Stockfish 18 Lite ile gelir. Daha derin ve doğru analiz için Stockfish 19'u da indirebilirsiniz.",
    engineModelHeader = "Motor Modeli",
    engineLiteTitle = "Stockfish 18 Lite",
    engineLiteBadge = "Dahili",
    engineLiteDesc = "Uygulamaya gömülü hafif NNUE. Hızlı ve çevrimdışı hazır.",
    engineFullTitle = "Stockfish 19",
    engineFullSizeBadge = "~94 MB",
    engineFullDownloadedBadge = "İndirildi",
    engineFullDesc = "Maksimum değerlendirme doğruluğu için Tam Stockfish NNUE.",
    downloadFullEngineBtn = "Stockfish 19'u İndir (~94 MB)",
    deleteFullEngineBtn = "Stockfish 19'u Sil (~94 MB)",
    engineDownloadFailed = "İndirme başarısız oldu. Bağlantınızı kontrol edip tekrar deneyin.",
    engineFullReadyNotice = "Stockfish 19 aktif.",
    engineLiteActiveNotice = "Dahili Stockfish 18 Lite kullanılıyor.",
    coach = CoachStrings(
        boardEditorTitle = "Tahta Düzenleyici",
        boardEditorEntryLabel = "Tahta Düzenleyici ve Manuel Analiz",
        manualCoachTitle = "Manuel Analiz",
        openCoachModeBtn = "Manuel Analiz",
        sideToMoveLabel = "Hamle Sırası",
        whiteLabel = "Beyaz",
        blackLabel = "Siyah",
        castlingRightsLabel = "Rok Hakları",
        startPositionLabel = "Başlangıç Konumu",
        clearBoardLabel = "Temizle",
        pasteFenLabel = "FEN Yapıştır",
        copyFenLabel = "FEN Kopyala",
        fenCopiedLabel = "FEN kopyalandı",
        invalidFenError = "Panodaki FEN geçersiz",
        eraserLabel = "Sil",
        lowConfidenceBanner = "Vurgulu karelerde tarama güveni düşük. Doğrulamak veya düzeltmek için dokunun.",
        fenErrMissingWhiteKing = "Devam etmek için bir Beyaz şah ekleyin.",
        fenErrMissingBlackKing = "Devam etmek için bir Siyah şah ekleyin.",
        fenErrMultipleWhiteKings = "Yalnızca bir Beyaz şaha izin verilir.",
        fenErrMultipleBlackKings = "Yalnızca bir Siyah şaha izin verilir.",
        fenErrPawnBackRank = "Piyonlar 1. veya 8. yatayda olamaz.",
        fenErrTooManyPawns = "Bir tarafın 8'den fazla piyonu olamaz.",
        fenErrTooManyPieces = "Bir tarafın 16'dan fazla taşı olamaz.",
        fenErrOpponentInCheck = "Hamle sırası olmayan taraf şah altında olamaz.",
        fenErrInvalidFormat = "Geçersiz tahta konumu.",
        candidateLinesTitle = "En İyi Motor Varyantları",
        analyzingPosition = "Konum analiz ediliyor…",
        noCandidateLines = "Motor varyantları bekleniyor…",
        checkmateLabel = "Şah Mat",
        stalemateLabel = "Pat",
        undoMoveLabel = "Geri",
        redoMoveLabel = "İleri",
        resetPositionLabel = "Başa Dön",
        backToMainLineLabel = "Ana varyanta dön",
        editPositionLabel = "Konumu düzenle",
        toggleBestArrowLabel = "En iyi hamle oku",
        explainPositionBtn = "Bu Konumu Açıkla",
        explainingPositionLabel = "Açıklama yazılıyor…",
        explainPositionPlaceholder = "Stockfish'in en iyi varyantlarına göre bu konumu AI'a açıklatmak için aşağıya dokunun.",
        explainPositionStaleNote = "Konum değişti — açıklamayı yenilemek için dokunun.",
        choosePromotionTitle = "Piyon Terfisi",
        queenLabel = "Vezir",
        rookLabel = "Kale",
        bishopLabel = "Fil",
        knightLabel = "At",
        manualAnalysisBtn = "Manuel Analiz",
        boardEditorChip = "Tahta Düzenleyici",
        invalidPgnOrFenHint = "Geçerli bir PGN veya FEN girin",
        rotateBoardLabel = "90° Döndür"
    ),
    vision = VisionStrings(
        analyzeSheetTitle = "Analiz Et",
        scanOptionTitle = "Tara",
        scanOptionDesc = "Tahta fotoğrafı veya 2B diyagram",
        importOptionTitle = "İçe Aktar",
        importOptionDesc = "PGN veya FEN yapıştır, ya da tahta düzenle",
        scanTitle = "Tara",
        cameraPermissionTitle = "Kamera izni gerekli",
        cameraPermissionDesc = "Satranç tahtası taramak için kamera izni verin ya da galeriden görsel seçin.",
        allowCameraBtn = "Kameraya İzin Ver",
        pickFromGalleryBtn = "Galeri",
        captureBtn = "Çek",
        useNowBtn = "Şimdi Kullan",
        scanHintUnified = "Bir satranç tahtasına veya diyagrama doğrultun",
        moveAroundBoardHint = "Tahtanın etrafında yavaşça hareket ettirin",
        tiltSlightlyHint = "Daha net açı için cihazı hafifçe eğin",
        diagramDetectedHint = "2B diyagram algılandı",
        scanningImageLabel = "Görsel okunuyor…",
        nothingDetectedError = "Satranç tahtası bulunamadı. Daha net ışık veya daha düz bir açı deneyin.",
        confirmBoardTitle = "Doğru mu?",
        confirmBoardSubtitle = "Analiz öncesi düzeltmek için kareye dokunun",
        turnOnFlashDesc = "Flaşı aç",
        turnOffFlashDesc = "Flaşı kapat"
    )
)

fun AppLanguage.strings(): AppStrings = when (this) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.TURKISH -> TurkishStrings
}

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
