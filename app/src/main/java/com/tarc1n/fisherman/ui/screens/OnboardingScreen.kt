package com.tarc1n.fisherman.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tarc1n.fisherman.R
import com.tarc1n.fisherman.data.AppLanguage
import com.tarc1n.fisherman.data.CoachingTone
import com.tarc1n.fisherman.data.EngineVariant
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.data.UserSettings
import com.tarc1n.fisherman.engine.DeviceBenchmarkResult
import com.tarc1n.fisherman.ui.EngineDownloadState
import com.tarc1n.fisherman.ui.KeyTestState
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.components.EngineAccuracyControls
import com.tarc1n.fisherman.ui.components.ModelPickerField
import com.tarc1n.fisherman.ui.components.confirm
import com.tarc1n.fisherman.ui.components.tap
import com.tarc1n.fisherman.ui.components.toggle
import com.tarc1n.fisherman.ui.formatCompactCount
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings

private const val TOTAL_ONBOARDING_STEPS = 5

@Composable
fun OnboardingScreen(
    settings: UserSettings,
    initialApiKey: String,
    keyTestState: KeyTestState,
    benchmarkRunning: Boolean,
    benchmarkResult: DeviceBenchmarkResult?,
    benchmarkError: String?,
    fullEngineDownloaded: Boolean = false,
    engineDownloadState: EngineDownloadState = EngineDownloadState(),
    modelsLoading: Boolean,
    onLanguageChange: (AppLanguage) -> Unit,
    onSelectEngineVariant: (EngineVariant) -> Unit = {},
    onDownloadFullEngine: () -> Unit = {},
    onCancelEngineDownload: () -> Unit = {},
    onToneChange: (CoachingTone) -> Unit,
    onDepthChange: (Int) -> Unit,
    onEvaluationModeChange: (EvaluationMode) -> Unit,
    onUseRecommendedEngine: () -> Unit,
    onEnableCustomEngine: () -> Unit,
    onRunBenchmark: () -> Unit,
    onVerifyKeyAndLoadModels: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onFinish: (apiKeyToSave: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    var step by remember { mutableIntStateOf(0) }
    var apiKeyText by remember(initialApiKey) { mutableStateOf(initialApiKey) }
    var showKey by remember { mutableStateOf(false) }

    var lastBenchmarkedVariant by remember { mutableStateOf<EngineVariant?>(null) }
    LaunchedEffect(step, settings.engineVariant) {
        if (step == 2 && !benchmarkRunning &&
            (settings.recommendedDepth == null || (benchmarkResult == null && lastBenchmarkedVariant != settings.engineVariant) || lastBenchmarkedVariant != settings.engineVariant)
        ) {
            lastBenchmarkedVariant = settings.engineVariant
            onRunBenchmark()
        }
    }

    Scaffold { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
            // Subtle step indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 0.4.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = strings.stepCounter(step + 1, TOTAL_ONBOARDING_STEPS),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(TOTAL_ONBOARDING_STEPS) { idx ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (idx <= step) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "onboardingStep"
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (currentStep) {
                            0 -> WelcomeLanguageStep(
                                selectedLanguage = settings.language,
                                onSelectLanguage = onLanguageChange
                            )
                            1 -> EngineChoiceStep(
                                selectedVariant = settings.engineVariant,
                                fullEngineDownloaded = fullEngineDownloaded,
                                downloadState = engineDownloadState,
                                onSelectVariant = onSelectEngineVariant,
                                onDownloadFull = onDownloadFullEngine,
                                onCancelDownload = onCancelEngineDownload
                            )
                            2 -> DepthStep(
                                selectedDepth = settings.stockfishDepth,
                                evaluationMode = settings.evaluationMode,
                                useCustomEngine = settings.useCustomEngine,
                                recommendedDepth = settings.recommendedDepth,
                                benchmarkNps = settings.benchmarkNps,
                                benchmarkRunning = benchmarkRunning,
                                benchmarkResult = benchmarkResult,
                                benchmarkError = benchmarkError,
                                onDepthChange = onDepthChange,
                                onEvaluationModeChange = onEvaluationModeChange,
                                onUseRecommendedEngine = onUseRecommendedEngine,
                                onEnableCustomEngine = onEnableCustomEngine,
                                onRunBenchmark = onRunBenchmark
                            )
                            3 -> ApiKeyStep(
                                apiKey = apiKeyText,
                                showKey = showKey,
                                settings = settings,
                                keyTestState = keyTestState,
                                modelsLoading = modelsLoading,
                                onApiKeyChange = { apiKeyText = it },
                                onToggleShowKey = { showKey = !showKey },
                                onVerifyAndLoad = { onVerifyKeyAndLoadModels(apiKeyText) },
                                onModelChange = onModelChange
                            )
                            4 -> ToneStep(
                                selectedTone = settings.coachingTone,
                                onSelectTone = onToneChange
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) {
                    TextButton(onClick = {
                        haptic.tap()
                        step--
                    }) {
                        Text(strings.back)
                    }
                } else {
                    TextButton(onClick = {
                        haptic.tap()
                        onFinish(apiKeyText)
                    }) {
                        Text(strings.skip)
                    }
                }

                if (step == 3 && apiKeyText.isBlank()) {
                    Button(
                        onClick = {
                            haptic.confirm()
                            onFinish("")
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(strings.skip, modifier = Modifier.padding(horizontal = 12.dp))
                    }
                } else if (step < TOTAL_ONBOARDING_STEPS - 1) {
                    Button(
                        onClick = {
                            haptic.tap()
                            step++
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(strings.continueLabel, modifier = Modifier.padding(horizontal = 12.dp))
                    }
                } else {
                    Button(
                        onClick = {
                            haptic.confirm()
                            onFinish(apiKeyText)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(strings.getStarted, modifier = Modifier.padding(horizontal = 12.dp))
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun OnboardingHeroBadge(
    content: @Composable BoxScope.() -> Unit
) {
    Spacer(modifier = Modifier.height(12.dp))
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
        content = content
    )
    Spacer(modifier = Modifier.height(20.dp))
}

@Composable
private fun WelcomeLanguageStep(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    OnboardingHeroBadge {
        Image(
            painter = painterResource(R.drawable.ic_fisherman_logo),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer),
            modifier = Modifier.fillMaxSize()
        )
    }
    Text(
        text = strings.welcomeTitle,
        style = MaterialTheme.typography.displaySmall,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = strings.welcomeSubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(28.dp))

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppLanguage.entries.forEach { lang ->
            val selected = lang == selectedLanguage
            val sub = if (lang == AppLanguage.ENGLISH) {
                strings.englishSubtitle
            } else {
                strings.turkishSubtitle
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable {
                        if (selectedLanguage != lang) {
                            haptic.toggle(true)
                            onSelectLanguage(lang)
                        }
                    },
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.Language,
                        contentDescription = null,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = lang.nativeName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineChoiceStep(
    selectedVariant: EngineVariant,
    fullEngineDownloaded: Boolean,
    downloadState: EngineDownloadState,
    onSelectVariant: (EngineVariant) -> Unit,
    onDownloadFull: () -> Unit,
    onCancelDownload: () -> Unit
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    OnboardingHeroBadge {
        Icon(
            imageVector = AppIcons.Memory,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(40.dp)
        )
    }
    Text(
        text = strings.onboardingEngineTitle,
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = strings.onboardingEngineSubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(24.dp))

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        EngineVariant.entries.forEach { variant ->
            val isFull = variant == EngineVariant.FULL
            val selected = selectedVariant == variant
            val title = if (isFull) strings.engineFullTitle else strings.engineLiteTitle
            val description = if (isFull) strings.engineFullDesc else strings.engineLiteDesc
            val badge = when {
                !isFull -> strings.engineLiteBadge
                fullEngineDownloaded -> strings.engineFullDownloadedBadge
                else -> strings.engineFullSizeBadge
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable(enabled = !downloadState.downloading) {
                        if (isFull && !fullEngineDownloaded) {
                            haptic.tap()
                            onDownloadFull()
                        } else if (!selected) {
                            haptic.toggle(true)
                            onSelectVariant(variant)
                        }
                    },
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected || !isFull || fullEngineDownloaded) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (selected || !isFull || fullEngineDownloaded) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            }
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (isFull && downloadState.downloading) {
                        val totalBytes = downloadState.totalBytes.coerceAtLeast(1L)
                        val doneBytes = downloadState.downloadedBytes.coerceAtLeast(0L)
                        val fraction = (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        val mbDone = (doneBytes / (1024L * 1024L)).toInt()
                        val mbTotal = (totalBytes / (1024L * 1024L)).toInt().coerceAtLeast(1)
                        LinearWavyProgressIndicator(
                            progress = { fraction },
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
                                onCancelDownload()
                            }) {
                                Text(strings.cancel)
                            }
                        }
                    } else if (isFull && !fullEngineDownloaded) {
                        OutlinedButton(
                            onClick = {
                                haptic.tap()
                                onDownloadFull()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(AppIcons.Download, null, Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.downloadFullEngineBtn, maxLines = 1)
                        }
                    }

                    if (isFull && !downloadState.error.isNullOrBlank()) {
                        Text(
                            text = downloadState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToneStep(
    selectedTone: CoachingTone,
    onSelectTone: (CoachingTone) -> Unit
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    OnboardingHeroBadge {
        Icon(
            imageVector = AppIcons.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(40.dp)
        )
    }
    Text(
        text = strings.chooseCoachTitle,
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = strings.chooseCoachSubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(24.dp))

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CoachingTone.entries.filter { it.showInOnboarding }.forEach { tone ->
            val selected = tone == selectedTone
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable {
                        if (selectedTone != tone) {
                            haptic.toggle(true)
                            onSelectTone(tone)
                        }
                    },
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.toneName(tone),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.toneDescription(tone),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DepthStep(
    selectedDepth: Int,
    evaluationMode: EvaluationMode,
    useCustomEngine: Boolean,
    recommendedDepth: Int?,
    benchmarkNps: Long?,
    benchmarkRunning: Boolean,
    benchmarkResult: DeviceBenchmarkResult?,
    benchmarkError: String?,
    onDepthChange: (Int) -> Unit,
    onEvaluationModeChange: (EvaluationMode) -> Unit,
    onUseRecommendedEngine: () -> Unit,
    onEnableCustomEngine: () -> Unit,
    onRunBenchmark: () -> Unit
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    OnboardingHeroBadge {
        Icon(
            imageVector = AppIcons.Speed,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(40.dp)
        )
    }
    Text(
        text = strings.engineAccuracyHeader,
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = strings.engineDepthSubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(20.dp))

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                benchmarkRunning -> {
                    Text(
                        text = strings.testingDeviceSpeed,
                        style = MaterialTheme.typography.titleMedium
                    )
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                benchmarkError != null -> {
                    Text(
                        text = benchmarkError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                recommendedDepth != null -> {
                    val speedSummary = strings.benchmarkSummaryForDepth(recommendedDepth)
                    val npsVal = benchmarkResult?.nps ?: benchmarkNps
                    Text(
                        text = strings.recommendedSetupLabel(recommendedDepth),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (npsVal != null && npsVal > 0L) {
                        Text(
                            text = "${strings.speedNodesPerSec(formatCompactCount(npsVal))} • $speedSummary",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Text(
                            text = speedSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    Text(
                        text = strings.notTestedYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    haptic.tap()
                    onRunBenchmark()
                },
                enabled = !benchmarkRunning
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (recommendedDepth != null) strings.reTest else strings.runSpeedTest)
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = !useCustomEngine,
            onClick = {
                if (useCustomEngine) {
                    haptic.toggle(true)
                    onUseRecommendedEngine()
                }
            },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            label = { Text(strings.presetRecommended, maxLines = 1) }
        )
        SegmentedButton(
            selected = useCustomEngine,
            onClick = {
                if (!useCustomEngine) {
                    haptic.toggle(true)
                    onEnableCustomEngine()
                }
            },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            label = { Text(strings.presetCustom, maxLines = 1) }
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    AnimatedContent(
        targetState = useCustomEngine,
        transitionSpec = {
            fadeIn() togetherWith fadeOut() using SizeTransform(clip = false)
        },
        label = "onboardingEngineMode"
    ) { custom ->
        if (!custom) {
            Text(
                text = strings.recommendedEngineNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                EngineAccuracyControls(
                    evaluationMode = evaluationMode,
                    onEvaluationModeChange = onEvaluationModeChange,
                    depth = selectedDepth,
                    onDepthChange = onDepthChange,
                    showMainHeader = false,
                    modifier = Modifier.padding(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ApiKeyStep(
    apiKey: String,
    showKey: Boolean,
    settings: UserSettings,
    keyTestState: KeyTestState,
    modelsLoading: Boolean,
    onApiKeyChange: (String) -> Unit,
    onToggleShowKey: () -> Unit,
    onVerifyAndLoad: () -> Unit,
    onModelChange: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    OnboardingHeroBadge {
        Icon(
            imageVector = AppIcons.Cloud,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(40.dp)
        )
    }
    Text(
        text = strings.apiKeyTitle,
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = strings.apiKeySubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(14.dp))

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

    Spacer(modifier = Modifier.height(14.dp))

    OutlinedTextField(
        value = apiKey,
        onValueChange = onApiKeyChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(strings.apiKey) },
        placeholder = { Text("AIza...") },
        singleLine = true,
        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = {
                haptic.tap()
                onToggleShowKey()
            }) {
                Icon(
                    imageVector = if (showKey) AppIcons.VisibilityOff else AppIcons.Visibility,
                    contentDescription = strings.toggleKeyVisibility
                )
            }
        },
        shape = RoundedCornerShape(16.dp)
    )

    Spacer(modifier = Modifier.height(12.dp))

    OutlinedButton(
        onClick = {
            haptic.tap()
            onVerifyAndLoad()
        },
        enabled = !keyTestState.testing && !modelsLoading && apiKey.isNotBlank(),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (keyTestState.testing || modelsLoading) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(strings.verifyAndLoadModels)
    }

    if (keyTestState.success != null) {
        Spacer(modifier = Modifier.height(10.dp))
        val ok = keyTestState.success
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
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

    if (settings.cachedModels.isNotEmpty()) {
        Spacer(modifier = Modifier.height(20.dp))
        ModelPickerField(
            label = strings.modelLabel,
            selectedModelId = settings.geminiModel,
            models = settings.cachedModels,
            onSelectModel = onModelChange
        )
    }
}
