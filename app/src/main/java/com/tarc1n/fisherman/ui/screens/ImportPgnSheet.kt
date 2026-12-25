package com.tarc1n.fisherman.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.chess.DetectedImport
import com.tarc1n.fisherman.chess.ImportInputDetector
import com.tarc1n.fisherman.data.EngineVariant
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.data.GameRepository
import com.tarc1n.fisherman.engine.DeviceBenchmarkResult
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.components.EngineAccuracyPanel
import com.tarc1n.fisherman.ui.components.SmoothBottomSheet
import com.tarc1n.fisherman.ui.components.confirm
import com.tarc1n.fisherman.ui.components.excludeFromSheetDrag
import com.tarc1n.fisherman.ui.components.tap
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings

@Composable
fun ImportPgnSheet(
    draftPgn: String,
    initialDepth: Int,
    recommendedDepth: Int?,
    engineVariant: EngineVariant = EngineVariant.LITE,
    initialEvaluationMode: EvaluationMode,
    initialUseCustomEngine: Boolean,
    benchmarkNps: Long?,
    benchmarkRunning: Boolean,
    benchmarkResult: DeviceBenchmarkResult?,
    benchmarkError: String?,
    hasApiKey: Boolean,
    errorMessage: String?,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onAddApiKey: () -> Unit,
    onRunBenchmark: () -> Unit,
    onOpenBoardEditor: () -> Unit = {},
    onManualAnalysis: (fen: String, depth: Int, evaluationMode: EvaluationMode, useCustomEngine: Boolean) -> Unit = { _, _, _, _ -> },
    onAnalyze: (pgn: String, depth: Int, evaluationMode: EvaluationMode, useCustomEngine: Boolean, includeAi: Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()

    val recDepth = (recommendedDepth ?: initialDepth).coerceIn(10, 22)
    var useCustomEngine by remember { mutableStateOf(initialUseCustomEngine) }
    var customDepth by remember { mutableIntStateOf(initialDepth.coerceIn(10, 22)) }
    var customMode by remember { mutableStateOf(initialEvaluationMode) }
    var showMissingKeyDialog by remember { mutableStateOf(false) }

    val effectiveDepth = if (useCustomEngine) customDepth else recDepth
    val effectiveMode = if (useCustomEngine) customMode else EvaluationMode.DYNAMIC
    val detected = remember(draftPgn) { ImportInputDetector.detect(draftPgn) }
    val showActions = detected is DetectedImport.ValidPgn || detected is DetectedImport.ValidFen
    val supportingError = errorMessage ?: if (detected is DetectedImport.Invalid) {
        strings.coach.invalidPgnOrFenHint
    } else {
        null
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                onDraftChange(content)
            }
        }
    }

    SmoothBottomSheet(
        onDismiss = onDismiss,
        scrollState = scrollState
    ) { dismiss ->
        ImportGameSheetContent(
            draftPgn = draftPgn,
            initialDepth = initialDepth,
            recommendedDepth = recommendedDepth,
            engineVariant = engineVariant,
            initialEvaluationMode = initialEvaluationMode,
            initialUseCustomEngine = initialUseCustomEngine,
            benchmarkNps = benchmarkNps,
            benchmarkRunning = benchmarkRunning,
            benchmarkResult = benchmarkResult,
            benchmarkError = benchmarkError,
            hasApiKey = hasApiKey,
            errorMessage = errorMessage,
            onDraftChange = onDraftChange,
            onCancelClick = dismiss,
            onBackToChooser = null,
            onAddApiKey = onAddApiKey,
            onRunBenchmark = onRunBenchmark,
            onOpenBoardEditor = onOpenBoardEditor,
            onManualAnalysis = onManualAnalysis,
            onAnalyze = onAnalyze,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        )
    }
}

