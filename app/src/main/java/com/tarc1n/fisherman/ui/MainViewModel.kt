package com.tarc1n.fisherman.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tarc1n.fisherman.BuildConfig
import com.tarc1n.fisherman.ai.GeminiApiException
import com.tarc1n.fisherman.ai.GeminiClient
import com.tarc1n.fisherman.ai.GeminiModelFilter
import com.tarc1n.fisherman.chess.ChessBoard
import com.tarc1n.fisherman.chess.CoachHistoryState
import com.tarc1n.fisherman.chess.Move
import com.tarc1n.fisherman.chess.PgnParser
import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AiConnectionState
import com.tarc1n.fisherman.data.AnalysisProgress
import com.tarc1n.fisherman.data.AnalysisStage
import com.tarc1n.fisherman.data.AnalyzedGame
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.AppThemeMode
import com.tarc1n.fisherman.data.AppUpdateChecker
import com.tarc1n.fisherman.data.AppUpdateInfo
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.data.CoachingTone
import com.tarc1n.fisherman.data.EngineVariant
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.data.GameRepository
import com.tarc1n.fisherman.data.GeminiErrorKind
import com.tarc1n.fisherman.data.ModelUsageStats
import com.tarc1n.fisherman.data.PlaybackSpeed
import com.tarc1n.fisherman.data.SecureKeyStore
import com.tarc1n.fisherman.data.UsageStore
import com.tarc1n.fisherman.data.UserSettings
import com.tarc1n.fisherman.engine.DeviceBenchmarkResult
import com.tarc1n.fisherman.engine.EngineManager
import com.tarc1n.fisherman.engine.GameAnalyzer
import com.tarc1n.fisherman.engine.LiveAnalysisSnapshot
import com.tarc1n.fisherman.engine.MoveClassifier
import com.tarc1n.fisherman.engine.StockfishEngine
import com.tarc1n.fisherman.ui.i18n.strings
import com.tarc1n.fisherman.vision.UnifiedVisionPipeline
import com.tarc1n.fisherman.vision.VisionBoardResult
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab {
    HISTORY,
    SETTINGS
}

enum class AnalyzeSheetMode {
    CHOOSER,
    IMPORT,
    SCAN
}

sealed interface AppScreen {
    data object Onboarding : AppScreen
    data object Home : AppScreen
    data class Review(val gameId: String) : AppScreen
    data class BoardEditor(
        val initialFen: String = ChessBoard.STARTING_FEN,
        val lowConfidenceSquares: Set<Int> = emptySet(),
        val isFromScan: Boolean = false,
        val initialFlipped: Boolean = false
    ) : AppScreen
    data class ManualCoach(
        val initialFen: String = ChessBoard.STARTING_FEN
    ) : AppScreen
}

data class ManualCoachUiState(
    val history: CoachHistoryState = CoachHistoryState.create(ChessBoard.STARTING_FEN),
    val liveAnalysis: LiveAnalysisSnapshot? = null,
    val engineAnalyzing: Boolean = false,
    val engineError: String? = null,
    val aiExplanation: String = "",
    val aiExplaining: Boolean = false,
    val aiError: String? = null,
    val explainedFen: String? = null
)

data class KeyTestState(
    val testing: Boolean = false,
    val success: Boolean? = null,
    val message: String = ""
)

data class EngineDownloadState(
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null
)

