package com.tarc1n.fisherman.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

private val LocalSheetExcludedRects = compositionLocalOf<MutableMap<Any, Rect>?> { null }

/**
 * Prevents [SmoothBottomSheet] from stealing vertical drag-to-dismiss gestures that start
 * inside a nested scrollable view (such as a multi-line text field).
 */
fun Modifier.excludeFromSheetDrag(key: Any): Modifier = composed {
    val map = LocalSheetExcludedRects.current ?: return@composed this
    DisposableEffect(map, key) {
        onDispose { map.remove(key) }
    }
    this.onGloballyPositioned { coords ->
        map[key] = coords.boundsInRoot()
    }
}

/**
 * Jitter-free bottom sheet with a real-time, 1-to-1 scrim fade driven directly
 * by the sheet's translation offset in screen coordinates.
 *
 * Uses a stationary [PointerEventPass.Initial] gesture listener so dragging
 * down never oscillates with an inner [ScrollState] coordinate frame.
 */
@Composable
fun SmoothBottomSheet(
    onDismiss: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val offsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var sheetWidthPx by remember { mutableFloatStateOf(0f) }
    var wrapperHeightPx by remember { mutableFloatStateOf(0f) }
    var wrapperWidthPx by remember { mutableFloatStateOf(0f) }
    var ready by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    val excludedRects = remember { mutableStateMapOf<Any, Rect>() }
    var wrapperTopLeftInRoot by remember { mutableStateOf(Offset.Zero) }

    val handleZonePx = with(density) { 48.dp.toPx() }
    val dismissVelocityPx = with(density) { 900.dp.toPx() }

    // Animate in smoothly once the sheet height is known.
    LaunchedEffect(Unit) {
        val h = snapshotFlow { sheetHeightPx }.first { it > 0f }
        offsetY.snapTo(h)
        ready = true
        offsetY.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val animateDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                val target = sheetHeightPx.coerceAtLeast(1f)
                offsetY.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
                currentOnDismiss()
            }
        }
    }

    BackHandler(enabled = true) {
        animateDismiss()
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Real-time 1-to-1 scrim darkness driven in draw phase (zero recomposition per frame).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val progress = if (!ready || sheetHeightPx <= 0f) {
                        0f
                    } else {
                        (1f - (offsetY.value / sheetHeightPx)).coerceIn(0f, 1f)
                    }
                    drawRect(Color.Black.copy(alpha = 0.60f * progress))
                }
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { animateDismiss() }
        )

        // Stationary screen-coordinate drag wrapper so pointer deltas never oscillate.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    wrapperTopLeftInRoot = it.positionInRoot()
                }
                .onSizeChanged {
                    wrapperWidthPx = it.width.toFloat()
                    wrapperHeightPx = it.height.toFloat()
                }
                .pointerInput(scrollState) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        if (isDismissing || !ready || sheetHeightPx <= 0f) return@awaitEachGesture

                        val downInRoot = Offset(
                            wrapperTopLeftInRoot.x + down.position.x,
                            wrapperTopLeftInRoot.y + down.position.y
                        )
                        if (excludedRects.values.any { it.contains(downInRoot) }) {
                            return@awaitEachGesture
                        }

                        val sheetTopY = (wrapperHeightPx - sheetHeightPx) + offsetY.value
                        val sheetLeftX = (wrapperWidthPx - sheetWidthPx) / 2f
                        val sheetRightX = sheetLeftX + sheetWidthPx
                        val startedInsideSheet = down.position.y >= sheetTopY &&
                            (sheetWidthPx <= 0f || down.position.x in sheetLeftX..sheetRightX)
                        if (!startedInsideSheet) return@awaitEachGesture

                        val startedOnHandle = down.position.y <= sheetTopY + handleZonePx
                        var totalDx = 0f
                        var totalDy = 0f
                        var dragOffset = offsetY.value
                        var decided = false
                        var isDraggingSheet = false
                        var isHorizontal = false
                        var crossedDismissThreshold = false

                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                        var lastPointerId = down.id

                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == lastPointerId }
                                ?: event.changes.firstOrNull()
                                ?: break
                            lastPointerId = change.id

                            if (!change.pressed) {
                                if (isDraggingSheet) {
                                    change.consume()
                                    haptic.gestureEnd()
                                    val velocityY = velocityTracker.calculateVelocity().y
                                    if (dragOffset > sheetHeightPx * 0.28f || velocityY > dismissVelocityPx) {
                                        animateDismiss()
                                    } else {
                                        scope.launch {
                                            offsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.88f,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                    }
                                }
                                break
                            }

                            val delta = change.positionChange()
                            val frameDy = delta.y
                            val frameDx = delta.x
                            totalDx += frameDx
                            totalDy += frameDy
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            if (!decided) {
                                if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                                    if (abs(totalDx) >= abs(totalDy)) {
                                        // Let horizontal sliders and chips own this gesture cleanly.
                                        isHorizontal = true
                                        decided = true
                                    } else if (startedOnHandle || offsetY.value > 0f || (totalDy > 0f && scrollState.value == 0)) {
                                        isDraggingSheet = true
                                        dragOffset = offsetY.value
                                        decided = true
                                    } else {
                                        // Scrolling inner content first; stay open to hand off if user pulls back to top.
                                        decided = true
                                    }
                                }
                            } else if (!isDraggingSheet && !isHorizontal) {
                                if (frameDy > 0f && scrollState.value == 0) {
                                    isDraggingSheet = true
                                    dragOffset = offsetY.value
                                }
                            }

                            if (isDraggingSheet) {
                                change.consume()
                                dragOffset = (dragOffset + frameDy).coerceAtLeast(0f)
                                val pastThreshold = dragOffset > sheetHeightPx * 0.28f
                                if (pastThreshold && !crossedDismissThreshold) {
                                    crossedDismissThreshold = true
                                    haptic.thresholdCross()
                                } else if (!pastThreshold && crossedDismissThreshold) {
                                    crossedDismissThreshold = false
                                }
                                val targetSnap = dragOffset
                                scope.launch {
                                    offsetY.snapTo(targetSnap)
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 28.dp)
                    .imePadding()
                    .graphicsLayer {
                        alpha = if (ready) 1f else 0f
                        translationY = offsetY.value.coerceAtLeast(0f)
                    }
                    .onSizeChanged { size ->
                        if (size.width > 0) {
                            sheetWidthPx = size.width.toFloat()
                        }
                        if (size.height > 0) {
                            sheetHeightPx = size.height.toFloat()
                        }
                    }
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { /* Absorb taps inside sheet so they don't hit the scrim */ },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Centered Material drag handle
                    Box(
                        modifier = Modifier
                            .padding(top = 12.dp, bottom = 8.dp)
                            .width(32.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    )
                    CompositionLocalProvider(LocalSheetExcludedRects provides excludedRects) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            content = { content(animateDismiss) }
                        )
                    }
                }
            }
        }
    }
}
