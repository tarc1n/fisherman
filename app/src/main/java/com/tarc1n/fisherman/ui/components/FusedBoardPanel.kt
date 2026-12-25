package com.tarc1n.fisherman.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tarc1n.fisherman.chess.CapturedPieceEvent
import com.tarc1n.fisherman.chess.Piece
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceTracker
import com.tarc1n.fisherman.chess.PieceType
import com.tarc1n.fisherman.chess.PlySnapshot
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.data.EngineEval
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

enum class CaptureFlightPhase {
    WAITING_FOR_IMPACT,
    KNOCK_OFF,
    ARCING_TO_TRAY
}

data class CaptureFlightItem(
    val id: Long,
    val event: CapturedPieceEvent,
    val direction: Float,
    val impactDelayMs: Long = 0L,
    val staggerDelayMs: Long = 0L,
    val phase: CaptureFlightPhase = if (impactDelayMs > 0L) {
        CaptureFlightPhase.WAITING_FOR_IMPACT
    } else {
        CaptureFlightPhase.KNOCK_OFF
    },
    val nodeId: Int = -1
)

object CapturedTrayLayout {
    const val ICON_SIZE_DP = 20f
    const val GROUP_GAP_DP = 2f
    const val TRAY_PILL_H_PADDING_DP = 6f
    const val NORMAL_STEP_DP = 8f
    const val COMPACT_STEP_DP = 5f

    data class KeyedPieceSlot(
        val type: PieceType,
        val ordinal: Int,
        val offsetXDp: Float,
        val index: Int
    )

    data class StripLayout(
        val slots: List<KeyedPieceSlot>,
        val totalWidthDp: Float
    )

    fun computeStripLayout(
        orderedPieces: List<PieceType>,
        assignOrdinalsRightToLeft: Boolean
    ): StripLayout {
        if (orderedPieces.isEmpty()) {
            return StripLayout(slots = emptyList(), totalWidthDp = 0f)
        }
        val stepDp = if (orderedPieces.size >= 9) COMPACT_STEP_DP else NORMAL_STEP_DP

        val offsets = FloatArray(orderedPieces.size)
        var x = 0f
        offsets[0] = 0f
        for (i in 1 until orderedPieces.size) {
            x += if (orderedPieces[i] == orderedPieces[i - 1]) {
                stepDp
            } else {
                ICON_SIZE_DP + GROUP_GAP_DP
            }
            offsets[i] = x
        }

        val ordinals = IntArray(orderedPieces.size)
        val seen = HashMap<PieceType, Int>()
        val indices = if (assignOrdinalsRightToLeft) {
            orderedPieces.indices.reversed()
        } else {
            orderedPieces.indices
        }
        for (i in indices) {
            val type = orderedPieces[i]
            val ord = seen[type] ?: 0
            ordinals[i] = ord
            seen[type] = ord + 1
        }

        val slots = orderedPieces.indices.map { i ->
            KeyedPieceSlot(
                type = orderedPieces[i],
                ordinal = ordinals[i],
                offsetXDp = offsets[i],
                index = i
            )
        }
        val totalWidthDp = offsets.last() + ICON_SIZE_DP
        return StripLayout(slots = slots, totalWidthDp = totalWidthDp)
    }

    fun insertionSlotIndex(
        orderedPieces: List<PieceType>,
        capturedType: PieceType,
        isBlackMirrored: Boolean
    ): Int {
        return if (isBlackMirrored) {
            orderedPieces.indexOfFirst { it == capturedType }
        } else {
            orderedPieces.indexOfLast { it == capturedType }
        }
    }

    fun removePiecesByCounts(
        pieces: List<PieceType>,
        countsToRemove: Map<PieceType, Int>
    ): List<PieceType> {
        if (countsToRemove.isEmpty() || pieces.isEmpty()) return pieces
        val remaining = countsToRemove.toMutableMap()
        val out = ArrayList<PieceType>(pieces.size)
        for (type in pieces) {
            val rem = remaining[type] ?: 0
            if (rem > 0) {
                remaining[type] = rem - 1
            } else {
                out.add(type)
            }
        }
        return out
    }

