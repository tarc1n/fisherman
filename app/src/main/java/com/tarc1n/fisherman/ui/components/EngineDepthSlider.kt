package com.tarc1n.fisherman.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Label
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.engine.DeviceBenchmarkResult
import com.tarc1n.fisherman.ui.formatCompactCount
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings
import kotlin.math.roundToInt

/**
 * Shared Engine Accuracy card matching the Settings layout:
 * Engine Accuracy + badge -> [Recommended | Custom] -> note or custom controls ->
 * optional benchmark progress/error -> speed readout + Test Device button.
 */
@Composable
fun EngineAccuracyPanel(
    depth: Int,
    evaluationMode: EvaluationMode,
    useCustomEngine: Boolean,
    benchmarkNps: Long?,
    benchmarkRunning: Boolean,
    benchmarkResult: DeviceBenchmarkResult?,
    benchmarkError: String? = null,
    onUseRecommendedEngine: () -> Unit,
    onEnableCustomEngine: () -> Unit,
    onEvaluationModeChange: (EvaluationMode) -> Unit,
    onDepthChange: (Int) -> Unit,
    onRunBenchmark: () -> Unit,
    engineInfoText: String? = null,
    inlineEngineBadgeText: String? = null,
    showBenchmarkControls: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier: Modifier = Modifier,
    headerContent: (@Composable ColumnScope.() -> Unit)? = null,
    footerContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = strings.engineAccuracyHeader,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!inlineEngineBadgeText.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Icon(
                                imageVector = AppIcons.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = inlineEngineBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.engineSummaryBadge(depth, evaluationMode),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }

            if (!engineInfoText.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = engineInfoText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            headerContent?.invoke(this)

            Column(modifier = Modifier.fillMaxWidth()) {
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

                if (!showBenchmarkControls) {
                    AnimatedVisibility(
                        visible = useCustomEngine,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                        label = "engineAccuracyCustomExpand"
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            EngineAccuracyControls(
                                evaluationMode = evaluationMode,
                                onEvaluationModeChange = onEvaluationModeChange,
                                depth = depth,
                                onDepthChange = onDepthChange,
                                showMainHeader = false
                            )
                        }
                    }
                }
            }

            if (showBenchmarkControls) {
                AnimatedContent(
                    targetState = useCustomEngine,
                    transitionSpec = {
                        fadeIn() togetherWith fadeOut() using SizeTransform(clip = false)
                    },
                    label = "engineAccuracyPreset"
                ) { custom ->
                    if (!custom) {
                        Text(
                            text = strings.recommendedEngineNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        EngineAccuracyControls(
                            evaluationMode = evaluationMode,
                            onEvaluationModeChange = onEvaluationModeChange,
                            depth = depth,
                            onDepthChange = onDepthChange,
                            showMainHeader = false
                        )
                    }
                }

                if (benchmarkRunning) {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (!benchmarkError.isNullOrBlank()) {
                    Text(
                        text = benchmarkError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val nps = benchmarkResult?.nps ?: benchmarkNps
                    val speedText = when {
                        benchmarkRunning -> strings.testingDeviceSpeed
                        nps != null && nps > 0L -> strings.speedWithLabel(formatCompactCount(nps))
                        else -> strings.notTestedYet
                    }
                    Text(
                        text = speedText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            haptic.tap()
                            onRunBenchmark()
                        },
                        enabled = !benchmarkRunning
                    ) {
                        if (benchmarkRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(AppIcons.Speed, null, Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.testDevice, maxLines = 1)
                    }
                }
            }

            footerContent?.invoke(this)
        }
    }
}

/**
 * Full Engine Accuracy control block following the hierarchy:
 * Engine Accuracy -> Evaluation Mode [Static | Dynamic] + explanation ->
 * Evaluation Depth (or Minimum Evaluation Depth) + slider (10..22) + explanation.
 */
@Composable
fun EngineAccuracyControls(
    evaluationMode: EvaluationMode,
    onEvaluationModeChange: (EvaluationMode) -> Unit,
    depth: Int,
    onDepthChange: (Int) -> Unit,
    showMainHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val isDynamic = evaluationMode == EvaluationMode.DYNAMIC

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showMainHeader) {
            Text(
                text = strings.engineAccuracyHeader,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = strings.evaluationModeHeader,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = EvaluationMode.entries
                modes.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = evaluationMode == mode,
                        onClick = {
                            if (evaluationMode != mode) {
                                haptic.toggle(true)
                                onEvaluationModeChange(mode)
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                        label = {
                            Text(
                                text = strings.evaluationModeName(mode),
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            Text(
                text = if (isDynamic) strings.modeDynamicExplanation else strings.modeStaticExplanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        EngineDepthSlider(
            depth = depth,
            onDepthChange = onDepthChange,
            headerLabel = if (isDynamic) strings.minEvalDepthHeader else strings.evalDepthHeader,
            isDynamic = isDynamic
        )
    }
}

/**
 * Material 3 Expressive discrete slider (10..22) with spring-animated magnetic snapping
 * to stop indicators, a floating M3 [Label] tooltip above the thumb, and per-step haptics.
 */
@Composable
fun EngineDepthSlider(
    depth: Int,
    onDepthChange: (Int) -> Unit,
    headerLabel: String? = null,
    isDynamic: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val clamped = depth.coerceIn(10, 22)
    val currentDepth by rememberUpdatedState(clamped)
    val interactionSource = remember { MutableInteractionSource() }

    val sliderState = rememberSliderState(
        value = clamped.toFloat(),
        steps = 11,
        valueRange = 10f..22f
    )
    // Disable hard jump auto-snapping so the thumb glides magnetically with the M3E spatial spring.
    sliderState.shouldAutoSnap = false
    sliderState.onValueChange = { raw ->
        val next = raw.roundToInt().coerceIn(10, 22)
        if (next != currentDepth) {
            haptic.tick()
            onDepthChange(next)
        }
    }

    val animatedValue by animateFloatAsState(
        targetValue = clamped.toFloat(),
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "depthMagnetSnap"
    )
    LaunchedEffect(animatedValue) {
        sliderState.value = animatedValue
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (headerLabel != null) {
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val depthLabel = if (isDynamic) "${strings.depthReadout(clamped)}+" else strings.depthReadout(clamped)
            Text(
                text = depthLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = strings.depthTierLabel(clamped),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Slider(
            state = sliderState,
            interactionSource = interactionSource,
            thumb = {
                Label(
                    label = {
                        PlainTooltip(
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.wrapContentWidth()
                        ) {
                            Text(
                                text = if (isDynamic) "${clamped}+" else "$clamped",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    },
                    interactionSource = interactionSource
                ) {
                    SliderDefaults.Thumb(interactionSource = interactionSource)
                }
            },
            track = { state ->
                SliderDefaults.Track(sliderState = state)
            },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.depthSliderFaster,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = strings.depthSliderStronger,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = strings.depthExplanation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (clamped >= 21) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = strings.depthSlowWarning,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
