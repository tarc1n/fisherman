package com.tarc1n.fisherman.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.data.AiConnectionState
import com.tarc1n.fisherman.data.AnalysisProgress
import com.tarc1n.fisherman.data.AnalysisStage
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.data.GeminiErrorKind
import com.tarc1n.fisherman.data.GeminiModelInfo
import com.tarc1n.fisherman.data.ModelUsageStats
import com.tarc1n.fisherman.data.UserSettings
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Compact, expressive analysis & AI commentary panel designed to sit right
 * underneath the live chessboard & move strip in [GameReviewScreen].
 */
@Composable
fun InlineAnalysisPanel(
    progress: AnalysisProgress,
    settings: UserSettings,
    todayUsage: List<ModelUsageStats>,
    modelsLoading: Boolean,
    onRefreshModels: () -> Unit,
    onSwitchModelAndRetry: (gameId: String, newModelId: String) -> Unit,
    onOpenWithoutAi: (gameId: String) -> Unit,
    onInterruptForModelSwitch: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (progress.stage) {
                AnalysisStage.ERROR -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.analysisFailed,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Text(
                        text = progress.errorMessage ?: strings.unexpectedError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(strings.backToLibrary)
                    }
                }

                AnalysisStage.AI_RECOVERABLE_ERROR -> {
                    InlineAiRecovery(
                        progress = progress,
                        settings = settings,
                        todayUsage = todayUsage,
                        modelsLoading = modelsLoading,
                        onRefreshModels = onRefreshModels,
                        onSwitchModelAndRetry = onSwitchModelAndRetry,
                        onOpenWithoutAi = onOpenWithoutAi,
                        onBack = onCancel
                    )
                }

                else -> {
                    var elapsedSeconds by remember(progress.stage) { mutableIntStateOf(0) }
                    var phraseIndex by remember(progress.stage) { mutableIntStateOf(0) }

                    LaunchedEffect(progress.stage) {
                        while (true) {
                            delay(1_000L)
                            elapsedSeconds++
                            if (elapsedSeconds % 4 == 0) phraseIndex++
                        }
                    }

                    val isStageTwo = progress.stage == AnalysisStage.GENERATING_COMMENTARY
                    val isAiWaiting = isStageTwo &&
                        progress.aiCompletedMoves == 0 &&
                        progress.aiStreamPreview.isBlank()
                    val creep = if (isAiWaiting) {
                        (elapsedSeconds / 16f).coerceIn(0f, 1f) * 0.09f
                    } else 0f
                    val animatedProgress by animateFloatAsState(
                        targetValue = (progress.fraction + creep).coerceIn(0f, 0.99f),
                        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                        label = "inlineAnalysisProgress"
                    )

                    val title = if (isStageTwo) strings.stageCommentaryTitle else strings.stageEngineTitle
                    val rightBadge = when {
                        isStageTwo && progress.aiCompletedMoves > 0 && progress.aiTotalMoves > 0 ->
                            "${progress.aiCompletedMoves} / ${progress.aiTotalMoves}"
                        isStageTwo ->
                            formatElapsed(elapsedSeconds)
                        progress.totalPlies > 0 ->
                            "${progress.currentPly} / ${progress.totalPlies}"
                        else ->
                            progress.currentEvalDisplay
                    }

                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = rightBadge,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Smooth wavy progress bar
                    LinearWavyProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Origin pill & live status row (no emojis — vector icons + drawn dot only)
                    if (!isStageTwo) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OriginBadge(
                                icon = AppIcons.Memory,
                                label = strings.onDeviceBadge
                            )
                            Text(
                                text = strings.runningLocallyStatus,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        val (dotColor, statusText) = when (progress.aiConnectionState) {
                            AiConnectionState.STREAMING ->
                                Color(0xFF2E9E63) to strings.statusStreaming
                            AiConnectionState.RETRYING ->
                                MaterialTheme.colorScheme.error to strings.statusRetrying(
                                    progress.aiRetryAttempt,
                                    progress.aiRetryMax
                                )
                            AiConnectionState.THINKING ->
                                MaterialTheme.colorScheme.primary to strings.statusThinking
                            AiConnectionState.CONNECTING ->
                                MaterialTheme.colorScheme.outline to strings.statusConnecting
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OriginBadge(
                                icon = AppIcons.Cloud,
                                label = strings.cloudBadge
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (progress.aiConnectionState == AiConnectionState.RETRYING) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Compact technical spec box
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!isStageTwo) {
                                val depthValue = progress.engineDepth.takeIf { it > 0 } ?: settings.stockfishDepth
                                val isDynamic = progress.evaluationMode == EvaluationMode.DYNAMIC
                                SpecRow(
                                    label = strings.engineSpecLabel,
                                    value = progress.engineName
                                )
                                SpecRow(
                                    label = strings.evaluationModeHeader,
                                    value = strings.evaluationModeName(progress.evaluationMode)
                                )
                                SpecRow(
                                    label = strings.evalDepthSpecLabel,
                                    value = if (isDynamic) {
                                        strings.dynamicDepthReadout(depthValue, progress.lastReachedDepth)
                                    } else {
                                        strings.evalDepthValue(depthValue)
                                    }
                                )
                            } else {
                                val modelDisplay = settings.cachedModels
                                    .firstOrNull { it.id == settings.geminiModel }
                                    ?.displayName
                                    ?: settings.geminiModel
                                SpecRow(
                                    label = strings.modelSpecLabel,
                                    value = modelDisplay
                                )
                            }
                        }
                    }

                    // Stage 2 live streaming snippet / status preview
                    if (isStageTwo) {
                        val waitingPhrase = strings.aiWaitingPhrases[phraseIndex % strings.aiWaitingPhrases.size]
                        val isRetrying = progress.aiConnectionState == AiConnectionState.RETRYING
                        val subtitleText = when {
                            progress.aiStreamPreview.isNotBlank() -> progress.aiStreamPreview
                            progress.aiStatusDetail.isNotBlank() && (isRetrying || elapsedSeconds < 4) -> progress.aiStatusDetail
                            else -> waitingPhrase
                        }

                        AnimatedContent(
                            targetState = subtitleText,
                            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
                            label = "inlineStatusText"
                        ) { text ->
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Action row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isStageTwo && progress.savedGameId != null) {
                            OutlinedButton(
                                onClick = {
                                    haptic.tap()
                                    onInterruptForModelSwitch()
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(strings.switchModelShort, maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                haptic.tap()
                                onCancel()
                            },
                            modifier = if (isStageTwo && progress.savedGameId != null) Modifier.weight(1f) else Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(strings.cancel, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineAiRecovery(
    progress: AnalysisProgress,
    settings: UserSettings,
    todayUsage: List<ModelUsageStats>,
    modelsLoading: Boolean,
    onRefreshModels: () -> Unit,
    onSwitchModelAndRetry: (gameId: String, newModelId: String) -> Unit,
    onOpenWithoutAi: (gameId: String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val quotaHitIds = remember(todayUsage) {
        todayUsage.filter { it.quotaHitToday }.map { it.modelId }.toSet()
    }
    val modelChoices = remember(settings.cachedModels, settings.geminiModel) {
        val base = if (settings.cachedModels.isNotEmpty()) {
            settings.cachedModels
        } else {
            listOf(
                GeminiModelInfo("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite"),
                GeminiModelInfo("gemini-2.5-flash", "Gemini 2.5 Flash"),
                GeminiModelInfo("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite"),
                GeminiModelInfo("gemini-2.5-pro", "Gemini 2.5 Pro")
            )
        }
        if (base.any { it.id == settings.geminiModel }) base
        else listOf(GeminiModelInfo(settings.geminiModel, settings.geminiModel)) + base
    }
    val failedId = progress.failedModelId ?: settings.geminiModel
    val recommendedAlt = remember(modelChoices, failedId, quotaHitIds) {
        modelChoices.firstOrNull { it.id != failedId && it.id !in quotaHitIds }?.id
            ?: modelChoices.firstOrNull { it.id != failedId }?.id
            ?: failedId
    }

    var selectedModelId by remember(failedId, recommendedAlt) { mutableStateOf(recommendedAlt) }

    val (icon, title, iconTint) = when (progress.errorKind) {
        GeminiErrorKind.USER_SWITCH ->
            Triple(AppIcons.SwapHoriz, strings.switchModelTitle, MaterialTheme.colorScheme.primary)
        GeminiErrorKind.QUOTA_EXCEEDED ->
            Triple(AppIcons.HourglassTop, strings.quotaReachedTitle, MaterialTheme.colorScheme.error)
        GeminiErrorKind.MODEL_OVERLOADED ->
            Triple(AppIcons.CloudOff, strings.modelOverloadedTitle, MaterialTheme.colorScheme.error)
        GeminiErrorKind.MODEL_NOT_FOUND ->
            Triple(AppIcons.AutoAwesome, strings.modelUnavailableTitle, MaterialTheme.colorScheme.error)
        GeminiErrorKind.AUTH_ERROR ->
            Triple(AppIcons.KeyOff, strings.authErrorTitle, MaterialTheme.colorScheme.error)
        else ->
            Triple(AppIcons.ErrorOutline, strings.analysisFailed, MaterialTheme.colorScheme.error)
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = title, style = MaterialTheme.typography.titleLarge)
    }

    Text(
        text = progress.errorMessage ?: strings.unexpectedError,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis
    )
    progress.retryHintSeconds?.let { secs ->
        Text(
            text = strings.suggestedWaitHint(secs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ModelPickerField(
            label = strings.switchModelLabel,
            selectedModelId = selectedModelId,
            models = modelChoices,
            quotaHitIds = quotaHitIds,
            onSelectModel = { selectedModelId = it },
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = {
            haptic.tap()
            onRefreshModels()
        }, enabled = !modelsLoading) {
            if (modelsLoading) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.Refresh, contentDescription = strings.refreshModels)
            }
        }
    }

    val gameId = progress.savedGameId
    if (gameId != null) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    haptic.confirm()
                    onSwitchModelAndRetry(gameId, selectedModelId)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = if (selectedModelId != failedId) strings.switchAndRetry else strings.retrySameModel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = {
                    haptic.tap()
                    onOpenWithoutAi(gameId)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(strings.openWithoutAi, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } else {
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(strings.backToLibrary)
        }
    }
}

@Composable
private fun OriginBadge(
    icon: ImageVector,
    label: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatElapsed(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