    fun computeHiddenIndices(
        orderedPieces: List<PieceType>,
        phase2Counts: Map<PieceType, Int>,
        isBlackMirrored: Boolean
    ): Set<Int> {
        if (phase2Counts.isEmpty() || orderedPieces.isEmpty()) return emptySet()
        val hidden = HashSet<Int>()
        for ((type, count) in phase2Counts) {
            if (count <= 0) continue
            val matching = orderedPieces.indices.filter { orderedPieces[it] == type }
            val chosen = if (isBlackMirrored) {
                matching.take(count)
            } else {
                matching.takeLast(count)
            }
            hidden.addAll(chosen)
        }
        return hidden
    }

    fun assignTargetSlotIndices(
        orderedPieces: List<PieceType>,
        activeFlightsForSide: List<CaptureFlightItem>,
        isBlackMirrored: Boolean
    ): Map<Long, Int> {
        if (activeFlightsForSide.isEmpty() || orderedPieces.isEmpty()) return emptyMap()
        val result = HashMap<Long, Int>(activeFlightsForSide.size)
        val byType = activeFlightsForSide.groupBy { it.event.piece.type }
        for ((type, flights) in byType) {
            val matching = orderedPieces.indices.filter { orderedPieces[it] == type }
            if (matching.isEmpty()) continue
            val sortedFlights = flights.sortedBy { it.id }
            val slots = if (isBlackMirrored) {
                matching.take(sortedFlights.size).reversed()
            } else {
                matching.takeLast(sortedFlights.size)
            }
            for (i in sortedFlights.indices) {
                val targetIndex = if (i < slots.size) {
                    slots[i]
                } else {
                    if (isBlackMirrored) matching.first() else matching.last()
                }
                result[sortedFlights[i].id] = targetIndex
            }
        }
        return result
    }
}

/**
 * Combined captured-pieces tray, fused EvalBar + ChessBoardView container,
 * and unclipped solid concurrent two-phase capture flight animation overlay.
 */
@Composable
fun FusedBoardPanel(
    fen: String,
    eval: EngineEval,
    lastMove: AnalyzedMove?,
    snapshot: PlySnapshot,
    currentPly: Int,
    flipped: Boolean,
    boardTheme: BoardThemeId,
    showBestMoveArrow: Boolean,
    fastAnimation: Boolean,
    animationMode: BoardAnimationMode = BoardAnimationMode.FULL,
    activeFlights: List<CaptureFlightItem>,
    onFlightPhaseChange: (Long, CaptureFlightPhase) -> Unit,
    onFlightComplete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    FusedBoardFrame(
        eval = eval,
        snapshot = snapshot,
        currentPly = currentPly,
        flipped = flipped,
        animationMode = animationMode,
        activeFlights = activeFlights,
        onFlightPhaseChange = onFlightPhaseChange,
        onFlightComplete = onFlightComplete,
        modifier = modifier
    ) { waitingCaptures, fadingCaptures, boardModifier ->
        ChessBoardView(
            fen = fen,
            lastMove = lastMove,
            flipped = flipped,
            boardTheme = boardTheme,
            showBestMoveArrow = showBestMoveArrow,
            trackedPieces = snapshot.pieces,
            fastAnimation = fastAnimation,
            waitingCaptures = waitingCaptures,
            animationMode = animationMode,
            fadingCaptures = fadingCaptures,
            onFadingCaptureComplete = onFlightComplete,
            shape = RectangleShape,
            modifier = boardModifier
        )
    }
}

