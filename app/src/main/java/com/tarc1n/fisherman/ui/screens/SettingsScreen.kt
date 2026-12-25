package com.tarc1n.fisherman.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.data.AccuracyFlavor
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.AppThemeMode
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.data.CoachingTone
import com.tarc1n.fisherman.data.EngineVariant
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.data.ModelUsageStats
import com.tarc1n.fisherman.data.UserSettings
import com.tarc1n.fisherman.engine.DeviceBenchmarkResult
import com.tarc1n.fisherman.ui.EngineDownloadState
import com.tarc1n.fisherman.ui.KeyTestState
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.components.EngineAccuracyPanel
import com.tarc1n.fisherman.ui.components.ModelPickerField
import com.tarc1n.fisherman.ui.components.confirm
import com.tarc1n.fisherman.ui.components.tap
import com.tarc1n.fisherman.ui.components.tick
import com.tarc1n.fisherman.ui.components.toggle
import com.tarc1n.fisherman.ui.formatCompactCount
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings
import com.tarc1n.fisherman.ui.theme.palette
import kotlinx.coroutines.delay

/**
 * Reusable settings body hosted inside [HomeScreen]'s Settings tab.
 */
@Composable
fun SettingsContent(
    settings: UserSettings,
    initialApiKey: String,
    apiKeyFocusNonce: Int = 0,
    updateSettingsFocusNonce: Int = 0,
    keyTestState: KeyTestState,
    modelsLoading: Boolean,
    modelsError: String?,
    todayUsage: List<ModelUsageStats>,
    benchmarkRunning: Boolean,
    benchmarkResult: DeviceBenchmarkResult?,
    benchmarkError: String? = null,
    fullEngineDownloaded: Boolean = false,
    engineDownloadState: EngineDownloadState = EngineDownloadState(),
    onLanguageChange: (AppLanguage) -> Unit,
    onAppThemeChange: (AppThemeMode) -> Unit,
    onBoardAnimationModeChange: (BoardAnimationMode) -> Unit,
    onNotifyAppUpdatesChange: (Boolean) -> Unit = {},
    onSelectEngineVariant: (EngineVariant) -> Unit = {},
    onDownloadFullEngine: () -> Unit = {},
    onCancelEngineDownload: () -> Unit = {},
    onDeleteFullEngine: () -> Unit = {},
    onSaveApiKey: (String) -> Unit,
    onTestApiKey: (String, String) -> Unit,
    onRefreshModels: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onDepthChange: (Int) -> Unit,
    onEvaluationModeChange: (EvaluationMode) -> Unit,
    onAccuracyFlavorChange: (AccuracyFlavor) -> Unit,
    onUseRecommendedEngine: () -> Unit,
    onEnableCustomEngine: () -> Unit,
    onRunBenchmark: () -> Unit,
    onBoardThemeChange: (BoardThemeId) -> Unit,
    onToneChange: (CoachingTone) -> Unit,
    onRunSetupAgain: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val quotaHitIds = remember(todayUsage) {
        todayUsage.filter { it.quotaHitToday }.map { it.modelId }.toSet()
    }
    var apiKeyText by remember(initialApiKey) { mutableStateOf(initialApiKey) }
    var showKey by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val apiKeyFocusRequester = remember { FocusRequester() }
    var apiKeyCardY by remember { mutableIntStateOf(0) }
    var highlightApiKeyCard by remember { mutableStateOf(false) }
    var updateRowY by remember { mutableIntStateOf(0) }
    var highlightUpdateCard by remember { mutableStateOf(false) }

    LaunchedEffect(apiKeyFocusNonce) {
        if (apiKeyFocusNonce > 0) {
            delay(150L)
            scrollState.animateScrollTo(apiKeyCardY.coerceAtLeast(0))
            highlightApiKeyCard = true
            runCatching { apiKeyFocusRequester.requestFocus() }
            delay(1_800L)
            highlightApiKeyCard = false
        }
    }

    LaunchedEffect(updateSettingsFocusNonce) {
        if (updateSettingsFocusNonce > 0) {
            delay(150L)
            scrollState.animateScrollTo(updateRowY.coerceAtLeast(0))
            highlightUpdateCard = true
            delay(1_800L)
            highlightUpdateCard = false
        }
    }

    val apiKeyBorderAlpha by animateFloatAsState(
        targetValue = if (highlightApiKeyCard) 0.9f else 0f,
        label = "apiKeyHighlightBorder"
    )
    val updateCardBorderAlpha by animateFloatAsState(
        targetValue = if (highlightUpdateCard) 0.9f else 0f,
        label = "updateHighlightBorder"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(contentPadding),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // 1. General Card (Language, App Theme, Board Theme, Board Animations & App Updates)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = if (updateCardBorderAlpha > 0.01f) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = updateCardBorderAlpha))
            } else null
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(strings.generalSection, style = MaterialTheme.typography.titleLarge)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.languageSection,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = {
                                    if (settings.language != lang) {
                                        haptic.toggle(true)
                                        onLanguageChange(lang)
                                    }
                                },
                                label = { Text(lang.nativeName) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.appThemeSection,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val themes = AppThemeMode.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        themes.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.appTheme == mode,
                                onClick = {
                                    if (settings.appTheme != mode) {
                                        haptic.toggle(true)
                                        onAppThemeChange(mode)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = themes.size
                                ),
                                icon = {},
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                label = {
                                    Text(
                                        text = strings.appThemeModeName(mode),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.boardThemeSection,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BoardThemeId.entries.forEach { theme ->
                            val pal = theme.palette()
                            val selected = settings.boardTheme == theme
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (settings.boardTheme != theme) {
                                            haptic.tick()
                                            onBoardThemeChange(theme)
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                ) {
                                    Row(Modifier.fillMaxSize()) {
                                        Column(Modifier.weight(1f)) {
                                            Box(Modifier.weight(1f).fillMaxWidth().background(pal.lightSquare))
                                            Box(Modifier.weight(1f).fillMaxWidth().background(pal.darkSquare))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Box(Modifier.weight(1f).fillMaxWidth().background(pal.darkSquare))
                                            Box(Modifier.weight(1f).fillMaxWidth().background(pal.lightSquare))
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.boardThemeName(theme),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.boardAnimationsSection,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val animModes = BoardAnimationMode.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        animModes.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.boardAnimationMode == mode,
                                onClick = {
                                    if (settings.boardAnimationMode != mode) {
                                        haptic.toggle(true)
                                        onBoardAnimationModeChange(mode)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = animModes.size
                                ),
                                icon = {},
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                label = {
                                    Text(
                                        text = strings.boardAnimationModeName(mode),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                    Text(
                        text = strings.boardAnimationModeDescription(settings.boardAnimationMode),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned {
                            updateRowY = it.positionInParent().y.toInt()
                        },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.notifyAppUpdatesLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.notifyAppUpdatesSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.notifyAppUpdates,
                        onCheckedChange = {
                            haptic.toggle(it)
                            onNotifyAppUpdatesChange(it)
                        }
                    )
                }
            }
        }

        // 2. Combined Google AI Card (API Key, Model Picker, Simplified Usage & Quotas)
        Surface(
            modifier = Modifier.onGloballyPositioned {
                apiKeyCardY = it.positionInParent().y.toInt()
            },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = if (apiKeyBorderAlpha > 0.01f) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = apiKeyBorderAlpha))
            } else null
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = strings.googleAiSection,
                    style = MaterialTheme.typography.titleLarge
                )

                // API Key section
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.apiKey,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = strings.googleAiKeySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            haptic.tap()
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(AppIcons.OpenInNew, null, Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.openGoogleAiStudio)
                    }
                    OutlinedTextField(
                        value = apiKeyText,
                        onValueChange = { apiKeyText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(apiKeyFocusRequester),
                        label = { Text(strings.apiKey) },
                        placeholder = { Text("AIza...") },
                        singleLine = true,
                        visualTransformation = if (showKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = {
                                val next = !showKey
                                haptic.tap()
                                showKey = next
                            }) {
                                Icon(
                                    imageVector = if (showKey) AppIcons.VisibilityOff else AppIcons.Visibility,
                                    contentDescription = strings.toggleKeyVisibility
                                )
                            }
                        },
                        shape = RoundedCornerShape(16.dp)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                haptic.confirm()
                                onSaveApiKey(apiKeyText)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.saveKey)
                        }
                        OutlinedButton(
                            onClick = {
                                haptic.tap()
                                onTestApiKey(apiKeyText, settings.geminiModel)
                            },
                            enabled = !keyTestState.testing,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (keyTestState.testing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(strings.testKey)
                        }
                    }

                    if (keyTestState.success != null) {
                        val ok = keyTestState.success
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (ok) Icons.Rounded.CheckCircle else AppIcons.ErrorOutline,
                                contentDescription = null,
                                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = keyTestState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // AI Model section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.aiModelSection,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = {
                                haptic.tap()
                                onRefreshModels(apiKeyText)
                            },
                            enabled = !modelsLoading,
                            modifier = Modifier.size(32.dp)
                        ) {
                            if (modelsLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = strings.refreshModels,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (settings.cachedModels.isNotEmpty()) {
                        ModelPickerField(
                            label = strings.selectedModelLabel,
                            selectedModelId = settings.geminiModel,
                            models = settings.cachedModels,
                            quotaHitIds = quotaHitIds,
                            onSelectModel = onModelChange
                        )
                        Text(
                            text = strings.modelsAvailable(settings.cachedModels.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = strings.saveKeyToLoadModels,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${strings.currentModelPrefix}: ${settings.geminiModel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!modelsError.isNullOrBlank()) {
                        Text(
                            text = modelsError,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Simplified Usage & Quotas section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.usageTodayLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                haptic.tap()
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/usage"))
                                    context.startActivity(intent)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = strings.aiStudioShort,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = AppIcons.OpenInNew,
                                contentDescription = strings.openAiStudioQuotas,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    if (todayUsage.isEmpty()) {
                        Text(
                            text = strings.noUsageToday,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        todayUsage.forEach { stat ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stat.modelId,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        val totalTokens = stat.promptTokensToday + stat.outputTokensToday
                                        Text(
                                            text = strings.usageSummaryLine(stat.requestsToday, formatCompactCount(totalTokens)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (stat.quotaHitToday) {
                                        Text(
                                            text = strings.quotaHitBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.errorContainer)
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Commentary Persona Card (above Engine Accuracy)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.coachingVoiceSection, style = MaterialTheme.typography.titleLarge)
                Column(
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                ) {
                    val tones = CoachingTone.entries
                    tones.forEachIndexed { index, tone ->
                        val selected = settings.coachingTone == tone
                        SegmentedListItem(
                            checked = selected,
                            onCheckedChange = {
                                if (!selected) {
                                    haptic.toggle(true)
                                    onToneChange(tone)
                                }
                            },
                            shapes = ListItemDefaults.segmentedShapes(
                                index = index,
                                count = tones.size
                            ),
                            colors = ListItemDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            supportingContent = {
                                Text(
                                    text = strings.toneDescription(tone),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            trailingContent = {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            content = {
                                Text(
                                    text = strings.toneName(tone),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }

        // 4. Combined Engine Accuracy + Accuracy Style Card
        EngineAccuracyPanel(
            depth = settings.stockfishDepth,
            evaluationMode = settings.evaluationMode,
            useCustomEngine = settings.useCustomEngine,
            benchmarkNps = settings.benchmarkNps,
            benchmarkRunning = benchmarkRunning,
            benchmarkResult = benchmarkResult,
            benchmarkError = benchmarkError,
            onUseRecommendedEngine = onUseRecommendedEngine,
            onEnableCustomEngine = onEnableCustomEngine,
            onEvaluationModeChange = onEvaluationModeChange,
            onDepthChange = onDepthChange,
            onRunBenchmark = onRunBenchmark,
            engineInfoText = "${settings.engineVersionName} • ${settings.engineNnueName}",
            headerContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.engineModelHeader,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val variants = EngineVariant.entries
                        variants.forEachIndexed { index, v ->
                            val selected = settings.engineVariant == v
                            val label = if (v == EngineVariant.LITE) {
                                strings.engineLiteTitle
                            } else {
                                strings.engineFullTitle
                            }
                            SegmentedButton(
                                selected = selected,
                                onClick = {
                                    if (v == EngineVariant.FULL && !fullEngineDownloaded) {
                                        haptic.tap()
                                        onDownloadFullEngine()
                                    } else if (!selected) {
                                        haptic.toggle(true)
                                        onSelectEngineVariant(v)
                                    }
                                },
                                enabled = !engineDownloadState.downloading,
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = variants.size),
                                icon = {},
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }

                    if (engineDownloadState.downloading) {
                        val totalBytes = engineDownloadState.totalBytes.coerceAtLeast(1L)
                        val doneBytes = engineDownloadState.downloadedBytes.coerceAtLeast(0L)
                        val progressFraction = (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        val mbDone = (doneBytes / (1024L * 1024L)).toInt()
                        val mbTotal = (totalBytes / (1024L * 1024L)).toInt().coerceAtLeast(1)
                        LinearWavyProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.downloadingEngineProgress(mbDone, mbTotal),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = {
                                haptic.tap()
                                onCancelEngineDownload()
                            }) {
                                Text(strings.cancel)
                            }
                        }
                    } else if (!fullEngineDownloaded) {
                        OutlinedButton(
                            onClick = {
                                haptic.tap()
                                onDownloadFullEngine()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(AppIcons.Download, null, Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.downloadFullEngineBtn, maxLines = 1)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (settings.engineVariant == EngineVariant.FULL) {
                                    strings.engineFullReadyNotice
                                } else {
                                    strings.engineLiteActiveNotice
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                haptic.tap()
                                onDeleteFullEngine()
                            }) {
                                Text(
                                    text = strings.deleteFullEngineBtn,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (!engineDownloadState.error.isNullOrBlank()) {
                        Text(
                            text = engineDownloadState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            },
            footerContent = {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.accuracyStyleSection,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val flavors = AccuracyFlavor.entries
                        flavors.forEachIndexed { index, flavor ->
                            SegmentedButton(
                                selected = settings.accuracyFlavor == flavor,
                                onClick = {
                                    if (settings.accuracyFlavor != flavor) {
                                        haptic.toggle(true)
                                        onAccuracyFlavorChange(flavor)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = flavors.size),
                                icon = {},
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                label = {
                                    Text(
                                        text = strings.accuracyFlavorName(flavor),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                    Text(
                        text = strings.accuracyFlavorDescription(settings.accuracyFlavor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(onClick = {
                haptic.tap()
                onRunSetupAgain()
            }) {
                Text(strings.runSetupAgain)
            }
        }
        }
    }
}