data class MainUiState(
    val currentScreen: AppScreen = AppScreen.Home,
    val activeMainTab: MainTab = MainTab.HISTORY,
    val games: List<AnalyzedGame> = emptyList(),
    val gamesLoaded: Boolean = false,
    val liveGame: AnalyzedGame? = null,
    val settings: UserSettings = UserSettings(),
    val storedApiKey: String = "",
    val apiKeyFocusNonce: Int = 0,
    val updateSettingsFocusNonce: Int = 0,
    val progress: AnalysisProgress = AnalysisProgress(),
    val showImportSheet: Boolean = false,
    val analyzeSheetMode: AnalyzeSheetMode = AnalyzeSheetMode.CHOOSER,
    val importDraftPgn: String = "",
    val importError: String? = null,
    val keyTestState: KeyTestState = KeyTestState(),
    val benchmarkRunning: Boolean = false,
    val benchmarkResult: DeviceBenchmarkResult? = null,
    val benchmarkError: String? = null,
    val fullEngineDownloaded: Boolean = false,
    val engineDownloadState: EngineDownloadState = EngineDownloadState(),
    val visionScanning: Boolean = false,
    val visionError: String? = null,
    val availableUpdate: AppUpdateInfo? = null,
    val showDontShowAgainOnUpdate: Boolean = false,
    val modelsLoading: Boolean = false,
    val modelsError: String? = null,
    val todayUsage: List<ModelUsageStats> = emptyList(),
    val snackbarMessage: String? = null,
    val coachState: ManualCoachUiState = ManualCoachUiState()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val keyStore = SecureKeyStore(application)
    private val usageStore = UsageStore(application)
    private val repository = GameRepository(application)
    private val engineManager by lazy { EngineManager(application) }
    private val updateChecker by lazy { AppUpdateChecker() }
    private val analyzer by lazy { GameAnalyzer(application) }
    private val geminiClient by lazy { GeminiClient() }

    private var analysisJob: Job? = null
    @Volatile
    private var activeAnalysisToken: Long = 0L
    private var benchmarkJob: Job? = null
    private var engineDownloadJob: Job? = null
    @Volatile
    private var activeEngineDownloadToken: Long = 0L
    private var visionScanJob: Job? = null
    @Volatile
    private var activeVisionScanToken: Long = 0L

    private var coachEngine: StockfishEngine? = null
    private var coachEngineVariant: EngineVariant? = null
    private var coachAnalysisJob: Job? = null
    @Volatile
    private var activeCoachAnalysisToken: Long = 0L
    private var coachAiJob: Job? = null
    @Volatile
    private var activeCoachAiToken: Long = 0L

    private val initialSettings = keyStore.loadFastSettings()

    private val _uiState = MutableStateFlow(
        MainUiState(
            currentScreen = if (initialSettings.onboardingCompleted) AppScreen.Home else AppScreen.Onboarding,
            settings = initialSettings,
            todayUsage = emptyList()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.games.collect { games ->
                _uiState.update { it.copy(games = games) }
            }
        }
        viewModelScope.launch {
            repository.loadAll()
            _uiState.update { it.copy(gamesLoaded = true) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val cachedModels = GeminiModelFilter.filterCached(keyStore.loadCachedModels())
            val apiKey = keyStore.getApiKey()
            val usage = usageStore.loadTodayUsage()
            engineManager.cleanupLegacyNetworks()
            val fullDownloaded = engineManager.isFullEngineDownloaded()
            _uiState.update { state ->
                val needsFallback = state.settings.engineVariant == EngineVariant.FULL && !fullDownloaded
                val adjustedSettings = if (needsFallback) {
                    state.settings.copy(
                        engineVariant = EngineVariant.LITE,
                        engineVersionName = StockfishEngine.LITE_ENGINE_NAME,
                        engineNnueName = StockfishEngine.LITE_NNUE_NAME
                    ).also { keyStore.saveSettings(it) }
                } else {
                    state.settings
                }
                state.copy(
                    storedApiKey = state.storedApiKey.ifEmpty { apiKey },
                    todayUsage = if (state.todayUsage.isEmpty()) usage else state.todayUsage,
                    fullEngineDownloaded = fullDownloaded,
                    settings = adjustedSettings.copy(
                        hasApiKey = adjustedSettings.hasApiKey || apiKey.isNotBlank(),
                        cachedModels = adjustedSettings.cachedModels.ifEmpty { cachedModels }
                    )
                )
            }
        }
        if (initialSettings.onboardingCompleted && initialSettings.notifyAppUpdates) {
            viewModelScope.launch {
                val update = updateChecker.checkLatestRelease(BuildConfig.VERSION_NAME) ?: return@launch
                val dismissedTag = keyStore.getLastDismissedUpdateTag()
                _uiState.update { state ->
                    if (state.settings.onboardingCompleted && state.settings.notifyAppUpdates) {
                        state.copy(
                            availableUpdate = update,
                            showDontShowAgainOnUpdate = dismissedTag == update.tagName
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun getStoredApiKey(): String = _uiState.value.storedApiKey

    fun completeOnboarding() {
        keyStore.setOnboardingCompleted(true)
        _uiState.update {
            it.copy(
                settings = it.settings.copy(onboardingCompleted = true),
                currentScreen = AppScreen.Home
            )
        }
    }

    fun openOnboarding() {
        _uiState.update { it.copy(currentScreen = AppScreen.Onboarding) }
    }

    fun openAnalyzeSheet() {
        _uiState.update {
            it.copy(
                showImportSheet = true,
                analyzeSheetMode = AnalyzeSheetMode.CHOOSER,
                importError = null,
                visionError = null
            )
        }
    }

    fun openImportSheet(prefillPgn: String? = null) {
        _uiState.update {
            it.copy(
                showImportSheet = true,
                analyzeSheetMode = AnalyzeSheetMode.IMPORT,
                importDraftPgn = prefillPgn ?: it.importDraftPgn,
                importError = null,
                visionError = null
            )
        }
    }

    fun setAnalyzeSheetMode(mode: AnalyzeSheetMode) {
        _uiState.update {
            it.copy(
                analyzeSheetMode = mode,
                importError = null,
                visionError = null
            )
        }
    }

    fun dismissImportSheet() {
        cancelVisionScan()
        _uiState.update {
            it.copy(
                showImportSheet = false,
                importError = null,
                visionError = null
            )
        }
    }

    fun updateImportDraft(pgn: String) {
        _uiState.update {
            it.copy(
                importDraftPgn = pgn,
                importError = null
            )
        }
    }

    fun selectMainTab(tab: MainTab) {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.Home,
                activeMainTab = tab
            )
        }
    }

    fun openSettingsForApiKey() {
        _uiState.update {
            it.copy(
                showImportSheet = false,
                importError = null,
                currentScreen = AppScreen.Home,
                activeMainTab = MainTab.SETTINGS,
                apiKeyFocusNonce = it.apiKeyFocusNonce + 1
            )
        }
    }

    fun navigateHome() {
        selectMainTab(MainTab.HISTORY)
    }

    fun openGame(gameId: String) {
        _uiState.update { it.copy(currentScreen = AppScreen.Review(gameId)) }
    }

    fun switchModelAndRetryAi(gameId: String, newModelId: String) {
        updateGeminiModel(newModelId)
        generateAiForGame(gameId)
    }

    fun openSavedGameWithoutAi(gameId: String) {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.Review(gameId),
                progress = AnalysisProgress(stage = AnalysisStage.IDLE)
            )
        }
    }

    fun interruptForModelSwitch() {
        val current = _uiState.value.progress
        val gameId = current.savedGameId ?: return
        val settings = _uiState.value.settings
        val s = settings.language.strings()
        activeAnalysisToken++
        analysisJob?.cancel()
        analysisJob = null
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.Review(gameId),
                progress = AnalysisProgress(
                    stage = AnalysisStage.AI_RECOVERABLE_ERROR,
                    statusMessage = s.switchModelTitle,
                    errorMessage = s.switchModelSubtitle,
                    errorKind = GeminiErrorKind.USER_SWITCH,
                    failedModelId = settings.geminiModel,
                    savedGameId = gameId
                )
            )
        }
    }

    fun deleteGame(gameId: String) {
        val s = _uiState.value.settings.language.strings()
        viewModelScope.launch {
            repository.deleteGame(gameId)
            _uiState.update { state ->
                val nextScreen = if (state.currentScreen is AppScreen.Review && state.currentScreen.gameId == gameId) {
                    AppScreen.Home
                } else state.currentScreen
                state.copy(currentScreen = nextScreen, snackbarMessage = s.gameDeleted)
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun updateLanguage(language: AppLanguage) {
        val updated = _uiState.value.settings.copy(language = language)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun saveApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        _uiState.update {
            it.copy(
                storedApiKey = trimmed,
                settings = it.settings.copy(hasApiKey = trimmed.isNotBlank()),
                keyTestState = KeyTestState()
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            keyStore.saveApiKey(trimmed)
        }
        if (trimmed.isNotBlank()) {
            fetchModels(trimmed)
        }
    }

    fun updateGeminiModel(model: String) {
        val updated = _uiState.value.settings.copy(geminiModel = model.trim())
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated, keyTestState = KeyTestState()) }
    }

    fun updateStockfishDepth(depth: Int) {
        val updated = _uiState.value.settings.copy(
            stockfishDepth = depth.coerceIn(10, 22),
            useCustomEngine = true
        )
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateEvaluationMode(mode: EvaluationMode) {
        val updated = _uiState.value.settings.copy(
            evaluationMode = mode,
            useCustomEngine = true
        )
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun useRecommendedEngine() {
        val current = _uiState.value.settings
        val updated = current.copy(
            useCustomEngine = false,
            evaluationMode = EvaluationMode.DYNAMIC,
            stockfishDepth = current.recommendedDepth ?: current.stockfishDepth
        )
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
        if (current.recommendedDepth == null) {
            runDeviceBenchmark()
        }
    }

    fun setUseCustomEngine(custom: Boolean) {
        if (!custom) {
            useRecommendedEngine()
        } else {
            val updated = _uiState.value.settings.copy(useCustomEngine = true)
            keyStore.saveSettings(updated)
            _uiState.update { it.copy(settings = updated) }
        }
    }

    fun updateBoardTheme(theme: BoardThemeId) {
        val updated = _uiState.value.settings.copy(boardTheme = theme)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateCoachingTone(tone: CoachingTone) {
        val updated = _uiState.value.settings.copy(coachingTone = tone)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateAccuracyFlavor(flavor: AccuracyFlavor) {
        val updated = _uiState.value.settings.copy(accuracyFlavor = flavor)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateDynamicPlayback(enabled: Boolean) {
        val updated = _uiState.value.settings.copy(dynamicPlayback = enabled)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updatePlaybackSpeed(speed: PlaybackSpeed) {
        val updated = _uiState.value.settings.copy(playbackSpeed = speed)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateBoardAnimationMode(mode: BoardAnimationMode) {
        val updated = _uiState.value.settings.copy(boardAnimationMode = mode)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateAppTheme(theme: AppThemeMode) {
        val updated = _uiState.value.settings.copy(appTheme = theme)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateNotifyAppUpdates(enabled: Boolean) {
        val updated = _uiState.value.settings.copy(notifyAppUpdates = enabled)
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun dismissUpdateSheet() {
        val info = _uiState.value.availableUpdate
        if (info != null) {
            keyStore.markUpdateTagDismissed(info.tagName)
        }
        _uiState.update { it.copy(availableUpdate = null) }
    }

    fun openSettingsForUpdates() {
        val info = _uiState.value.availableUpdate
        if (info != null) {
            keyStore.markUpdateTagDismissed(info.tagName)
        }
        _uiState.update {
            it.copy(
                availableUpdate = null,
                showImportSheet = false,
                currentScreen = AppScreen.Home,
                activeMainTab = MainTab.SETTINGS,
                updateSettingsFocusNonce = it.updateSettingsFocusNonce + 1
            )
        }
    }

    fun selectEngineVariant(variant: EngineVariant) {
        if (variant == EngineVariant.FULL && !_uiState.value.fullEngineDownloaded) {
            downloadFullEngine()
            return
        }
        val engineName = if (variant == EngineVariant.FULL) {
            StockfishEngine.FULL_ENGINE_NAME
        } else {
            StockfishEngine.LITE_ENGINE_NAME
        }
        val nnueName = if (variant == EngineVariant.FULL) {
            StockfishEngine.FULL_NNUE_NAME
        } else {
            StockfishEngine.LITE_NNUE_NAME
        }
        val updated = _uiState.value.settings.copy(
            engineVariant = variant,
            engineVersionName = engineName,
            engineNnueName = nnueName
        )
        keyStore.saveSettings(updated)
        keyStore.saveEngineInfo(engineName, nnueName)
        _uiState.update {
            it.copy(
                settings = updated,
                engineDownloadState = it.engineDownloadState.copy(error = null)
            )
        }
    }

    fun downloadFullEngine() {
        if (_uiState.value.engineDownloadState.downloading) return
        engineDownloadJob?.cancel()
        val token = ++activeEngineDownloadToken
        _uiState.update {
            it.copy(
                engineDownloadState = EngineDownloadState(downloading = true)
            )
        }
        engineDownloadJob = viewModelScope.launch {
            val result = engineManager.downloadFullEngine { downloaded, total ->
                if (token != activeEngineDownloadToken) return@downloadFullEngine
                _uiState.update {
                    it.copy(
                        engineDownloadState = EngineDownloadState(
                            downloading = true,
                            downloadedBytes = downloaded,
                            totalBytes = total
                        )
                    )
                }
            }
            if (token != activeEngineDownloadToken) return@launch
            result.fold(
                onSuccess = {
                    val updated = _uiState.value.settings.copy(
                        engineVariant = EngineVariant.FULL,
                        engineVersionName = StockfishEngine.FULL_ENGINE_NAME,
                        engineNnueName = StockfishEngine.FULL_NNUE_NAME
                    )
                    keyStore.saveSettings(updated)
                    keyStore.saveEngineInfo(
                        StockfishEngine.FULL_ENGINE_NAME,
                        StockfishEngine.FULL_NNUE_NAME
                    )
                    _uiState.update {
                        it.copy(
                            fullEngineDownloaded = true,
                            engineDownloadState = EngineDownloadState(),
                            settings = updated
                        )
                    }
                },
                onFailure = { err ->
                    val s = _uiState.value.settings.language.strings()
                    _uiState.update {
                        it.copy(
                            engineDownloadState = EngineDownloadState(
                                downloading = false,
                                error = err.message ?: s.engineDownloadFailed
                            )
                        )
                    }
                }
            )
        }
    }

    fun cancelEngineDownload() {
        activeEngineDownloadToken++
        engineManager.cancelActiveDownload()
        engineDownloadJob?.cancel()
        engineDownloadJob = null
        _uiState.update { it.copy(engineDownloadState = EngineDownloadState()) }
    }

    fun deleteFullEngine() {
        cancelEngineDownload()
        viewModelScope.launch(Dispatchers.IO) {
            engineManager.deleteFullEngine()
            _uiState.update { state ->
                val updated = if (state.settings.engineVariant == EngineVariant.FULL) {
                    state.settings.copy(
                        engineVariant = EngineVariant.LITE,
                        engineVersionName = StockfishEngine.LITE_ENGINE_NAME,
                        engineNnueName = StockfishEngine.LITE_NNUE_NAME
                    ).also {
                        keyStore.saveSettings(it)
                        keyStore.saveEngineInfo(
                            StockfishEngine.LITE_ENGINE_NAME,
                            StockfishEngine.LITE_NNUE_NAME
                        )
                    }
                } else {
                    state.settings
                }
                state.copy(
                    fullEngineDownloaded = false,
                    engineDownloadState = EngineDownloadState(),
                    settings = updated
                )
            }
        }
    }

    fun runDeviceBenchmark() {
        if (_uiState.value.benchmarkRunning) return
        benchmarkJob?.cancel()
        val variant = _uiState.value.settings.engineVariant
        _uiState.update {
            it.copy(
                benchmarkRunning = true,
                benchmarkError = null
            )
        }
        benchmarkJob = viewModelScope.launch {
            runCatching {
                StockfishEngine(getApplication(), variant).runDeviceBenchmark()
            }.fold(
                onSuccess = { res ->
                    keyStore.saveBenchmark(res.recommendedDepth, res.nps)
                    keyStore.saveEngineInfo(res.engineName, res.nnueNetwork)
                    val current = _uiState.value.settings
                    val updatedSettings = if (!current.useCustomEngine) {
                        current.copy(
                            recommendedDepth = res.recommendedDepth,
                            benchmarkNps = res.nps,
                            engineVersionName = res.engineName,
                            engineNnueName = res.nnueNetwork,
                            stockfishDepth = res.recommendedDepth,
                            evaluationMode = EvaluationMode.DYNAMIC
                        ).also { keyStore.saveSettings(it) }
                    } else {
                        current.copy(
                            recommendedDepth = res.recommendedDepth,
                            benchmarkNps = res.nps,
                            engineVersionName = res.engineName,
                            engineNnueName = res.nnueNetwork
                        )
                    }
                    _uiState.update {
                        it.copy(
                            benchmarkRunning = false,
                            benchmarkResult = res,
                            benchmarkError = null,
                            settings = updatedSettings
                        )
                    }
                },
                onFailure = { err ->
                    val s = _uiState.value.settings.language.strings()
                    _uiState.update {
                        it.copy(
                            benchmarkRunning = false,
                            benchmarkError = err.message ?: s.speedTestFailed
                        )
                    }
                }
            )
        }
    }

    fun fetchModels(candidateKey: String? = null) {
        viewModelScope.launch {
            val keyToUse = candidateKey?.trim()?.ifEmpty { null }
                ?: _uiState.value.storedApiKey.ifBlank {
                    withContext(Dispatchers.IO) { keyStore.getApiKey() }
                }
            if (keyToUse.isBlank()) {
                val s = _uiState.value.settings.language.strings()
                _uiState.update {
                    it.copy(
                        modelsLoading = false,
                        modelsError = s.addApiKeyFirst
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(modelsLoading = true, modelsError = null) }
            geminiClient.fetchAvailableModels(keyToUse).fold(
                onSuccess = { models ->
                    withContext(Dispatchers.IO) {
                        keyStore.saveCachedModels(models)
                    }
                    val current = _uiState.value.settings
                    val chosen = if (models.any { it.id == current.geminiModel }) {
                        current.geminiModel
                    } else {
                        GeminiModelFilter.pickDefaultModel(models) ?: current.geminiModel
                    }
                    val updated = current.copy(geminiModel = chosen, cachedModels = models)
                    keyStore.saveSettings(updated)
                    _uiState.update {
                        it.copy(
                            modelsLoading = false,
                            modelsError = null,
                            settings = updated
                        )
                    }
                },
                onFailure = { err ->
                    val s = _uiState.value.settings.language.strings()
                    _uiState.update {
                        it.copy(
                            modelsLoading = false,
                            modelsError = err.message ?: s.couldNotLoadModels
                        )
                    }
                }
            )
        }
    }

    fun verifyKeyAndLoadModels(candidateKey: String) {
        val trimmed = candidateKey.trim()
        if (trimmed.isEmpty()) {
            val s = _uiState.value.settings.language.strings()
            _uiState.update {
                it.copy(
                    keyTestState = KeyTestState(
                        testing = false,
                        success = false,
                        message = s.addApiKeyFirst
                    )
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                keyTestState = KeyTestState(testing = true),
                modelsLoading = true,
                modelsError = null
            )
        }
        viewModelScope.launch {
            val modelsRes = geminiClient.fetchAvailableModels(trimmed)
            modelsRes.fold(
                onSuccess = { models ->
                    withContext(Dispatchers.IO) {
                        keyStore.saveApiKey(trimmed)
                        keyStore.saveCachedModels(models)
                    }
                    val current = _uiState.value.settings
                    val chosen = if (models.any { it.id == current.geminiModel }) {
                        current.geminiModel
                    } else {
                        GeminiModelFilter.pickDefaultModel(models) ?: current.geminiModel
                    }
                    val updated = current.copy(
                        geminiModel = chosen,
                        hasApiKey = true,
                        cachedModels = models
                    )
                    keyStore.saveSettings(updated)
                    val s = updated.language.strings()
                    _uiState.update {
                        it.copy(
                            storedApiKey = trimmed,
                            settings = updated,
                            modelsLoading = false,
                            modelsError = null,
                            keyTestState = KeyTestState(
                                testing = false,
                                success = true,
                                message = s.connectedLoadedModels(models.size)
                            )
                        )
                    }
                },
                onFailure = { err ->
                    val s = _uiState.value.settings.language.strings()
                    _uiState.update {
                        it.copy(
                            modelsLoading = false,
                            modelsError = err.message ?: s.couldNotLoadModels,
                            keyTestState = KeyTestState(
                                testing = false,
                                success = false,
                                message = err.message ?: s.verificationFailed
                            )
                        )
                    }
                }
            )
        }
    }

    fun testApiKey(candidateKey: String, model: String) {
        val trimmedCandidate = candidateKey.trim()
        val modelToTest = model.trim().ifEmpty { _uiState.value.settings.geminiModel }
        _uiState.update { it.copy(keyTestState = KeyTestState(testing = true)) }
        viewModelScope.launch {
            val keyToTest = trimmedCandidate.ifEmpty {
                _uiState.value.storedApiKey.ifBlank {
                    withContext(Dispatchers.IO) { keyStore.getApiKey() }
                }
            }
            val result = geminiClient.testKey(keyToTest, modelToTest)
            result.fold(
                onSuccess = { reply ->
                    if (trimmedCandidate.isNotBlank()) {
                        withContext(Dispatchers.IO) { keyStore.saveApiKey(trimmedCandidate) }
                    }
                    val updated = _uiState.value.settings.copy(
                        geminiModel = modelToTest,
                        hasApiKey = keyToTest.isNotBlank()
                    )
                    keyStore.saveSettings(updated)
                    _uiState.update {
                        it.copy(
                            storedApiKey = if (trimmedCandidate.isNotBlank()) trimmedCandidate else it.storedApiKey,
                            settings = updated,
                            keyTestState = KeyTestState(
                                testing = false,
                                success = true,
                                message = "Connected ($modelToTest): $reply"
                            )
                        )
                    }
                    fetchModels(keyToTest)
                },
                onFailure = { err ->
                    val s = _uiState.value.settings.language.strings()
                    _uiState.update {
                        it.copy(
                            keyTestState = KeyTestState(
                                testing = false,
                                success = false,
                                message = err.message ?: s.connectionFailed
                            )
                        )
                    }
                }
            )
        }
    }

    fun startAnalysis(
        rawPgn: String,
        depth: Int,
        evaluationMode: EvaluationMode = EvaluationMode.STATIC,
        includeAi: Boolean,
        useCustomEngine: Boolean = _uiState.value.settings.useCustomEngine
    ) {
        val trimmedPgn = rawPgn.trim()
        val s = _uiState.value.settings.language.strings()
        val parsed = try {
            PgnParser.parse(trimmedPgn)
        } catch (e: IllegalArgumentException) {
            _uiState.update { it.copy(importError = e.message ?: s.invalidPgn) }
            return
        }

        val settings = _uiState.value.settings.copy(
            stockfishDepth = depth.coerceIn(10, 22),
            evaluationMode = evaluationMode,
            useCustomEngine = useCustomEngine
        )
        keyStore.saveSettings(settings)

        val gameId = UUID.randomUUID().toString()
        val white = parsed.headers["White"]?.takeIf { it.isNotBlank() } ?: "White"
        val black = parsed.headers["Black"]?.takeIf { it.isNotBlank() } ?: "Black"
        val opening = parsed.headers["Opening"]?.takeIf { it.isNotBlank() }
            ?: parsed.headers["ECO"]?.takeIf { it.isNotBlank() }?.let { "ECO $it" }
            ?: "Chess Game"

        val liveShell = AnalyzedGame(
            id = gameId,
            title = "$white vs $black",
            whitePlayer = white,
            blackPlayer = black,
            event = parsed.headers["Event"]?.takeIf { it.isNotBlank() && it != "?" } ?: "Imported Game",
            date = parsed.headers["Date"]?.takeIf { it.isNotBlank() && it != "????.??.??" } ?: "",
            result = parsed.result,
            opening = opening,
            initialFen = parsed.initialFen,
            rawPgn = trimmedPgn,
            stockfishDepth = depth,
            evaluationMode = evaluationMode,
            whiteAccuracy = 0.0,
            blackAccuracy = 0.0,
            moves = emptyList()
        )

        val token = ++activeAnalysisToken
        analysisJob?.cancel()
        _uiState.update {
            it.copy(
                settings = settings,
                showImportSheet = false,
                importError = null,
                liveGame = liveShell,
                currentScreen = AppScreen.Review(gameId),
                progress = AnalysisProgress(
                    stage = AnalysisStage.RUNNING_STOCKFISH,
                    totalPlies = parsed.plies.size,
                    statusMessage = s.startingEngine,
                    engineDepth = depth,
                    evaluationMode = evaluationMode,
                    savedGameId = gameId
                )
            )
        }

        analysisJob = viewModelScope.launch {
            try {
                val liveMoves = ArrayList<AnalyzedMove>(parsed.plies.size)
                var analyzed = analyzer.analyze(
                    parsedPgn = parsed,
                    rawPgn = trimmedPgn,
                    depth = depth,
                    evaluationMode = evaluationMode,
                    accuracyFlavor = settings.accuracyFlavor,
                    engineVariant = settings.engineVariant,
                    gameId = gameId,
                    onProgress = { prog ->
                        if (token != activeAnalysisToken) return@analyze
                        _uiState.update { it.copy(progress = prog.copy(savedGameId = gameId)) }
                    },
                    onMoveAnalyzed = { newMove, prog ->
                        if (token != activeAnalysisToken) return@analyze
                        liveMoves.add(newMove)
                        val wAcc = MoveClassifier.computePlayerAccuracy(
                            liveMoves,
                            forWhite = true,
                            flavor = settings.accuracyFlavor
                        )
                        val bAcc = MoveClassifier.computePlayerAccuracy(
                            liveMoves,
                            forWhite = false,
                            flavor = settings.accuracyFlavor
                        )
                        val snapshot = liveMoves.toList()
                        _uiState.update { state ->
                            state.copy(
                                progress = prog,
                                liveGame = state.liveGame?.copy(
                                    moves = snapshot,
                                    whiteAccuracy = wAcc,
                                    blackAccuracy = bAcc
                                )
                            )
                        }
                    }
                )

                if (token != activeAnalysisToken) return@launch
                keyStore.saveEngineInfo(analyzed.engineName, analyzed.nnueNetwork)
                // Save Stockfish-verified analysis immediately so it's never lost if AI hits quota.
                repository.saveGame(analyzed)
                if (token != activeAnalysisToken) return@launch
                _uiState.update {
                    it.copy(
                        liveGame = null,
                        settings = it.settings.copy(
                            engineVersionName = analyzed.engineName,
                            engineNnueName = analyzed.nnueNetwork
                        )
                    )
                }

                var notice: String? = null
                val apiKey = _uiState.value.storedApiKey.ifBlank {
                    withContext(Dispatchers.IO) { keyStore.getApiKey() }
                }
                if (token != activeAnalysisToken) return@launch
                if (includeAi && apiKey.isNotBlank()) {
                    val outcome = runAiCommentaryForGame(
                        game = analyzed,
                        apiKey = apiKey,
                        settings = settings,
                        token = token
                    )
                    if (token != activeAnalysisToken) return@launch
                    if (outcome != null) {
                        analyzed = outcome.first
                        notice = outcome.second
                        repository.saveGame(analyzed)
                    } else {
                        // Recoverable AI error keeps the inline model switcher visible on Review.
                        return@launch
                    }
                } else if (includeAi && apiKey.isBlank()) {
                    notice = s.analysisSavedAddKey
                }

                if (token != activeAnalysisToken) return@launch
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Review(analyzed.id),
                        liveGame = null,
                        progress = AnalysisProgress(stage = AnalysisStage.DONE),
                        snackbarMessage = notice
                    )
                }
            } catch (_: CancellationException) {
                if (token != activeAnalysisToken) return@launch
                val hadSaved = repository.findById(gameId) != null
                _uiState.update {
                    it.copy(
                        liveGame = null,
                        currentScreen = if (hadSaved) AppScreen.Review(gameId) else AppScreen.Home,
                        progress = AnalysisProgress(stage = AnalysisStage.IDLE),
                        snackbarMessage = s.analysisCancelled
                    )
                }
            } catch (e: Exception) {
                if (token != activeAnalysisToken) return@launch
                _uiState.update {
                    it.copy(
                        progress = AnalysisProgress(
                            stage = AnalysisStage.ERROR,
                            statusMessage = s.analysisFailed,
                            errorMessage = e.message ?: s.unexpectedError,
                            savedGameId = gameId
                        )
                    )
                }
            }
        }
    }

    fun generateAiForGame(gameId: String) {
        val game = repository.findById(gameId) ?: return
        val settings = _uiState.value.settings
        val s = settings.language.strings()
        val token = ++activeAnalysisToken
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            val apiKey = _uiState.value.storedApiKey.ifBlank {
                withContext(Dispatchers.IO) { keyStore.getApiKey() }
            }
            if (token != activeAnalysisToken) return@launch
            if (apiKey.isBlank()) {
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Home,
                        activeMainTab = MainTab.SETTINGS,
                        snackbarMessage = s.addApiKeyFirst
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.Review(game.id),
                    progress = AnalysisProgress(
                        stage = AnalysisStage.GENERATING_COMMENTARY,
                        currentPly = game.moves.size,
                        totalPlies = game.moves.size,
                        aiTotalMoves = game.moves.size,
                        aiConnectionState = AiConnectionState.CONNECTING,
                        aiRetryAttempt = 0,
                        aiRetryMax = 0,
                        statusMessage = s.sendingGameToCoach,
                        aiStatusDetail = s.sharingMovesWithCoach(game.moves.size),
                        savedGameId = game.id
                    )
                )
            }
            try {
                val outcome = runAiCommentaryForGame(
                    game = game,
                    apiKey = apiKey,
                    settings = settings,
                    token = token
                )
                if (token != activeAnalysisToken) return@launch
                if (outcome != null) {
                    val (updated, notice) = outcome
                    repository.saveGame(updated)
                    if (token != activeAnalysisToken) return@launch
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.Review(updated.id),
                            progress = AnalysisProgress(stage = AnalysisStage.DONE),
                            snackbarMessage = notice
                        )
                    }
                }
            } catch (_: CancellationException) {
                if (token != activeAnalysisToken) return@launch
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Review(game.id),
                        progress = AnalysisProgress(stage = AnalysisStage.IDLE),
                        snackbarMessage = s.analysisCancelled
                    )
                }
            }
        }
    }

    /**
     * Streams AI commentary with live per-move progress and local usage recording.
     * Returns `null` when a recoverable AI error (quota / overloaded / model not found / auth)
     * moves the UI into `AI_RECOVERABLE_ERROR` with the in-page model switcher.
     */
    private suspend fun runAiCommentaryForGame(
        game: AnalyzedGame,
        apiKey: String,
        settings: UserSettings,
        token: Long
    ): Pair<AnalyzedGame, String?>? {
        val s = settings.language.strings()
        val totalMoves = game.moves.size

        if (token != activeAnalysisToken) return null
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.Review(game.id),
                progress = AnalysisProgress(
                    stage = AnalysisStage.GENERATING_COMMENTARY,
                    currentPly = totalMoves,
                    totalPlies = totalMoves,
                    aiCompletedMoves = 0,
                    aiTotalMoves = totalMoves,
                    currentMoveLabel = "",
                    aiStreamPreview = "",
                    aiIsThinking = false,
                    aiConnectionState = AiConnectionState.CONNECTING,
                    aiRetryAttempt = 0,
                    aiRetryMax = 0,
                    aiStatusDetail = s.sharingMovesWithCoach(totalMoves),
                    statusMessage = s.sendingGameToCoach,
                    savedGameId = game.id
                )
            )
        }

        val result = geminiClient.generateCommentary(
            apiKey = apiKey,
            model = settings.geminiModel,
            game = game,
            tone = settings.coachingTone,
            language = settings.language,
            onRetryEvent = { event ->
                if (token != activeAnalysisToken) return@generateCommentary
                val friendlyMsg = if (event.delaySeconds != null) {
                    when (event.kind) {
                        GeminiErrorKind.MODEL_OVERLOADED ->
                            s.retryWaitingBusy(event.delaySeconds, event.attempt, event.maxAttempts)
                        GeminiErrorKind.QUOTA_EXCEEDED ->
                            s.retryWaitingRateLimit(event.delaySeconds, event.attempt, event.maxAttempts)
                        else ->
                            s.retryWaitingNetwork(event.delaySeconds, event.attempt, event.maxAttempts)
                    }
                } else {
                    s.retryingAttempt(event.attempt, event.maxAttempts)
                }
                _uiState.update { state ->
                    if (token != activeAnalysisToken) state
                    else state.copy(
                        progress = state.progress.copy(
                            statusMessage = friendlyMsg,
                            aiStatusDetail = friendlyMsg,
                            aiIsThinking = event.delaySeconds == null,
                            aiConnectionState = AiConnectionState.RETRYING,
                            aiRetryAttempt = event.attempt,
                            aiRetryMax = event.maxAttempts
                        )
                    )
                }
            },
            onStreamProgress = { snap ->
                if (token != activeAnalysisToken) return@generateCommentary
                if (snap.isThinking) {
                    _uiState.update { state ->
                        if (token != activeAnalysisToken) state
                        else state.copy(
                            progress = state.progress.copy(
                                aiIsThinking = true,
                                aiConnectionState = AiConnectionState.THINKING,
                                aiRetryAttempt = 0,
                                aiRetryMax = 0,
                                statusMessage = s.coachThinkingTitle,
                                currentMoveLabel = s.coachThinkingTitle
                            )
                        )
                    }
                } else {
                    val moveLabel = snap.activeMovePly
                        ?.let { ply -> game.moves.getOrNull(ply - 1)?.moveLabel() }
                        ?: if (snap.summaryStarted) s.gameSummary else s.coachNotesLabel
                    val statusMsg = if (!snap.summaryDone && snap.activeMovePly == null) {
                        s.writingSummary
                    } else {
                        s.streamingMoveProgress(snap.completedMoves, totalMoves)
                    }
                    _uiState.update { state ->
                        if (token != activeAnalysisToken) state
                        else state.copy(
                            progress = state.progress.copy(
                                aiIsThinking = false,
                                aiConnectionState = AiConnectionState.STREAMING,
                                aiRetryAttempt = 0,
                                aiRetryMax = 0,
                                aiCompletedMoves = snap.completedMoves,
                                aiTotalMoves = totalMoves,
                                currentMoveLabel = moveLabel,
                                aiStreamPreview = snap.latestSnippet,
                                aiStatusDetail = "",
                                statusMessage = statusMsg
                            )
                        )
                    }
                }
            }
        )

        if (token != activeAnalysisToken) return null
        return result.fold(
            onSuccess = { parsedDump ->
                usageStore.recordSuccess(
                    modelId = settings.geminiModel,
                    promptTokens = parsedDump.promptTokens,
                    outputTokens = parsedDump.outputTokens
                )
                val mergedMoves = game.moves.map { m ->
                    m.copy(aiCommentary = parsedDump.moveComments[m.ply].orEmpty())
                }
                val updated = game.copy(
                    moves = mergedMoves,
                    aiSummary = parsedDump.summary,
                    aiRawDump = parsedDump.rawDump,
                    aiModel = settings.geminiModel
                )
                val notice = s.commentaryUpdated(parsedDump.moveComments.size, mergedMoves.size)
                _uiState.update { it.copy(todayUsage = usageStore.loadTodayUsage()) }
                updated to notice
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                val failure = (err as? GeminiApiException)?.failure
                val kind = failure?.kind ?: GeminiErrorKind.NETWORK_OR_OTHER
                if (kind == GeminiErrorKind.QUOTA_EXCEEDED) {
                    usageStore.recordQuotaHit(settings.geminiModel)
                }
                _uiState.update {
                    it.copy(
                        todayUsage = usageStore.loadTodayUsage(),
                        currentScreen = AppScreen.Review(game.id),
                        progress = AnalysisProgress(
                            stage = AnalysisStage.AI_RECOVERABLE_ERROR,
                            statusMessage = failure?.message ?: (err.message ?: s.unexpectedError),
                            errorMessage = failure?.message ?: (err.message ?: s.unexpectedError),
                            errorKind = kind,
                            failedModelId = settings.geminiModel,
                            retryHintSeconds = failure?.retryAfterSeconds,
                            savedGameId = game.id
                        )
                    )
                }
                null
            }
        )
    }

    fun cancelAnalysis() {
        val current = _uiState.value
        val savedId = current.progress.savedGameId
        val wasStageOne = current.liveGame != null
        val s = current.settings.language.strings()
        activeAnalysisToken++
        analysisJob?.cancel()
        analysisJob = null
        _uiState.update {
            it.copy(
                liveGame = null,
                currentScreen = if (!wasStageOne && savedId != null) {
                    AppScreen.Review(savedId)
                } else {
                    AppScreen.Home
                },
                progress = AnalysisProgress(stage = AnalysisStage.IDLE),
                snackbarMessage = s.analysisCancelled
            )
        }
    }

    // ---- Board Editor & Manual Analysis Mode ----

    fun openBoardEditor(
        initialFen: String = ChessBoard.STARTING_FEN,
        lowConfidenceSquares: Set<Int> = emptySet(),
        isFromScan: Boolean = false,
        initialFlipped: Boolean = false
    ) {
        stopCoachSession()
        _uiState.update {
            it.copy(
                showImportSheet = false,
                visionScanning = false,
                visionError = null,
                currentScreen = AppScreen.BoardEditor(
                    initialFen = initialFen,
                    lowConfidenceSquares = lowConfidenceSquares,
                    isFromScan = isFromScan,
                    initialFlipped = initialFlipped
                )
            )
        }
    }

    // ---- Phase 2: Offline On-Device Board Scanning ----

    fun onBoardScanned(result: VisionBoardResult) {
        openBoardEditor(
            initialFen = result.fen,
            lowConfidenceSquares = result.lowConfidenceSquares,
            isFromScan = true,
            initialFlipped = result.scannedFromBlackPov
        )
    }

    fun clearVisionError() {
        _uiState.update { it.copy(visionError = null) }
    }

    fun cancelVisionScan() {
        activeVisionScanToken++
        visionScanJob?.cancel()
        visionScanJob = null
        _uiState.update { it.copy(visionScanning = false) }
    }

    fun analyzeImageUri(uri: Uri) {
        val s = _uiState.value.settings.language.strings()
        visionScanJob?.cancel()
        val token = ++activeVisionScanToken
        _uiState.update {
            it.copy(
                showImportSheet = true,
                analyzeSheetMode = AnalyzeSheetMode.SCAN,
                visionScanning = true,
                visionError = null
            )
        }
        visionScanJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val bmp = decodeBitmapFromUri(uri, maxSide = 1280) ?: return@withContext null
                    try {
                        UnifiedVisionPipeline(getApplication()).use { pipe ->
                            pipe.analyzeSingleImage(bmp)
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
                if (token != activeVisionScanToken) return@launch
                if (result != null) {
                    onBoardScanned(result)
                } else {
                    _uiState.update {
                        it.copy(
                            visionScanning = false,
                            visionError = s.vision.nothingDetectedError
                        )
                    }
                }
            } catch (ce: CancellationException) {
                if (token == activeVisionScanToken) {
                    _uiState.update { it.copy(visionScanning = false) }
                }
                throw ce
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "Board vision scan failed", e)
                if (token == activeVisionScanToken) {
                    _uiState.update {
                        it.copy(
                            visionScanning = false,
                            visionError = s.vision.nothingDetectedError
                        )
                    }
                }
            }
        }
    }

    fun analyzeCapturedBitmap(bitmap: Bitmap) {
        val s = _uiState.value.settings.language.strings()
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        visionScanJob?.cancel()
        val token = ++activeVisionScanToken
        _uiState.update {
            it.copy(
                showImportSheet = true,
                analyzeSheetMode = AnalyzeSheetMode.SCAN,
                visionScanning = true,
                visionError = null
            )
        }
        visionScanJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    try {
                        UnifiedVisionPipeline(getApplication()).use { pipe ->
                            pipe.analyzeSingleImage(copy)
                        }
                    } finally {
                        copy.recycle()
                    }
                }
                if (token != activeVisionScanToken) return@launch
                if (result != null) {
                    onBoardScanned(result)
                } else {
                    _uiState.update {
                        it.copy(
                            visionScanning = false,
                            visionError = s.vision.nothingDetectedError
                        )
                    }
                }
            } catch (ce: CancellationException) {
                if (token == activeVisionScanToken) {
                    _uiState.update { it.copy(visionScanning = false) }
                }
                throw ce
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "Board vision scan failed", e)
                if (token == activeVisionScanToken) {
                    _uiState.update {
                        it.copy(
                            visionScanning = false,
                            visionError = s.vision.nothingDetectedError
                        )
                    }
                }
            }
        }
    }

    fun handleSharedImageUri(uri: Uri) {
        analyzeImageUri(uri)
    }

    private fun decodeBitmapFromUri(uri: Uri, maxSide: Int): Bitmap? {
        val resolver = getApplication<Application>().contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null
        val curMax = maxOf(raw.width, raw.height)
        return if (curMax > maxSide) {
            val scale = maxSide.toFloat() / curMax.toFloat()
            val nw = (raw.width * scale).toInt().coerceAtLeast(1)
            val nh = (raw.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(raw, nw, nh, true).also {
                if (it !== raw) raw.recycle()
            }
        } else raw
    }

    fun openManualCoach(initialFen: String = ChessBoard.STARTING_FEN) {
        val cleanFen = ChessBoard.parseFlexibleFen(initialFen)?.toFen() ?: ChessBoard.STARTING_FEN
        cancelCoachAiExplanation()
        val history = CoachHistoryState.create(cleanFen)
        _uiState.update {
            it.copy(
                showImportSheet = false,
                currentScreen = AppScreen.ManualCoach(cleanFen),
                coachState = ManualCoachUiState(history = history)
            )
        }
        startCoachAnalysisForCurrentNode()
    }

    fun openManualCoachFromImport(
        fen: String,
        depth: Int,
        evaluationMode: EvaluationMode,
        useCustomEngine: Boolean
    ) {
        val current = _uiState.value.settings
        val updated = current.copy(
            stockfishDepth = depth.coerceIn(10, 22),
            evaluationMode = evaluationMode,
            useCustomEngine = useCustomEngine
        )
        keyStore.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
        openManualCoach(fen)
    }

    fun exitManualCoach() {
        stopCoachSession()
        _uiState.update { it.copy(currentScreen = AppScreen.Home) }
    }

    fun playCoachMove(move: Move) {
        val current = _uiState.value.coachState.history
        val next = current.playMove(move)
        if (next.currentNodeId == current.currentNodeId) return
        applyCoachHistoryUpdate(next)
    }

    fun playCoachUciMove(uci: String) {
        val currFen = _uiState.value.coachState.history.currentNode.fen
        val move = ChessBoard.fromFen(currFen).parseUci(uci) ?: return
        playCoachMove(move)
    }

    fun undoCoachMove() {
        val current = _uiState.value.coachState.history
        val next = current.stepBack()
        if (next.currentNodeId == current.currentNodeId) return
        applyCoachHistoryUpdate(next)
    }

    fun redoCoachMove() {
        val current = _uiState.value.coachState.history
        val next = current.stepForward()
        if (next.currentNodeId == current.currentNodeId) return
        applyCoachHistoryUpdate(next)
    }

    fun resetCoachPosition() {
        val current = _uiState.value.coachState.history
        val next = current.resetToRoot()
        if (next.currentNodeId == current.currentNodeId) return
        applyCoachHistoryUpdate(next)
    }

    fun jumpToCoachNode(nodeId: Int) {
        val current = _uiState.value.coachState.history
        val next = current.jumpToNode(nodeId)
        if (next.currentNodeId == current.currentNodeId) return
        applyCoachHistoryUpdate(next)
    }

    fun returnCoachToMainLine() {
        val current = _uiState.value.coachState.history
        val next = current.returnToMainLine()
        if (next.currentNodeId == current.currentNodeId) return
        applyCoachHistoryUpdate(next)
    }

    private fun applyCoachHistoryUpdate(next: CoachHistoryState) {
        cancelCoachAiExplanation()
        _uiState.update { state ->
            state.copy(
                coachState = state.coachState.copy(
                    history = next,
                    aiError = null
                )
            )
        }
        startCoachAnalysisForCurrentNode()
    }

    private fun startCoachAnalysisForCurrentNode() {
        val state = _uiState.value
        val fen = state.coachState.history.currentNode.fen
        val variant = state.settings.engineVariant
        val maxDepth = state.settings.stockfishDepth.coerceIn(10, 20)
        val token = ++activeCoachAnalysisToken

        coachEngine?.sendStopImmediate()
        coachAnalysisJob?.cancel()
        _uiState.update {
            it.copy(
                coachState = it.coachState.copy(
                    engineAnalyzing = true,
                    engineError = null
                )
            )
        }

        coachAnalysisJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val engine = ensureCoachEngine(variant)
                engine.analyzeFenMultiPv(
                    fen = fen,
                    multiPv = 3,
                    maxDepth = maxDepth,
                    onUpdate = { snapshot ->
                        if (token == activeCoachAnalysisToken) {
                            _uiState.update { s ->
                                s.copy(
                                    coachState = s.coachState.copy(
                                        liveAnalysis = snapshot,
                                        engineAnalyzing = !snapshot.isComplete,
                                        engineError = null
                                    )
                                )
                            }
                        }
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (token == activeCoachAnalysisToken) {
                    _uiState.update { s ->
                        s.copy(
                            coachState = s.coachState.copy(
                                engineAnalyzing = false,
                                engineError = e.message ?: "Engine error"
                            )
                        )
                    }
                }
            }
        }
    }

    private suspend fun ensureCoachEngine(variant: EngineVariant): StockfishEngine {
        val existing = coachEngine
        if (existing != null && coachEngineVariant == variant) {
            existing.start(threads = 2, hashMb = 32)
            return existing
        }
        existing?.stop()
        val created = StockfishEngine(getApplication(), variant)
        created.start(threads = 2, hashMb = 32)
        coachEngine = created
        coachEngineVariant = variant
        return created
    }

    fun explainCurrentCoachPosition() {
        val state = _uiState.value
        val s = state.settings.language.strings()
        val apiKey = state.storedApiKey.ifBlank { keyStore.getApiKey() }
        if (apiKey.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = s.addApiKeyFirst) }
            return
        }
        val currNode = state.coachState.history.currentNode
        val currBoard = ChessBoard.fromFen(currNode.fen)
        val lines = state.coachState.liveAnalysis?.takeIf { it.fen == currNode.fen }?.lines.orEmpty()
        val recentMoves = state.coachState.history.moveHistorySanToCurrent()
        val token = ++activeCoachAiToken

        coachAiJob?.cancel()
        _uiState.update {
            it.copy(
                coachState = it.coachState.copy(
                    aiExplanation = "",
                    aiExplaining = true,
                    aiError = null,
                    explainedFen = currNode.fen
                )
            )
        }

        coachAiJob = viewModelScope.launch {
            try {
                val res = geminiClient.explainPosition(
                    apiKey = apiKey,
                    model = state.settings.geminiModel,
                    fen = currNode.fen,
                    sideToMove = currBoard.sideToMove,
                    lines = lines,
                    recentMovesSan = recentMoves,
                    tone = state.settings.coachingTone,
                    language = state.settings.language,
                    onPartialText = { partial ->
                        if (token == activeCoachAiToken) {
                            _uiState.update { st ->
                                st.copy(
                                    coachState = st.coachState.copy(
                                        aiExplanation = partial,
                                        explainedFen = currNode.fen
                                    )
                                )
                            }
                        }
                    }
                )
                if (token != activeCoachAiToken) return@launch
                res.fold(
                    onSuccess = { explanation ->
                        usageStore.recordSuccess(
                            modelId = state.settings.geminiModel,
                            promptTokens = explanation.promptTokens,
                            outputTokens = explanation.outputTokens
                        )
                        _uiState.update { st ->
                            st.copy(
                                todayUsage = usageStore.loadTodayUsage(),
                                coachState = st.coachState.copy(
                                    aiExplanation = explanation.text,
                                    aiExplaining = false,
                                    aiError = null,
                                    explainedFen = currNode.fen
                                )
                            )
                        }
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        val failure = (err as? GeminiApiException)?.failure
                        if (failure?.kind == GeminiErrorKind.QUOTA_EXCEEDED) {
                            usageStore.recordQuotaHit(state.settings.geminiModel)
                        }
                        _uiState.update { st ->
                            st.copy(
                                todayUsage = usageStore.loadTodayUsage(),
                                coachState = st.coachState.copy(
                                    aiExplaining = false,
                                    aiError = failure?.message ?: (err.message ?: s.unexpectedError)
                                )
                            )
                        }
                    }
                )
            } catch (ce: CancellationException) {
                if (token == activeCoachAiToken) {
                    _uiState.update { st ->
                        st.copy(coachState = st.coachState.copy(aiExplaining = false))
                    }
                }
                throw ce
            }
        }
    }

    fun cancelCoachAiExplanation() {
        activeCoachAiToken++
        coachAiJob?.cancel()
        coachAiJob = null
        _uiState.update { st ->
            if (st.coachState.aiExplaining) {
                st.copy(coachState = st.coachState.copy(aiExplaining = false))
            } else st
        }
    }

    private fun stopCoachSession() {
        activeCoachAnalysisToken++
        coachEngine?.sendStopImmediate()
        coachAnalysisJob?.cancel()
        coachAnalysisJob = null
        cancelCoachAiExplanation()
        val engineToStop = coachEngine
        coachEngine = null
        coachEngineVariant = null
        if (engineToStop != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { engineToStop.stop() }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeCoachAnalysisToken++
        coachEngine?.sendStopImmediate()
        coachAnalysisJob?.cancel()
        coachAiJob?.cancel()
        val engineToStop = coachEngine
        coachEngine = null
        if (engineToStop != null) {
            Thread {
                runCatching {
                    kotlinx.coroutines.runBlocking { engineToStop.stop() }
                }
            }.start()
        }
    }
}