@Composable
fun ImportGameSheetContent(
    draftPgn: String,
    initialDepth: Int,
    recommendedDepth: Int?,
    engineVariant: EngineVariant = EngineVariant.LITE,
    initialEvaluationMode: EvaluationMode,
    initialUseCustomEngine: Boolean,
    benchmarkNps: Long?,
    benchmarkRunning: Boolean,
    benchmarkResult: DeviceBenchmarkResult?,
    benchmarkError: String?,
    hasApiKey: Boolean,
    errorMessage: String?,
    onDraftChange: (String) -> Unit,
    onCancelClick: () -> Unit,
    onBackToChooser: (() -> Unit)?,
    onAddApiKey: () -> Unit,
    onRunBenchmark: () -> Unit,
    onOpenBoardEditor: () -> Unit = {},
    onManualAnalysis: (fen: String, depth: Int, evaluationMode: EvaluationMode, useCustomEngine: Boolean) -> Unit = { _, _, _, _ -> },
    onAnalyze: (pgn: String, depth: Int, evaluationMode: EvaluationMode, useCustomEngine: Boolean, includeAi: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val recDepth = (recommendedDepth ?: initialDepth).coerceIn(10, 22)
    var useCustomEngine by remember { mutableStateOf(initialUseCustomEngine) }
    var customDepth by remember { mutableIntStateOf(initialDepth.coerceIn(10, 22)) }
    var customMode by remember { mutableStateOf(initialEvaluationMode) }
    var showMissingKeyDialog by remember { mutableStateOf(false) }

    val effectiveDepth = if (useCustomEngine) customDepth else recDepth
    val effectiveMode = if (useCustomEngine) customMode else EvaluationMode.DYNAMIC
    val detected = remember(draftPgn) { ImportInputDetector.detect(draftPgn) }
    val showActions = detected is DetectedImport.ValidPgn || detected is DetectedImport.ValidFen
    val supportingError = errorMessage ?: if (detected is DetectedImport.Invalid) {
        strings.coach.invalidPgnOrFenHint
    } else {
        null
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                onDraftChange(content)
            }
        }
    }

    Column(modifier = modifier) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onBackToChooser != null) {
                    IconButton(onClick = {
                        haptic.tap()
                        onBackToChooser()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.back
                        )
                    }
                }
                Text(
                    text = strings.importPgnTitle,
                    style = MaterialTheme.typography.headlineMedium
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.importPgnSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = {
                        haptic.tap()
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (pasted.isNotBlank()) onDraftChange(pasted)
                    },
                    label = { Text(strings.paste) },
                    leadingIcon = {
                        Icon(AppIcons.ContentPaste, null, Modifier.size(16.dp))
                    }
                )
                AssistChip(
                    onClick = {
                        haptic.tap()
                        filePicker.launch(arrayOf("*/*"))
                    },
                    label = { Text(strings.pgnFile) },
                    leadingIcon = {
                        Icon(AppIcons.FileOpen, null, Modifier.size(16.dp))
                    }
                )
                AssistChip(
                    onClick = {
                        haptic.tap()
                        onDraftChange(GameRepository.OPERA_GAME_PGN)
                    },
                    label = { Text(strings.operaGameChip) }
                )
                AssistChip(
                    onClick = {
                        haptic.tap()
                        onOpenBoardEditor()
                    },
                    label = { Text(strings.coach.boardEditorChip) },
                    leadingIcon = {
                        Icon(AppIcons.GridOn, null, Modifier.size(16.dp))
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = draftPgn,
                onValueChange = onDraftChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .excludeFromSheetDrag("pgnTextField"),
                placeholder = { Text("1. e4 e5 ...  /  rnbqkbnr/pppppppp/...") },
                label = { Text(strings.pgnTextLabel) },
                isError = errorMessage != null || detected is DetectedImport.Invalid,
                supportingText = supportingError?.let { msg -> { Text(msg) } },
                shape = RoundedCornerShape(18.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            EngineAccuracyPanel(
                depth = effectiveDepth,
                evaluationMode = effectiveMode,
                useCustomEngine = useCustomEngine,
                benchmarkNps = benchmarkNps,
                benchmarkRunning = benchmarkRunning,
                benchmarkResult = benchmarkResult,
                benchmarkError = benchmarkError,
                onUseRecommendedEngine = { useCustomEngine = false },
                onEnableCustomEngine = { useCustomEngine = true },
                onEvaluationModeChange = { customMode = it },
                onDepthChange = { customDepth = it },
                onRunBenchmark = onRunBenchmark,
                inlineEngineBadgeText = if (engineVariant == EngineVariant.FULL) {
                    strings.engineFullTitle
                } else {
                    strings.engineLiteTitle
                },
                showBenchmarkControls = false,
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = showActions,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(18.dp))
                        when (val d = detected) {
                            is DetectedImport.ValidPgn -> {
                                Button(
                                    onClick = {
                                        if (!hasApiKey) {
                                            haptic.tap()
                                            showMissingKeyDialog = true
                                        } else {
                                            haptic.confirm()
                                            onAnalyze(d.pgn, effectiveDepth, effectiveMode, useCustomEngine, true)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(AppIcons.AutoAwesome, null, Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.analyzeGameBtn)
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            haptic.confirm()
                                            onAnalyze(d.pgn, effectiveDepth, effectiveMode, useCustomEngine, false)
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Icon(AppIcons.Memory, null, Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.engineOnlyBtn)
                                    }
                                    TextButton(
                                        onClick = {
                                            haptic.tap()
                                            onCancelClick()
                                        },
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    ) {
                                        Text(strings.cancel)
                                    }
                                }
                            }

                            is DetectedImport.ValidFen -> {
                                Button(
                                    onClick = {
                                        haptic.confirm()
                                        onManualAnalysis(d.normalizedFen, effectiveDepth, effectiveMode, useCustomEngine)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(AppIcons.ArrowTrend, null, Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.coach.manualAnalysisBtn)
                                }
                            }

                            DetectedImport.Empty,
                            DetectedImport.Invalid -> Unit
                        }
                    }
                }
            }
        }

    if (showMissingKeyDialog && detected is DetectedImport.ValidPgn) {
        AlertDialog(
            onDismissRequest = { showMissingKeyDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                Icon(
                    imageVector = AppIcons.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = strings.apiKeyNeededTitle,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = strings.apiKeyNeededMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            haptic.confirm()
                            showMissingKeyDialog = false
                            onAddApiKey()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(strings.addApiKeyBtn)
                    }
                    OutlinedButton(
                        onClick = {
                            haptic.confirm()
                            showMissingKeyDialog = false
                            onAnalyze(detected.pgn, effectiveDepth, effectiveMode, useCustomEngine, false)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(AppIcons.Memory, null, Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.engineAnalysisOnlyBtn)
                    }
                    TextButton(
                        onClick = {
                            haptic.tap()
                            showMissingKeyDialog = false
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(strings.cancel)
                    }
                }
            }
        )
    }
}
