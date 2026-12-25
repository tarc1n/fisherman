package com.tarc1n.fisherman

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tarc1n.fisherman.data.AnalysisStage
import com.tarc1n.fisherman.data.AppThemeMode
import com.tarc1n.fisherman.ui.AppScreen
import com.tarc1n.fisherman.ui.MainTab
import com.tarc1n.fisherman.ui.MainViewModel
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings
import com.tarc1n.fisherman.ui.i18n.strings
import com.tarc1n.fisherman.ui.screens.AnalyzeSheet
import com.tarc1n.fisherman.ui.screens.BoardEditorScreen
import com.tarc1n.fisherman.ui.screens.GameReviewScreen
import com.tarc1n.fisherman.ui.screens.HomeScreen
import com.tarc1n.fisherman.ui.screens.ManualCoachScreen
import com.tarc1n.fisherman.ui.screens.OnboardingScreen
import com.tarc1n.fisherman.ui.screens.SettingsContent
import com.tarc1n.fisherman.ui.screens.UpdateAvailableSheet
import com.tarc1n.fisherman.ui.theme.FishermanTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (state.settings.appTheme) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            LaunchedEffect(useDarkTheme) {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            FishermanTheme(darkTheme = useDarkTheme) {
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(state.snackbarMessage) {
                    val msg = state.snackbarMessage
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearSnackbar()
                    }
                }

                val shouldHandleBack = when (state.currentScreen) {
                    is AppScreen.Review,
                    is AppScreen.BoardEditor,
                    is AppScreen.ManualCoach -> true
                    AppScreen.Home -> state.activeMainTab == MainTab.SETTINGS
                    AppScreen.Onboarding -> false
                }
                BackHandler(enabled = shouldHandleBack) {
                    when (val screen = state.currentScreen) {
                        is AppScreen.Review -> {
                            val isAnalyzingThis = state.progress.savedGameId == screen.gameId &&
                                state.progress.stage != AnalysisStage.IDLE &&
                                state.progress.stage != AnalysisStage.DONE
                            if (isAnalyzingThis) viewModel.cancelAnalysis() else viewModel.navigateHome()
                        }
                        is AppScreen.BoardEditor -> viewModel.navigateHome()
                        is AppScreen.ManualCoach -> viewModel.exitManualCoach()
                        AppScreen.Home -> viewModel.selectMainTab(MainTab.HISTORY)
                        AppScreen.Onboarding -> Unit
                    }
                }

                CompositionLocalProvider(
                    LocalAppStrings provides state.settings.language.strings()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = state.currentScreen,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "screenNav"
                        ) { screen ->
                            when (screen) {
                                AppScreen.Onboarding -> OnboardingScreen(
                                    settings = state.settings,
                                    initialApiKey = state.storedApiKey,
                                    keyTestState = state.keyTestState,
                                    benchmarkRunning = state.benchmarkRunning,
                                    benchmarkResult = state.benchmarkResult,
                                    benchmarkError = state.benchmarkError,
                                    fullEngineDownloaded = state.fullEngineDownloaded,
                                    engineDownloadState = state.engineDownloadState,
                                    modelsLoading = state.modelsLoading,
                                    onLanguageChange = { viewModel.updateLanguage(it) },
                                    onSelectEngineVariant = { viewModel.selectEngineVariant(it) },
                                    onDownloadFullEngine = { viewModel.downloadFullEngine() },
                                    onCancelEngineDownload = { viewModel.cancelEngineDownload() },
                                    onToneChange = { viewModel.updateCoachingTone(it) },
                                    onDepthChange = { viewModel.updateStockfishDepth(it) },
                                    onEvaluationModeChange = { viewModel.updateEvaluationMode(it) },
                                    onUseRecommendedEngine = { viewModel.useRecommendedEngine() },
                                    onEnableCustomEngine = { viewModel.setUseCustomEngine(true) },
                                    onRunBenchmark = { viewModel.runDeviceBenchmark() },
                                    onVerifyKeyAndLoadModels = { viewModel.verifyKeyAndLoadModels(it) },
                                    onModelChange = { viewModel.updateGeminiModel(it) },
                                    onFinish = { draftKey ->
                                        if (draftKey.isNotBlank()) viewModel.saveApiKey(draftKey)
                                        viewModel.completeOnboarding()
                                    }
                                )

                                AppScreen.Home -> HomeScreen(
                                    games = state.games,
                                    gamesLoaded = state.gamesLoaded,
                                    accuracyFlavor = state.settings.accuracyFlavor,
                                    activeTab = state.activeMainTab,
                                    onSelectTab = { viewModel.selectMainTab(it) },
                                    onImportClick = { viewModel.openAnalyzeSheet() },
                                    onOpenGame = { viewModel.openGame(it) },
                                    onDeleteGame = { viewModel.deleteGame(it) },
                                    settingsContent = { contentPadding ->
                                        SettingsContent(
                                            settings = state.settings,
                                            initialApiKey = state.storedApiKey,
                                            apiKeyFocusNonce = state.apiKeyFocusNonce,
                                            updateSettingsFocusNonce = state.updateSettingsFocusNonce,
                                            keyTestState = state.keyTestState,
                                            modelsLoading = state.modelsLoading,
                                            modelsError = state.modelsError,
                                            todayUsage = state.todayUsage,
                                            benchmarkRunning = state.benchmarkRunning,
                                            benchmarkResult = state.benchmarkResult,
                                            benchmarkError = state.benchmarkError,
                                            fullEngineDownloaded = state.fullEngineDownloaded,
                                            engineDownloadState = state.engineDownloadState,
                                            onLanguageChange = { viewModel.updateLanguage(it) },
                                            onAppThemeChange = { viewModel.updateAppTheme(it) },
                                            onBoardAnimationModeChange = { viewModel.updateBoardAnimationMode(it) },
                                            onNotifyAppUpdatesChange = { viewModel.updateNotifyAppUpdates(it) },
                                            onSelectEngineVariant = { viewModel.selectEngineVariant(it) },
                                            onDownloadFullEngine = { viewModel.downloadFullEngine() },
                                            onCancelEngineDownload = { viewModel.cancelEngineDownload() },
                                            onDeleteFullEngine = { viewModel.deleteFullEngine() },
                                            onSaveApiKey = { viewModel.saveApiKey(it) },
                                            onTestApiKey = { k, m -> viewModel.testApiKey(k, m) },
                                            onRefreshModels = { k -> viewModel.fetchModels(k) },
                                            onModelChange = { viewModel.updateGeminiModel(it) },
                                            onDepthChange = { viewModel.updateStockfishDepth(it) },
                                            onEvaluationModeChange = { viewModel.updateEvaluationMode(it) },
                                            onAccuracyFlavorChange = { viewModel.updateAccuracyFlavor(it) },
                                            onUseRecommendedEngine = { viewModel.useRecommendedEngine() },
                                            onEnableCustomEngine = { viewModel.setUseCustomEngine(true) },
                                            onRunBenchmark = { viewModel.runDeviceBenchmark() },
                                            onBoardThemeChange = { viewModel.updateBoardTheme(it) },
                                            onToneChange = { viewModel.updateCoachingTone(it) },
                                            onRunSetupAgain = { viewModel.openOnboarding() },
                                            contentPadding = contentPadding
                                        )
                                    }
                                )

                                is AppScreen.Review -> {
                                    val game = state.liveGame?.takeIf { it.id == screen.gameId }
                                        ?: state.games.firstOrNull { it.id == screen.gameId }
                                    if (game != null) {
                                        GameReviewScreen(
                                            game = game,
                                            boardTheme = state.settings.boardTheme,
                                            progress = state.progress,
                                            settings = state.settings,
                                            todayUsage = state.todayUsage,
                                            modelsLoading = state.modelsLoading,
                                            onBack = { viewModel.navigateHome() },
                                            onGenerateAi = { viewModel.generateAiForGame(game.id) },
                                            onRefreshModels = { viewModel.fetchModels() },
                                            onSwitchModelAndRetry = { gameId, modelId ->
                                                viewModel.switchModelAndRetryAi(gameId, modelId)
                                            },
                                            onDismissAiError = { gameId ->
                                                viewModel.openSavedGameWithoutAi(gameId)
                                            },
                                            onInterruptForModelSwitch = {
                                                viewModel.interruptForModelSwitch()
                                            },
                                            onCancelAnalysis = { viewModel.cancelAnalysis() },
                                            onDynamicPlaybackChange = { viewModel.updateDynamicPlayback(it) },
                                            onPlaybackSpeedChange = { viewModel.updatePlaybackSpeed(it) }
                                        )
                                    } else {
                                        LaunchedEffect(Unit) { viewModel.navigateHome() }
                                    }
                                }

                                is AppScreen.BoardEditor -> BoardEditorScreen(
                                    initialFen = screen.initialFen,
                                    initialLowConfidenceSquares = screen.lowConfidenceSquares,
                                    isFromScan = screen.isFromScan,
                                    initialFlipped = screen.initialFlipped,
                                    boardTheme = state.settings.boardTheme,
                                    onBack = { viewModel.navigateHome() },
                                    onOpenCoach = { fen -> viewModel.openManualCoach(fen) }
                                )

                                is AppScreen.ManualCoach -> ManualCoachScreen(
                                    coachState = state.coachState,
                                    boardTheme = state.settings.boardTheme,
                                    animationMode = state.settings.boardAnimationMode,
                                    engineName = state.settings.engineVersionName,
                                    hasApiKey = state.settings.hasApiKey,
                                    onBack = { viewModel.exitManualCoach() },
                                    onPlayMove = { viewModel.playCoachMove(it) },
                                    onPlayUciMove = { viewModel.playCoachUciMove(it) },
                                    onUndo = { viewModel.undoCoachMove() },
                                    onRedo = { viewModel.redoCoachMove() },
                                    onReset = { viewModel.resetCoachPosition() },
                                    onJumpToNode = { viewModel.jumpToCoachNode(it) },
                                    onReturnToMainLine = { viewModel.returnCoachToMainLine() },
                                    onEditPosition = { fen -> viewModel.openBoardEditor(fen) },
                                    onExplainPosition = { viewModel.explainCurrentCoachPosition() },
                                    onCancelExplanation = { viewModel.cancelCoachAiExplanation() },
                                    onAddApiKey = {
                                        viewModel.exitManualCoach()
                                        viewModel.openSettingsForApiKey()
                                    }
                                )
                            }
                        }

                        if (state.showImportSheet) {
                            AnalyzeSheet(
                                mode = state.analyzeSheetMode,
                                draftPgn = state.importDraftPgn,
                                initialDepth = state.settings.stockfishDepth,
                                recommendedDepth = state.settings.recommendedDepth,
                                engineVariant = state.settings.engineVariant,
                                initialEvaluationMode = state.settings.evaluationMode,
                                initialUseCustomEngine = state.settings.useCustomEngine,
                                benchmarkNps = state.settings.benchmarkNps,
                                benchmarkRunning = state.benchmarkRunning,
                                benchmarkResult = state.benchmarkResult,
                                benchmarkError = state.benchmarkError,
                                hasApiKey = state.settings.hasApiKey,
                                errorMessage = state.importError,
                                visionScanning = state.visionScanning,
                                visionError = state.visionError,
                                onModeChange = { viewModel.setAnalyzeSheetMode(it) },
                                onDraftChange = { viewModel.updateImportDraft(it) },
                                onDismiss = { viewModel.dismissImportSheet() },
                                onAddApiKey = { viewModel.openSettingsForApiKey() },
                                onRunBenchmark = { viewModel.runDeviceBenchmark() },
                                onOpenBoardEditor = { viewModel.openBoardEditor() },
                                onManualAnalysis = { fen, depth, mode, useCustom ->
                                    viewModel.openManualCoachFromImport(fen, depth, mode, useCustom)
                                },
                                onAnalyze = { pgn, depth, mode, useCustom, includeAi ->
                                    viewModel.startAnalysis(pgn, depth, mode, includeAi, useCustom)
                                },
                                onBoardScanned = { viewModel.onBoardScanned(it) },
                                onAnalyzeImageUri = { viewModel.analyzeImageUri(it) },
                                onCaptureUnifiedBitmap = { viewModel.analyzeCapturedBitmap(it) },
                                onCancelVisionScan = { viewModel.cancelVisionScan() },
                                onClearVisionError = { viewModel.clearVisionError() }
                            )
                        }

                        val availableUpdate = state.availableUpdate
                        if (availableUpdate != null &&
                            state.currentScreen !is AppScreen.Onboarding &&
                            !state.showImportSheet
                        ) {
                            UpdateAvailableSheet(
                                update = availableUpdate,
                                showDontShowAgain = state.showDontShowAgainOnUpdate,
                                onDismiss = { viewModel.dismissUpdateSheet() },
                                onDontShowAgain = { viewModel.openSettingsForUpdates() }
                            )
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 92.dp)
                        ) { data ->
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                tonalElevation = 6.dp,
                                shadowElevation = 6.dp,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = data.visuals.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val type = intent.type.orEmpty()
                if (type.startsWith("image/")) {
                    val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    if (uri != null) {
                        viewModel.handleSharedImageUri(uri)
                    }
                } else {
                    val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!shared.isNullOrBlank()) {
                        viewModel.openImportSheet(shared)
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                val content = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!content.isNullOrBlank()) {
                    viewModel.openImportSheet(content)
                }
            }
        }
    }
}