@Composable
fun FusedBoardFrame(
    eval: EngineEval,
    snapshot: PlySnapshot,
    currentPly: Int,
    flipped: Boolean,
    animationMode: BoardAnimationMode = BoardAnimationMode.FULL,
    activeFlights: List<CaptureFlightItem>,
    onFlightPhaseChange: (Long, CaptureFlightPhase) -> Unit,
    onFlightComplete: (Long) -> Unit,
    modifier: Modifier = Modifier,
    boardContent: @Composable (
        waitingCaptures: List<CapturedPieceEvent>,
        fadingCaptures: List<CaptureFlightItem>,
        boardModifier: Modifier
    ) -> Unit
) {
    val density = LocalDensity.current
    val isFull = animationMode == BoardAnimationMode.FULL
    val isReduced = animationMode == BoardAnimationMode.REDUCED
    val isDisabled = animationMode == BoardAnimationMode.DISABLED

    var panelRootOffset by remember { mutableStateOf(Offset.Zero) }
    var trayRootOffset by remember { mutableStateOf(Offset.Zero) }
    var trayWidthPx by remember { mutableFloatStateOf(0f) }
    var trayHeightPx by remember { mutableFloatStateOf(0f) }
    var boardRootOffset by remember { mutableStateOf(Offset.Zero) }
    var boardWidthPx by remember { mutableFloatStateOf(0f) }

    // Filter flights belonging to the current position or earlier so backward steps stay accurate.
    val visibleFlights = remember(activeFlights, currentPly, animationMode) {
        if (isDisabled) emptyList() else activeFlights.filter { it.event.ply <= currentPly }
    }

    val whiteHoldCounts = HashMap<PieceType, Int>()
    val blackHoldCounts = HashMap<PieceType, Int>()
    val whitePhase2Counts = HashMap<PieceType, Int>()
    val blackPhase2Counts = HashMap<PieceType, Int>()
    var heldWhiteValue = 0
    var heldBlackValue = 0

    val waitingCaptures = remember(visibleFlights, animationMode) {
        if (!isFull) emptyList()
        else visibleFlights
            .filter { it.phase == CaptureFlightPhase.WAITING_FOR_IMPACT }
            .map { it.event }
    }

    if (isFull) {
        for (flight in visibleFlights) {
            val type = flight.event.piece.type
            if (flight.phase == CaptureFlightPhase.WAITING_FOR_IMPACT ||
                flight.phase == CaptureFlightPhase.KNOCK_OFF
            ) {
                if (flight.event.capturedBy == PieceColor.WHITE) {
                    whiteHoldCounts[type] = (whiteHoldCounts[type] ?: 0) + 1
                    heldWhiteValue += PieceTracker.pieceValue(type)
                } else {
                    blackHoldCounts[type] = (blackHoldCounts[type] ?: 0) + 1
                    heldBlackValue += PieceTracker.pieceValue(type)
                }
            } else {
                if (flight.event.capturedBy == PieceColor.WHITE) {
                    whitePhase2Counts[type] = (whitePhase2Counts[type] ?: 0) + 1
                } else {
                    blackPhase2Counts[type] = (blackPhase2Counts[type] ?: 0) + 1
                }
            }
        }
    }

    val displayedWhiteCaptures = CapturedTrayLayout.removePiecesByCounts(
        snapshot.capturedByWhite,
        whiteHoldCounts
    )
    val displayedBlackCaptures = CapturedTrayLayout.removePiecesByCounts(
        snapshot.capturedByBlack,
        blackHoldCounts
    )
    val adjustedMaterialAdv = snapshot.whiteMaterialAdvantage - heldWhiteValue + heldBlackValue
    val whiteAdv = adjustedMaterialAdv.takeIf { it > 0 } ?: 0
    val blackAdv = (-adjustedMaterialAdv).takeIf { it > 0 } ?: 0

    val whiteHiddenIndices = CapturedTrayLayout.computeHiddenIndices(
        orderedPieces = displayedWhiteCaptures,
        phase2Counts = whitePhase2Counts,
        isBlackMirrored = false
    )
    val blackOrderedDisplayed = displayedBlackCaptures.asReversed()
    val blackHiddenIndices = CapturedTrayLayout.computeHiddenIndices(
        orderedPieces = blackOrderedDisplayed,
        phase2Counts = blackPhase2Counts,
        isBlackMirrored = true
    )

    val whiteFinalLayout = CapturedTrayLayout.computeStripLayout(
        orderedPieces = snapshot.capturedByWhite,
        assignOrdinalsRightToLeft = false
    )
    val blackFinalOrdered = snapshot.capturedByBlack.asReversed()
    val blackFinalLayout = CapturedTrayLayout.computeStripLayout(
        orderedPieces = blackFinalOrdered,
        assignOrdinalsRightToLeft = true
    )
    val whiteTargetSlots = CapturedTrayLayout.assignTargetSlotIndices(
        orderedPieces = snapshot.capturedByWhite,
        activeFlightsForSide = activeFlights.filter { it.event.capturedBy == PieceColor.WHITE },
        isBlackMirrored = false
    )
    val blackTargetSlots = CapturedTrayLayout.assignTargetSlotIndices(
        orderedPieces = blackFinalOrdered,
        activeFlightsForSide = activeFlights.filter { it.event.capturedBy == PieceColor.BLACK },
        isBlackMirrored = true
    )

    val trayBg = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }

    val pillSpring = spring<androidx.compose.ui.unit.IntSize>(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessMediumLow
    )

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                panelRootOffset = coords.positionInRoot()
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Fixed-width tray box gives invariant outer anchors for White (left) and Black (right).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .padding(horizontal = 4.dp)
                    .onGloballyPositioned { coords ->
                        trayRootOffset = coords.positionInRoot()
                        trayWidthPx = coords.size.width.toFloat()
                        trayHeightPx = coords.size.height.toFloat()
                    }
            ) {
                // White's captured pieces (Black icons) on left.
                val whitePillVisible = displayedWhiteCaptures.isNotEmpty() || whiteAdv > 0
                val whitePillContent: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(trayBg)
                            .then(
                                if (isDisabled) Modifier
                                else Modifier.animateContentSize(animationSpec = pillSpring)
                            )
                            .padding(
                                horizontal = CapturedTrayLayout.TRAY_PILL_H_PADDING_DP.dp,
                                vertical = 4.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (displayedWhiteCaptures.isNotEmpty()) {
                            CapturedPieceStrip(
                                pieces = displayedWhiteCaptures,
                                iconColor = PieceColor.BLACK,
                                hiddenIndices = whiteHiddenIndices,
                                isBlackMirrored = false,
                                animate = !isDisabled
                            )
                        }
                        if (whiteAdv > 0) {
                            Text(
                                text = "+$whiteAdv",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (isDisabled) {
                    if (whitePillVisible) {
                        Box(modifier = Modifier.align(Alignment.CenterStart)) {
                            whitePillContent()
                        }
                    }
                } else {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = whitePillVisible,
                        enter = fadeIn(tween(180)) + expandHorizontally(
                            animationSpec = pillSpring,
                            expandFrom = Alignment.Start
                        ),
                        exit = fadeOut(tween(140)) + shrinkHorizontally(
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            shrinkTowards = Alignment.Start
                        ),
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        whitePillContent()
                    }
                }

                // Black's captured pieces (White icons) on right, mirrored so heavy pieces sit on outer edge.
                val blackPillVisible = displayedBlackCaptures.isNotEmpty() || blackAdv > 0
                val blackPillContent: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(trayBg)
                            .then(
                                if (isDisabled) Modifier
                                else Modifier.animateContentSize(animationSpec = pillSpring)
                            )
                            .padding(
                                horizontal = CapturedTrayLayout.TRAY_PILL_H_PADDING_DP.dp,
                                vertical = 4.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (blackAdv > 0) {
                            Text(
                                text = "+$blackAdv",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (displayedBlackCaptures.isNotEmpty()) {
                            CapturedPieceStrip(
                                pieces = blackOrderedDisplayed,
                                iconColor = PieceColor.WHITE,
                                hiddenIndices = blackHiddenIndices,
                                isBlackMirrored = true,
                                animate = !isDisabled
                            )
                        }
                    }
                }
                if (isDisabled) {
                    if (blackPillVisible) {
                        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                            blackPillContent()
                        }
                    }
                } else {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = blackPillVisible,
                        enter = fadeIn(tween(180)) + expandHorizontally(
                            animationSpec = pillSpring,
                            expandFrom = Alignment.End
                        ),
                        exit = fadeOut(tween(140)) + shrinkHorizontally(
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            shrinkTowards = Alignment.End
                        ),
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        blackPillContent()
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Fused EvalBar + ChessBoard container sharing one rounded frame.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
            ) {
                EvalBar(
                    eval = eval,
                    shape = RectangleShape,
                    animate = !isDisabled
                )
                boardContent(
                    waitingCaptures,
                    if (isReduced) visibleFlights else emptyList(),
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            boardRootOffset = coords.positionInRoot()
                            boardWidthPx = coords.size.width.toFloat()
                        }
                )
            }
        }

        // Unclipped overlay hosting every concurrent flying captured piece independently (FULL mode only).
        if (isFull && activeFlights.isNotEmpty() && boardWidthPx > 0f && trayWidthPx > 0f) {
            val sqPx = boardWidthPx / 8f
            val trayIconPx = with(density) { CapturedTrayLayout.ICON_SIZE_DP.dp.toPx() }
            val pillPadPx = with(density) { CapturedTrayLayout.TRAY_PILL_H_PADDING_DP.dp.toPx() }
            val boardOffsetInPanel = boardRootOffset - panelRootOffset
            val trayOffsetInPanel = trayRootOffset - panelRootOffset
            val endY = trayOffsetInPanel.y + trayHeightPx / 2f

            for (flight in activeFlights) {
                key(flight.id) {
                    val isBlackMirrored = flight.event.capturedBy == PieceColor.BLACK
                    val finalLayout = if (isBlackMirrored) blackFinalLayout else whiteFinalLayout
                    val targetMap = if (isBlackMirrored) blackTargetSlots else whiteTargetSlots
                    val assignedIdx = targetMap[flight.id]
                    val endX = if (assignedIdx != null && assignedIdx in finalLayout.slots.indices) {
                        val targetSlot = finalLayout.slots[assignedIdx]
                        val slotCenterPx = with(density) {
                            (targetSlot.offsetXDp + CapturedTrayLayout.ICON_SIZE_DP / 2f).dp.toPx()
                        }
                        val stripWidthPx = with(density) { finalLayout.totalWidthDp.dp.toPx() }
                        if (isBlackMirrored) {
                            trayOffsetInPanel.x + trayWidthPx - pillPadPx - (stripWidthPx - slotCenterPx)
                        } else {
                            trayOffsetInPanel.x + pillPadPx + slotCenterPx
                        }
                    } else {
                        if (isBlackMirrored) {
                            trayOffsetInPanel.x + trayWidthPx - pillPadPx - trayIconPx / 2f
                        } else {
                            trayOffsetInPanel.x + pillPadPx + trayIconPx / 2f
                        }
                    }

                    FlyingCapturedPiece(
                        flight = flight,
                        flipped = flipped,
                        sqPx = sqPx,
                        boardWidthPx = boardWidthPx,
                        trayIconPx = trayIconPx,
                        boardOffsetInPanel = boardOffsetInPanel,
                        endX = endX,
                        endY = endY,
                        onPhaseChange = onFlightPhaseChange,
                        onComplete = onFlightComplete
                    )
                }
            }
        }
    }
}

