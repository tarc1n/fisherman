package com.tarc1n.fisherman.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tarc1n.fisherman.chess.CapturedPieceEvent
import com.tarc1n.fisherman.chess.PieceTracker
import com.tarc1n.fisherman.chess.Square
import com.tarc1n.fisherman.chess.TrackedPiece
import com.tarc1n.fisherman.data.AnalyzedMove
import com.tarc1n.fisherman.data.BoardAnimationMode
import com.tarc1n.fisherman.data.BoardThemeId
import com.tarc1n.fisherman.ui.theme.palette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive-style review chessboard with:
 * - Material 3 Expressive rounded corners & harmonious board palettes
 * - Last-move highlights & crisp coordinates
 * - Spring-animated piece motion on ply change
 * - Best-move emerald arrow when the played move was Inaccuracy / Mistake / Blunder
 * - Expressive MaterialShapes move-grade badge on the destination square
 */
@Composable
fun ChessBoardView(
    fen: String,
    lastMove: AnalyzedMove?,
    flipped: Boolean,
    boardTheme: BoardThemeId,
    showBestMoveArrow: Boolean,
    modifier: Modifier = Modifier,
    trackedPieces: List<TrackedPiece>? = null,
    fastAnimation: Boolean = false,
    waitingCaptures: List<CapturedPieceEvent> = emptyList(),
    animationMode: BoardAnimationMode = BoardAnimationMode.FULL,
    fadingCaptures: List<CaptureFlightItem> = emptyList(),
    onFadingCaptureComplete: (Long) -> Unit = {},
    shape: Shape = RoundedCornerShape(20.dp)
) {
    val palette = boardTheme.palette()
    val piecesToRender = trackedPieces ?: remember(fen) { PieceTracker.fromFen(fen) }

    val bestArrow = remember(lastMove, showBestMoveArrow) {
        if (!showBestMoveArrow || lastMove == null || !lastMove.classification.isCritical) null
        else {
            val uci = lastMove.bestMoveUci
            if (uci.length >= 4) {
                val from = Square.fromAlgebraic(uci.substring(0, 2))
                val to = Square.fromAlgebraic(uci.substring(2, 4))
                if (from != null && to != null) from to to else null
            } else null
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(palette.darkSquare)
    ) {
        val sqSize = maxWidth / 8f
        val sqPx = with(LocalDensity.current) { sqSize.toPx() }

        // 1. Squares + highlights canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(0f)
        ) {
            val cellPx = size.width / 8f
            for (rank in 0..7) {
                for (file in 0..7) {
                    val sq = Square.of(file, rank)
                    val isLight = (file + rank) % 2 == 1
                    val isHighlighted = lastMove != null && (sq == lastMove.from || sq == lastMove.to)
                    val color = when {
                        isHighlighted && isLight -> palette.highlightLight
                        isHighlighted && !isLight -> palette.highlightDark
                        isLight -> palette.lightSquare
                        else -> palette.darkSquare
                    }
                    val col = if (flipped) 7 - file else file
                    val row = if (flipped) rank else 7 - rank
                    drawRect(
                        color = color,
                        topLeft = Offset(col * cellPx, row * cellPx),
                        size = Size(cellPx + 0.5f, cellPx + 0.5f)
                    )
                }
            }
        }

        // 1.5. Victims waiting for the incoming lifted capturer to land before launching off the board
        for (ev in waitingCaptures) {
            key(ev.ply, ev.square) {
                val vFile = Square.file(ev.square)
                val vRank = Square.rank(ev.square)
                val vCol = if (flipped) 7 - vFile else vFile
                val vRow = if (flipped) vRank else 7 - vRank
                Image(
                    painter = painterResource(ev.piece.drawableRes()),
                    contentDescription = null,
                    modifier = Modifier
                        .zIndex(0.8f)
                        .size(sqSize)
                        .graphicsLayer {
                            translationX = sqPx * vCol
                            translationY = sqPx * vRow
                        }
                        .padding(sqSize * 0.055f)
                )
            }
        }

        // 1.6. Reduced-mode basic fade-out captures behind the incoming gliding capturer
        val currentOnFadingComplete by rememberUpdatedState(onFadingCaptureComplete)
        for (flight in fadingCaptures) {
            key(flight.id) {
                val ev = flight.event
                val vFile = Square.file(ev.square)
                val vRank = Square.rank(ev.square)
                val vCol = if (flipped) 7 - vFile else vFile
                val vRow = if (flipped) vRank else 7 - vRank
                val fadeAlpha = remember { Animatable(1f) }
                LaunchedEffect(Unit) {
                    fadeAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    )
                    currentOnFadingComplete(flight.id)
                }
                Image(
                    painter = painterResource(ev.piece.drawableRes()),
                    contentDescription = null,
                    modifier = Modifier
                        .zIndex(0.8f)
                        .size(sqSize)
                        .graphicsLayer {
                            translationX = sqPx * vCol
                            translationY = sqPx * vRow
                            alpha = fadeAlpha.value
                        }
                        .padding(sqSize * 0.055f)
                )
            }
        }

        // 2. Chess pieces keyed by stable TrackedPiece ID, translated & lifted in the draw phase (zero relayout)
        var boardReady by remember { mutableStateOf(false) }
        SideEffect { boardReady = true }

        for (item in piecesToRender) {
            key(item.id) {
                val file = Square.file(item.square)
                val rank = Square.rank(item.square)
                val col = if (flipped) 7 - file else file
                val row = if (flipped) rank else 7 - rank
                val isMovingPiece = lastMove != null && item.square == lastMove.to
                val targetX = sqPx * col
                val targetY = sqPx * row

                val isRestored = remember {
                    boardReady && !fastAnimation && animationMode != BoardAnimationMode.DISABLED
                }
                val appearAlpha = remember { Animatable(if (isRestored) 0f else 1f) }
                var isAppearing by remember { mutableStateOf(isRestored) }

                LaunchedEffect(Unit) {
                    if (isRestored) {
                        val waitMs = if (animationMode == BoardAnimationMode.REDUCED) 80L else 110L
                        val fadeMs = if (animationMode == BoardAnimationMode.REDUCED) 100 else 120
                        delay(waitMs)
                        appearAlpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = fadeMs, easing = FastOutSlowInEasing)
                        )
                        isAppearing = false
                    }
                }

                val animX = remember { Animatable(targetX) }
                val animY = remember { Animatable(targetY) }
                val liftScale = remember { Animatable(1f) }
                var prevSquare by remember { mutableIntStateOf(item.square) }
                var isLifted by remember { mutableStateOf(false) }

                LaunchedEffect(item.square, flipped, sqPx, animationMode) {
                    val movedSquare = item.square != prevSquare
                    prevSquare = item.square
                    when {
                        animationMode == BoardAnimationMode.DISABLED -> {
                            isLifted = false
                            liftScale.snapTo(1f)
                            animX.snapTo(targetX)
                            animY.snapTo(targetY)
                            appearAlpha.snapTo(1f)
                            isAppearing = false
                        }
                        movedSquare && !fastAnimation && animationMode == BoardAnimationMode.REDUCED -> {
                            isLifted = false
                            liftScale.snapTo(1f)
                            val glide = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)
                            coroutineScope {
                                launch { animX.animateTo(targetX, glide) }
                                launch { animY.animateTo(targetY, glide) }
                            }
                        }
                        movedSquare && !fastAnimation -> {
                            isLifted = true
                            // Beat 1: pronounced grab/lift scale-up while still on the origin square
                            liftScale.animateTo(
                                targetValue = 1.24f,
                                animationSpec = tween(durationMillis = 65, easing = FastOutSlowInEasing)
                            )
                            // Beat 2 & 3: glide to destination and settle back to original size on landing
                            coroutineScope {
                                launch {
                                    animX.animateTo(
                                        targetValue = targetX,
                                        animationSpec = tween(durationMillis = 195, easing = FastOutSlowInEasing)
                                    )
                                }
                                launch {
                                    animY.animateTo(
                                        targetValue = targetY,
                                        animationSpec = tween(durationMillis = 195, easing = FastOutSlowInEasing)
                                    )
                                }
                                launch {
                                    delay(130L)
                                    liftScale.animateTo(
                                        targetValue = 1.0f,
                                        animationSpec = tween(durationMillis = 75, easing = FastOutSlowInEasing)
                                    )
                                }
                            }
                            isLifted = false
                        }
                        movedSquare && fastAnimation -> {
                            isLifted = false
                            liftScale.snapTo(1f)
                            val fastSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 760f)
                            coroutineScope {
                                launch { animX.animateTo(targetX, fastSpring) }
                                launch { animY.animateTo(targetY, fastSpring) }
                            }
                        }
                        else -> {
                            isLifted = false
                            liftScale.snapTo(1f)
                            animX.snapTo(targetX)
                            animY.snapTo(targetY)
                        }
                    }
                }

                val zOrder = when {
                    isLifted || isMovingPiece -> 2f
                    isAppearing -> 0.5f
                    else -> 1f
                }

                Image(
                    painter = painterResource(item.piece.drawableRes()),
                    contentDescription = "${item.piece.color} ${item.piece.type}",
                    modifier = Modifier
                        .zIndex(zOrder)
                        .size(sqSize)
                        .graphicsLayer {
                            val s = liftScale.value
                            val liftFrac = ((s - 1f) / 0.24f).coerceIn(0f, 1f)
                            translationX = animX.value
                            translationY = animY.value - sqPx * 0.06f * liftFrac
                            scaleX = s
                            scaleY = s
                            alpha = appearAlpha.value
                        }
                        .padding(sqSize * 0.055f)
                )
            }
        }

        // 3. Subtle coordinates along left/bottom edges drawn over squares with exact flipped parity
        for (i in 0..7) {
            val fileChar = ('a' + if (flipped) 7 - i else i).toString()
            val rankChar = ('1' + if (flipped) i else 7 - i).toString()
            // Top-left square is (col=0, row=0) -> light when (col + row) % 2 == 0
            val rankSquareIsLight = (i % 2 == 0)
            // Bottom row is row=7 -> light when (i + 7) % 2 == 0 i.e. i % 2 == 1
            val fileSquareIsLight = (i % 2 == 1)

            Text(
                text = rankChar,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (rankSquareIsLight) palette.darkSquare else palette.lightSquare,
                modifier = Modifier
                    .zIndex(2.5f)
                    .offset(x = 3.dp, y = sqSize * i + 2.dp)
            )
            Text(
                text = fileChar,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (fileSquareIsLight) palette.darkSquare else palette.lightSquare,
                modifier = Modifier
                    .zIndex(2.5f)
                    .offset(x = sqSize * (i + 1) - 10.dp, y = maxHeight - 14.dp)
            )
        }

        // 4. Best-move arrow drawn clearly ABOVE all pieces
        if (bestArrow != null) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(3f)
            ) {
                val cellPx = size.width / 8f
                val fromCenter = squareCenter(bestArrow.first, flipped, cellPx)
                val toCenter = squareCenter(bestArrow.second, flipped, cellPx)
                drawChessArrow(fromCenter, toCenter, cellPx, palette.arrowColor)
            }
        }

        // 5. Expressive move-grade badge anchored on the destination square above arrows & pieces
        if (lastMove != null) {
            val destFile = Square.file(lastMove.to)
            val destRank = Square.rank(lastMove.to)
            val col = if (flipped) 7 - destFile else destFile
            val row = if (flipped) destRank else 7 - destRank
            val badgeSize = (sqSize * 0.44f).coerceIn(16.dp, 24.dp)

            Box(
                modifier = Modifier
                    .zIndex(4f)
                    .offset(
                        x = sqSize * (col + 1) - badgeSize + 2.dp,
                        y = sqSize * row - 2.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                ExpressiveGradeBadge(
                    classification = lastMove.classification,
                    size = badgeSize
                )
            }
        }
    }
}