@Composable
private fun FlyingCapturedPiece(
    flight: CaptureFlightItem,
    flipped: Boolean,
    sqPx: Float,
    boardWidthPx: Float,
    trayIconPx: Float,
    boardOffsetInPanel: Offset,
    endX: Float,
    endY: Float,
    onPhaseChange: (Long, CaptureFlightPhase) -> Unit,
    onComplete: (Long) -> Unit
) {
    val density = LocalDensity.current
    val sqSize = with(density) { sqPx.toDp() }
    val flightProgress = remember { Animatable(0f) }
    var launched by remember { mutableStateOf(flight.impactDelayMs == 0L && flight.staggerDelayMs == 0L) }
    val currentOnPhaseChange by rememberUpdatedState(onPhaseChange)
    val currentOnComplete by rememberUpdatedState(onComplete)

    LaunchedEffect(Unit) {
        if (flight.staggerDelayMs > 0L) {
            delay(flight.staggerDelayMs)
        }
        if (flight.impactDelayMs > 0L) {
            delay(flight.impactDelayMs)
            currentOnPhaseChange(flight.id, CaptureFlightPhase.KNOCK_OFF)
        }
        launched = true
        flightProgress.animateTo(
            targetValue = 0.48f,
            animationSpec = tween(durationMillis = 310, easing = LinearEasing)
        )
        // Keep Phase 2 continuous (0.48f -> 1.0f over 370ms), opening the tray slot only
        // during the final ~128ms approach so pills never sit wide and empty.
        flightProgress.animateTo(
            targetValue = 0.82f,
            animationSpec = tween(durationMillis = 242, easing = LinearEasing)
        )
        currentOnPhaseChange(flight.id, CaptureFlightPhase.ARCING_TO_TRAY)
        flightProgress.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 128, easing = LinearEasing)
        )
        currentOnComplete(flight.id)
    }

    val file = Square.file(flight.event.square)
    val rank = Square.rank(flight.event.square)
    val col = if (flipped) 7 - file else file
    val row = if (flipped) rank else 7 - rank

    val startX = boardOffsetInPanel.x + (col + 0.5f) * sqPx
    val startY = boardOffsetInPanel.y + (row + 0.5f) * sqPx

    val knockEndX = (startX + flight.direction * sqPx * 1.15f)
        .coerceIn(sqPx * 0.45f, boardWidthPx - sqPx * 0.45f)
    val apexFactor = sin(PI * 0.72f).toFloat()
    val knockEndY = startY - sqPx * 0.42f * apexFactor

    Image(
        painter = painterResource(flight.event.piece.drawableRes()),
        contentDescription = null,
        modifier = Modifier
            .zIndex(10f)
            .size(sqSize)
            .graphicsLayer {
                if (!launched) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val t = flightProgress.value.coerceIn(0f, 1f)
                val cx: Float
                val cy: Float
                val scale: Float
                val rotation: Float

                if (t < 0.48f) {
                    val p1 = t / 0.48f
                    val inv = 1f - p1
                    val e1 = 1f - inv * inv * inv
                    cx = startX + (knockEndX - startX) * e1
                    cy = startY - sqPx * 0.42f * sin(p1 * PI * 0.72f).toFloat()
                    scale = 1.0f + 0.28f * e1
                    rotation = flight.direction * 18f * e1
                } else {
                    val p2 = (t - 0.48f) / 0.52f
                    val e2 = FastOutSlowInEasing.transform(p2)
                    val ctrlX = (endX + (knockEndX - endX) * 0.35f + flight.direction * sqPx * 0.25f)
                        .coerceIn(sqPx * 0.35f, boardWidthPx - sqPx * 0.35f)
                    val ctrlY = endY + (knockEndY - endY) * 0.55f
                    val oneMinus = 1f - e2
                    cx = oneMinus * oneMinus * knockEndX + 2f * oneMinus * e2 * ctrlX + e2 * e2 * endX
                    cy = oneMinus * oneMinus * knockEndY + 2f * oneMinus * e2 * ctrlY + e2 * e2 * endY
                    val targetScale = (trayIconPx / sqPx).coerceIn(0.32f, 0.65f)
                    scale = 1.28f + (targetScale - 1.28f) * e2
                    rotation = flight.direction * 18f * (1f - e2)
                }

                translationX = cx - sqPx / 2f
                translationY = cy - sqPx / 2f
                scaleX = scale
                scaleY = scale
                rotationZ = rotation
                alpha = 1f
            }
            .padding(sqSize * 0.055f)
    )
}