private fun squareCenter(sq: Int, flipped: Boolean, cellPx: Float): Offset {
    val file = Square.file(sq)
    val rank = Square.rank(sq)
    val col = if (flipped) 7 - file else file
    val row = if (flipped) rank else 7 - rank
    return Offset((col + 0.5f) * cellPx, (row + 0.5f) * cellPx)
}

private fun DrawScope.drawChessArrow(
    from: Offset,
    to: Offset,
    cellPx: Float,
    color: Color
) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val angle = atan2(dy, dx)
    val headLen = cellPx * 0.34f
    val headWidth = cellPx * 0.28f
    val strokeW = cellPx * 0.14f

    val shortenEnd = Offset(
        x = to.x - cos(angle) * (headLen * 0.65f),
        y = to.y - sin(angle) * (headLen * 0.65f)
    )
    drawLine(
        color = color,
        start = from,
        end = shortenEnd,
        strokeWidth = strokeW,
        cap = StrokeCap.Round
    )

    val tip = to
    val left = Offset(
        x = to.x - cos(angle) * headLen + sin(angle) * (headWidth / 2f),
        y = to.y - sin(angle) * headLen - cos(angle) * (headWidth / 2f)
    )
    val right = Offset(
        x = to.x - cos(angle) * headLen - sin(angle) * (headWidth / 2f),
        y = to.y - sin(angle) * headLen + cos(angle) * (headWidth / 2f)
    )
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(path = path, color = color)
}