@Composable
private fun CapturedPieceStrip(
    pieces: List<PieceType>,
    iconColor: PieceColor,
    hiddenIndices: Set<Int>,
    isBlackMirrored: Boolean,
    animate: Boolean
) {
    val layout = remember(pieces, isBlackMirrored) {
        CapturedTrayLayout.computeStripLayout(
            orderedPieces = pieces,
            assignOrdinalsRightToLeft = isBlackMirrored
        )
    }
    val animStripWidth by animateDpAsState(
        targetValue = layout.totalWidthDp.dp,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "capturedStripWidth"
    )
    val stripWidth = if (animate) animStripWidth else layout.totalWidthDp.dp
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .width(stripWidth)
            .height(CapturedTrayLayout.ICON_SIZE_DP.dp)
    ) {
        for (slot in layout.slots) {
            key(slot.type, slot.ordinal) {
                val animX by animateDpAsState(
                    targetValue = slot.offsetXDp.dp,
                    animationSpec = spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "capturedSlotX"
                )
                val targetSlotX = if (animate) animX else slot.offsetXDp.dp
                val res = Piece(iconColor, slot.type).drawableRes()
                Image(
                    painter = painterResource(res),
                    contentDescription = null,
                    modifier = Modifier
                        .size(CapturedTrayLayout.ICON_SIZE_DP.dp)
                        .graphicsLayer {
                            translationX = with(density) { targetSlotX.toPx() }
                            alpha = if (slot.index in hiddenIndices) 0f else 1f
                        }
                )
            }
        }
    }
}
